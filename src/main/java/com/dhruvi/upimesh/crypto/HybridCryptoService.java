package com.dhruvi.upimesh.crypto;

import com.dhruvi.upimesh.dto.PaymentInstruction;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Base64;

/** Turns a PaymentInstruction into a Base64 ciphertext and back. */
@Service
public class HybridCryptoService {

    private final ServerKeyHolder keys;
    private final ObjectMapper objectMapper;

    public HybridCryptoService(ServerKeyHolder keys, ObjectMapper objectMapper) {
        this.keys = keys;
        this.objectMapper = objectMapper;
    }

    /** Runs on the sender's phone in real life; here the simulator calls it. */
    public String encrypt(PaymentInstruction instruction) {
        try {
            byte[] json = objectMapper.writeValueAsBytes(instruction);
            return Base64.getEncoder().encodeToString(HybridCipher.encrypt(json, keys.publicKey()));
        } catch (Exception e) {
            throw new CryptoException("Encryption failed", e);
        }
    }

    /** @throws CryptoException if the ciphertext is tampered, truncated or not ours */
    public PaymentInstruction decrypt(String base64Ciphertext) {
        try {
            byte[] packet = Base64.getDecoder().decode(base64Ciphertext);
            byte[] json = HybridCipher.decrypt(packet, keys.privateKey());
            return objectMapper.readValue(json, PaymentInstruction.class);
        } catch (Exception e) {
            throw new CryptoException("Packet could not be decrypted (tampered or corrupt)", e);
        }
    }

    public static class CryptoException extends RuntimeException {
        public CryptoException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
