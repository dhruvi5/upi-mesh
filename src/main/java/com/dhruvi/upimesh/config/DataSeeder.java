package com.dhruvi.upimesh.config;

import com.dhruvi.upimesh.model.Account;
import com.dhruvi.upimesh.repository.AccountRepository;
import com.dhruvi.upimesh.repository.TransactionRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/** Seeds demo accounts at startup and on /api/mesh/reset. */
@Component
public class DataSeeder implements ApplicationRunner {

    private final AccountRepository accounts;
    private final TransactionRepository transactions;

    public DataSeeder(AccountRepository accounts, TransactionRepository transactions) {
        this.accounts = accounts;
        this.transactions = transactions;
    }

    @Override
    public void run(ApplicationArguments args) {
        reseed();
    }

    @Transactional
    public void reseed() {
        transactions.deleteAllInBatch();
        accounts.deleteAllInBatch();
        accounts.saveAll(List.of(
                new Account("alice@upi", "Alice", new BigDecimal("5000.00")),
                new Account("bob@upi", "Bob", new BigDecimal("3000.00")),
                new Account("carol@upi", "Carol", new BigDecimal("1000.00")),
                new Account("dave@upi", "Dave", new BigDecimal("500.00"))));
    }
}
