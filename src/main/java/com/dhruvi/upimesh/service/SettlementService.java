package com.dhruvi.upimesh.service;

import com.dhruvi.upimesh.dto.PaymentInstruction;
import com.dhruvi.upimesh.model.Account;
import com.dhruvi.upimesh.model.Transaction;
import com.dhruvi.upimesh.repository.AccountRepository;
import com.dhruvi.upimesh.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

/** Moves money between two accounts atomically. */
@Service
public class SettlementService {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public SettlementService(AccountRepository accounts, TransactionRepository transactions) {
        this.accounts = accounts;
        this.transactions = transactions;
    }

    /**
     * Debit + credit + ledger row commit together or not at all.
     *
     * <p>Rows are locked in alphabetical order of VPA. If payment A→B and B→A run at once and
     * each locked "its" sender first, they could deadlock; a fixed global order prevents that.
     *
     * <p>Business failures (unknown account, insufficient funds) are recorded as REJECTED rows
     * rather than thrown, so the packet is still marked as processed and cannot be retried for free.
     */
    @Transactional
    public Transaction settle(PaymentInstruction p, String packetHash, String bridgeDeviceId, int hopCount) {
        Instant signedAt = Instant.ofEpochMilli(p.signedAtMillis());

        String reason = validate(p);
        if (reason != null) {
            return reject(p, packetHash, bridgeDeviceId, hopCount, signedAt, reason);
        }

        boolean senderFirst = p.senderVpa().compareTo(p.receiverVpa()) < 0;
        Optional<Account> first = accounts.findForUpdate(senderFirst ? p.senderVpa() : p.receiverVpa());
        Optional<Account> second = accounts.findForUpdate(senderFirst ? p.receiverVpa() : p.senderVpa());
        if (first.isEmpty() || second.isEmpty()) {
            return reject(p, packetHash, bridgeDeviceId, hopCount, signedAt, "Unknown account");
        }
        Account sender = senderFirst ? first.get() : second.get();
        Account receiver = senderFirst ? second.get() : first.get();

        if (sender.getBalance().compareTo(p.amount()) < 0) {
            return reject(p, packetHash, bridgeDeviceId, hopCount, signedAt, "Insufficient funds");
        }

        sender.debit(p.amount());
        receiver.credit(p.amount());

        return transactions.save(new Transaction(packetHash, p.senderVpa(), p.receiverVpa(), p.amount(),
                Transaction.Status.SETTLED, null, signedAt, bridgeDeviceId, hopCount));
    }

    private static String validate(PaymentInstruction p) {
        if (p.senderVpa() == null || p.receiverVpa() == null || p.amount() == null) {
            return "Missing fields";
        }
        if (p.senderVpa().equals(p.receiverVpa())) {
            return "Sender and receiver are the same";
        }
        if (p.amount().compareTo(BigDecimal.ZERO) <= 0) {
            return "Amount must be positive";
        }
        if (p.amount().scale() > 2) {
            return "Amount has more than 2 decimal places";
        }
        return null;
    }

    private Transaction reject(PaymentInstruction p, String hash, String bridge, int hops,
                               Instant signedAt, String reason) {
        BigDecimal amount = p.amount() == null ? BigDecimal.ZERO : p.amount();
        return transactions.save(new Transaction(hash,
                String.valueOf(p.senderVpa()), String.valueOf(p.receiverVpa()), amount,
                Transaction.Status.REJECTED, reason, signedAt, bridge, hops));
    }
}
