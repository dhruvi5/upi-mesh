package com.dhruvi.upimesh;

import com.dhruvi.upimesh.crypto.HybridCipher;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Plain unit tests, no Spring context: fast. */
class HybridCipherTest {

    private static KeyPair server;
    private static KeyPair attacker;

    @BeforeAll
    static void keys() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        server = gen.generateKeyPair();
        attacker = gen.generateKeyPair();
    }

    @Test
    void roundTripRestoresPlaintext() throws Exception {
        byte[] msg = "{\"senderVpa\":\"alice@upi\",\"amount\":500}".getBytes(StandardCharsets.UTF_8);
        byte[] packet = HybridCipher.encrypt(msg, server.getPublic());
        assertThat(HybridCipher.decrypt(packet, server.getPrivate())).isEqualTo(msg);
    }

    @Test
    void samePlaintextEncryptsDifferentlyEachTime() throws Exception {
        byte[] msg = "same".getBytes(StandardCharsets.UTF_8);
        assertThat(HybridCipher.encrypt(msg, server.getPublic()))
                .isNotEqualTo(HybridCipher.encrypt(msg, server.getPublic()));
    }

    @Test
    void flippingAnyBodyByteIsDetected() throws Exception {
        byte[] packet = HybridCipher.encrypt("pay bob 500".getBytes(StandardCharsets.UTF_8), server.getPublic());
        packet[packet.length - 20] ^= 0x01;   // a relay tries to edit the amount
        assertThatThrownBy(() -> HybridCipher.decrypt(packet, server.getPrivate()))
                .isInstanceOf(GeneralSecurityException.class);
    }

    @Test
    void wrongPrivateKeyCannotDecrypt() throws Exception {
        byte[] packet = HybridCipher.encrypt("secret".getBytes(StandardCharsets.UTF_8), server.getPublic());
        assertThatThrownBy(() -> HybridCipher.decrypt(packet, attacker.getPrivate()))
                .isInstanceOf(GeneralSecurityException.class);
    }

    @Test
    void truncatedPacketIsRejected() throws Exception {
        assertThatThrownBy(() -> HybridCipher.decrypt(new byte[]{0, 5, 1, 2}, server.getPrivate()))
                .isInstanceOf(GeneralSecurityException.class);
    }
}
