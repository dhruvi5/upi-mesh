package com.dhruvi.upimesh.service;

import com.dhruvi.upimesh.crypto.HybridCryptoService;
import com.dhruvi.upimesh.dto.IngestResult;
import com.dhruvi.upimesh.dto.IngestResult.Outcome;
import com.dhruvi.upimesh.dto.MeshPacket;
import com.dhruvi.upimesh.dto.PaymentInstruction;
import com.dhruvi.upimesh.model.Transaction;
import com.dhruvi.upimesh.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Entry point for packets uploaded by a bridge (a phone that regained internet).
 *
 * <p>Pipeline: hash → claim → decrypt → freshness check → settle.
 * The hash/claim step comes first so duplicates are dropped before any expensive RSA work.
 */
@Service
public class BridgeIngestionService {

    private static final Logger log = LoggerFactory.getLogger(BridgeIngestionService.class);
    private static final Duration CLOCK_SKEW = Duration.ofMinutes(5);

    private final IdempotencyService idempotency;
    private final HybridCryptoService crypto;
    private final SettlementService settlement;
    private final TransactionRepository transactions;
    private final Duration maxAge;

    public BridgeIngestionService(IdempotencyService idempotency, HybridCryptoService crypto,
                                  SettlementService settlement, TransactionRepository transactions,
                                  @Value("${upimesh.packet.max-age-hours:24}") long maxAgeHours) {
        this.idempotency = idempotency;
        this.crypto = crypto;
        this.settlement = settlement;
        this.transactions = transactions;
        this.maxAge = Duration.ofHours(maxAgeHours);
    }

    public IngestResult ingest(MeshPacket packet, String bridgeDeviceId) {
        String hash = sha256Hex(packet.ciphertext());

        // 1. Exactly-once gate. In-memory claim first (fast), DB check covers restarts.
        if (!idempotency.claim(hash) || transactions.existsByPacketHash(hash)) {
            log.info("Duplicate packet {} from {}", shortHash(hash), bridgeDeviceId);
            return new IngestResult(Outcome.DUPLICATE, hash, null, "Already processed");
        }

        // 2. Decrypt. Any modification by a relaying phone breaks the GCM tag.
        PaymentInstruction instruction;
        try {
            instruction = crypto.decrypt(packet.ciphertext());
        } catch (HybridCryptoService.CryptoException e) {
            log.warn("Invalid packet {} from {}: {}", shortHash(hash), bridgeDeviceId, e.getMessage());
            return new IngestResult(Outcome.INVALID, hash, null, "Tampered or corrupt packet");
        }

        // 3. Freshness. signedAt is inside the encrypted part, so relays cannot change it.
        Instant signedAt = Instant.ofEpochMilli(instruction.signedAtMillis());
        Instant now = Instant.now();
        if (signedAt.isBefore(now.minus(maxAge)) || signedAt.isAfter(now.plus(CLOCK_SKEW))) {
            return new IngestResult(Outcome.STALE, hash, null, "Packet outside the " + maxAge.toHours() + "h window");
        }

        // 4. Settle.
        try {
            Transaction tx = settlement.settle(instruction, hash, bridgeDeviceId, packet.hopCount());
            Outcome outcome = tx.getStatus() == Transaction.Status.SETTLED ? Outcome.SETTLED : Outcome.REJECTED;
            log.info("{} packet {} via {}: {} -> {} Rs {}", outcome, shortHash(hash), bridgeDeviceId,
                    instruction.senderVpa(), instruction.receiverVpa(), instruction.amount());
            return new IngestResult(outcome, hash, tx.getId(),
                    tx.getFailureReason() == null ? "Settled" : tx.getFailureReason());
        } catch (DataIntegrityViolationException e) {
            // Unique constraint on packetHash fired: another instance got there first.
            return new IngestResult(Outcome.DUPLICATE, hash, null, "Already processed (DB constraint)");
        } catch (RuntimeException e) {
            // Unexpected failure (e.g. DB down): free the claim so a later upload can retry.
            idempotency.release(hash);
            throw e;
        }
    }

    static String sha256Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String shortHash(String hash) {
        return hash.substring(0, 12);
    }
}
