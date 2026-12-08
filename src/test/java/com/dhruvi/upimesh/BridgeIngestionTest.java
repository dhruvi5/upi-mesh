package com.dhruvi.upimesh;

import com.dhruvi.upimesh.config.DataSeeder;
import com.dhruvi.upimesh.crypto.HybridCryptoService;
import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.IngestResult.Outcome;
import com.dhruvi.upimesh.dto.MeshPacket;
import com.dhruvi.upimesh.dto.PaymentInstruction;
import com.dhruvi.upimesh.repository.AccountRepository;
import com.dhruvi.upimesh.repository.TransactionRepository;
import com.dhruvi.upimesh.service.BridgeIngestionService;
import com.dhruvi.upimesh.service.IdempotencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BridgeIngestionTest {

    @Autowired BridgeIngestionService ingestion;
    @Autowired HybridCryptoService crypto;
    @Autowired IdempotencyService idempotency;
    @Autowired AccountRepository accounts;
    @Autowired TransactionRepository transactions;
    @Autowired DataSeeder seeder;

    @BeforeEach
    void freshState() {
        idempotency.clear();
        seeder.reseed();
    }

    private MeshPacket packet(String from, String to, String amount, long signedAtMillis) {
        PaymentInstruction p = new PaymentInstruction(from, to, new BigDecimal(amount),
                UUID.randomUUID().toString(), signedAtMillis);
        return new MeshPacket(UUID.randomUUID().toString(), 5, 2, crypto.encrypt(p));
    }

    private BigDecimal balance(String vpa) {
        return accounts.findById(vpa).orElseThrow().getBalance();
    }

    @Test
    void validPacketSettlesAndMovesMoney() {
        IngestResult r = ingestion.ingest(packet("alice@upi", "bob@upi", "500.00", System.currentTimeMillis()), "bridge-1");

        assertThat(r.outcome()).isEqualTo(Outcome.SETTLED);
        assertThat(balance("alice@upi")).isEqualByComparingTo("4500.00");
        assertThat(balance("bob@upi")).isEqualByComparingTo("3500.00");
    }

    /** The core guarantee: N bridges upload the same packet at the same instant, money moves once. */
    @Test
    void concurrentDuplicateUploadsSettleExactlyOnce() throws Exception {
        MeshPacket shared = packet("alice@upi", "bob@upi", "1000.00", System.currentTimeMillis());
        int bridges = 8;
        CountDownLatch startGun = new CountDownLatch(1);

        List<Future<IngestResult>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(bridges)) {
            for (int i = 0; i < bridges; i++) {
                String bridgeId = "bridge-" + i;
                futures.add(pool.submit(() -> {
                    startGun.await();
                    return ingestion.ingest(shared, bridgeId);
                }));
            }
            startGun.countDown();
        }

        long settled = 0, duplicates = 0;
        for (Future<IngestResult> f : futures) {
            Outcome o = f.get().outcome();
            if (o == Outcome.SETTLED) settled++;
            if (o == Outcome.DUPLICATE) duplicates++;
        }
        assertThat(settled).isEqualTo(1);
        assertThat(duplicates).isEqualTo(bridges - 1);
        assertThat(transactions.count()).isEqualTo(1);
        assertThat(balance("alice@upi")).isEqualByComparingTo("4000.00");
        assertThat(balance("bob@upi")).isEqualByComparingTo("4000.00");
    }

    @Test
    void tamperedPacketIsInvalidAndMovesNoMoney() {
        MeshPacket good = packet("alice@upi", "bob@upi", "100.00", System.currentTimeMillis());
        byte[] raw = Base64.getDecoder().decode(good.ciphertext());
        raw[raw.length - 5] ^= 0x7f;
        MeshPacket tampered = new MeshPacket(good.packetId(), good.ttl(), good.hopCount(),
                Base64.getEncoder().encodeToString(raw));

        assertThat(ingestion.ingest(tampered, "evil-relay").outcome()).isEqualTo(Outcome.INVALID);
        assertThat(transactions.count()).isZero();
        assertThat(balance("alice@upi")).isEqualByComparingTo("5000.00");
    }

    @Test
    void stalePacketIsRejected() {
        long twoDaysAgo = System.currentTimeMillis() - Duration.ofHours(48).toMillis();
        assertThat(ingestion.ingest(packet("alice@upi", "bob@upi", "100.00", twoDaysAgo), "bridge-1").outcome())
                .isEqualTo(Outcome.STALE);
        assertThat(transactions.count()).isZero();
    }

    @Test
    void insufficientFundsIsRecordedAsRejected() {
        MeshPacket tooBig = packet("dave@upi", "alice@upi", "9999.00", System.currentTimeMillis());
        IngestResult r = ingestion.ingest(tooBig, "bridge-1");

        assertThat(r.outcome()).isEqualTo(Outcome.REJECTED);
        assertThat(balance("dave@upi")).isEqualByComparingTo("500.00");
        // Re-uploading the same rejected packet is a duplicate, not a free second attempt.
        assertThat(ingestion.ingest(tooBig, "bridge-2").outcome()).isEqualTo(Outcome.DUPLICATE);
        assertThat(transactions.count()).isEqualTo(1);
    }

    @Test
    void manyDifferentPaymentsInParallelKeepTotalMoneyConstant() throws Exception {
        BigDecimal before = accounts.findAll().stream().map(a -> a.getBalance()).reduce(BigDecimal.ZERO, BigDecimal::add);
        String[] vpas = {"alice@upi", "bob@upi", "carol@upi", "dave@upi"};
        List<MeshPacket> packets = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            packets.add(packet(vpas[i % 4], vpas[(i + 1) % 4], "10.00", System.currentTimeMillis()));
        }
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (MeshPacket p : packets) {
                pool.submit(() -> ingestion.ingest(p, "bridge-x"));
            }
        }
        BigDecimal after = accounts.findAll().stream().map(a -> a.getBalance()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(after).isEqualByComparingTo(before);
        assertThat(transactions.count()).isEqualTo(40);
    }
}
