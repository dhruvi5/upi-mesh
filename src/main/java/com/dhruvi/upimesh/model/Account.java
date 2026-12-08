package com.dhruvi.upimesh.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;

/** A bank account identified by its UPI ID (VPA), e.g. alice@upi. */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private String vpa;

    @Column(nullable = false)
    private String holderName;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    /** Optimistic-lock version: a second safety net next to the pessimistic row lock. */
    @Version
    private Long version;

    protected Account() {
    }

    public Account(String vpa, String holderName, BigDecimal balance) {
        this.vpa = vpa;
        this.holderName = holderName;
        this.balance = balance;
    }

    public void debit(BigDecimal amount) {
        if (balance.compareTo(amount) < 0) {
            throw new IllegalStateException("Insufficient funds in " + vpa);
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        balance = balance.add(amount);
    }

    public String getVpa() { return vpa; }
    public String getHolderName() { return holderName; }
    public BigDecimal getBalance() { return balance; }
    public Long getVersion() { return version; }
}
