package com.dhruvi.upimesh.dto;

public record IngestResult(Outcome outcome, String packetHash, Long transactionId, String message) {

    public enum Outcome {
        /** Money moved. */
        SETTLED,
        /** Already processed by another bridge (or an earlier upload). Safe no-op. */
        DUPLICATE,
        /** Decrypted fine but the business rules said no (e.g. insufficient funds). */
        REJECTED,
        /** Could not be decrypted: tampered, corrupt, or encrypted for another key. */
        INVALID,
        /** Older than the allowed window, or dated in the future. */
        STALE
    }
}
