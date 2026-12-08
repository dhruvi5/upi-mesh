package com.dhruvi.upimesh.dto;

import java.math.BigDecimal;

/**
 * The secret part of a payment. It only ever exists in plaintext on the sender's phone and
 * on the server; every device in between sees it encrypted.
 *
 * @param nonce        random one-time ID, so two identical payments produce different packets
 * @param signedAtMillis when the sender created it (used for the freshness / replay check)
 */
public record PaymentInstruction(
        String senderVpa,
        String receiverVpa,
        BigDecimal amount,
        String nonce,
        long signedAtMillis) {
}
