package com.dhruvi.upimesh.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One settlement attempt. The unique constraint on packetHash is the database-level
 * backstop for exactly-once settlement, in case the in-memory idempotency check is bypassed
 * (e.g. after a restart or with several server instances).
 */
@Entity(name = "LedgerTransaction") // avoid clashing with the TRANSACTION keyword in queries
@Table(name = "transactions", uniqueConstraints = @UniqueConstraint(columnNames = "packetHash"))
public class Transaction {

    public enum Status { SETTLED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String packetHash;

    @Column(nullable = false)
    private String senderVpa;

    @Column(nullable = false)
    private String receiverVpa;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    private String failureReason;

    /** When the sender created the payment offline. */
    @Column(nullable = false)
    private Instant signedAt;

    /** When the server processed it. */
    @Column(nullable = false)
    private Instant processedAt;

    private String bridgeDeviceId;

    private int hopCount;

    protected Transaction() {
    }

    public Transaction(String packetHash, String senderVpa, String receiverVpa, BigDecimal amount,
                       Status status, String failureReason, Instant signedAt,
                       String bridgeDeviceId, int hopCount) {
        this.packetHash = packetHash;
        this.senderVpa = senderVpa;
        this.receiverVpa = receiverVpa;
        this.amount = amount;
        this.status = status;
        this.failureReason = failureReason;
        this.signedAt = signedAt;
        this.processedAt = Instant.now();
        this.bridgeDeviceId = bridgeDeviceId;
        this.hopCount = hopCount;
    }

    public Long getId() { return id; }
    public String getPacketHash() { return packetHash; }
    public String getSenderVpa() { return senderVpa; }
    public String getReceiverVpa() { return receiverVpa; }
    public BigDecimal getAmount() { return amount; }
    public Status getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public Instant getSignedAt() { return signedAt; }
    public Instant getProcessedAt() { return processedAt; }
    public String getBridgeDeviceId() { return bridgeDeviceId; }
    public int getHopCount() { return hopCount; }
}
