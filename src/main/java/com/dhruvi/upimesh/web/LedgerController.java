package com.dhruvi.upimesh.web;

import com.dhruvi.upimesh.crypto.ServerKeyHolder;
import com.dhruvi.upimesh.model.Account;
import com.dhruvi.upimesh.model.Transaction;
import com.dhruvi.upimesh.repository.AccountRepository;
import com.dhruvi.upimesh.repository.TransactionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class LedgerController {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final ServerKeyHolder keys;

    public LedgerController(AccountRepository accounts, TransactionRepository transactions, ServerKeyHolder keys) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.keys = keys;
    }

    @GetMapping("/accounts")
    public List<Account> accounts() {
        return accounts.findAll(Sort.by("vpa"));
    }

    @GetMapping("/transactions")
    public List<Transaction> transactions() {
        return transactions.findAllByOrderByIdDesc();
    }

    /** What a phone app would download once (while online) to encrypt payments for the server. */
    @GetMapping("/server-key")
    public Map<String, String> serverKey() {
        return Map.of("algorithm", "RSA-2048 / OAEP-SHA256", "publicKey", keys.publicKeyBase64());
    }
}
