package com.dhruvi.upimesh.crypto;

import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Base64;

/**
 * Holds the server's RSA-2048 key pair. Phones would ship with the public key; only the server
 * holds the private key.
 *
 * <p>Demo simplification: the pair is generated in memory at startup. In production it would
 * live in an HSM / cloud KMS and be rotated (see README roadmap).
 */
@Component
public class ServerKeyHolder {

    private final KeyPair keyPair;

    public ServerKeyHolder() throws NoSuchAlgorithmException {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        this.keyPair = gen.generateKeyPair();
    }

    public PublicKey publicKey() {
        return keyPair.getPublic();
    }

    PrivateKey privateKey() {
        return keyPair.getPrivate();
    }

    public String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
    }
}
