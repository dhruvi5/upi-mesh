package com.dhruvi.upimesh.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * What actually travels phone-to-phone. Only the routing fields are readable; the payment
 * itself is inside {@code ciphertext}.
 *
 * @param packetId   public routing ID so devices can de-duplicate what they hold
 * @param ttl        hops remaining; a device does not forward a packet whose ttl is 0
 * @param hopCount   hops travelled so far (for the dashboard / analytics)
 * @param ciphertext Base64 of [2-byte key length][RSA-wrapped AES key][12-byte IV][AES-GCM output]
 */
public record MeshPacket(
        @NotBlank String packetId,
        @Min(0) int ttl,
        @Min(0) int hopCount,
        @NotBlank String ciphertext) {

    public MeshPacket nextHop() {
        return new MeshPacket(packetId, ttl - 1, hopCount + 1, ciphertext);
    }
}
