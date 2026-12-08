package com.dhruvi.upimesh.crypto;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;

/**
 * Hybrid encryption with plain JDK crypto (no Spring), so it is easy to unit test.
 *
 * <p>Why hybrid? RSA can only encrypt a few hundred bytes and is slow; AES is fast but needs a
 * shared key. So each packet gets a fresh random AES-256 key, the payload is encrypted with
 * AES-GCM (which also detects any tampering via its authentication tag), and the AES key is
 * encrypted ("wrapped") with the server's RSA public key using OAEP padding.
 *
 * <p>Wire format: [2-byte wrapped-key length][wrapped key][12-byte IV][ciphertext + 16-byte tag]
 */
public final class HybridCipher {

    private static final String RSA = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding";
    private static final String AES = "AES/GCM/NoPadding";
    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    /** Explicit SHA-256 for both OAEP digest and MGF1 (Java defaults MGF1 to SHA-1 otherwise). */
    private static final OAEPParameterSpec OAEP = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private static final SecureRandom RANDOM = new SecureRandom();

    private HybridCipher() {
    }

    public static byte[] encrypt(byte[] plaintext, PublicKey serverPublicKey) throws GeneralSecurityException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256, RANDOM);
        SecretKey aesKey = keyGen.generateKey();

        byte[] iv = new byte[IV_BYTES];
        RANDOM.nextBytes(iv);

        Cipher aes = Cipher.getInstance(AES);
        aes.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(TAG_BITS, iv));
        byte[] body = aes.doFinal(plaintext);

        Cipher rsa = Cipher.getInstance(RSA);
        rsa.init(Cipher.ENCRYPT_MODE, serverPublicKey, OAEP);
        byte[] wrappedKey = rsa.doFinal(aesKey.getEncoded());

        return ByteBuffer.allocate(2 + wrappedKey.length + IV_BYTES + body.length)
                .putShort((short) wrappedKey.length)
                .put(wrappedKey)
                .put(iv)
                .put(body)
                .array();
    }

    /** Throws if the packet was modified anywhere (bad RSA block or failed GCM tag check). */
    public static byte[] decrypt(byte[] packet, PrivateKey serverPrivateKey) throws GeneralSecurityException {
        try {
            ByteBuffer buf = ByteBuffer.wrap(packet);
            int keyLen = Short.toUnsignedInt(buf.getShort());
            if (keyLen == 0 || keyLen > buf.remaining() - IV_BYTES) {
                throw new GeneralSecurityException("Malformed packet header");
            }
            byte[] wrappedKey = new byte[keyLen];
            buf.get(wrappedKey);
            byte[] iv = new byte[IV_BYTES];
            buf.get(iv);
            byte[] body = new byte[buf.remaining()];
            buf.get(body);

            Cipher rsa = Cipher.getInstance(RSA);
            rsa.init(Cipher.DECRYPT_MODE, serverPrivateKey, OAEP);
            SecretKey aesKey = new SecretKeySpec(rsa.doFinal(wrappedKey), "AES");

            Cipher aes = Cipher.getInstance(AES);
            aes.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(TAG_BITS, iv));
            return aes.doFinal(body);
        } catch (java.nio.BufferUnderflowException e) {
            throw new GeneralSecurityException("Truncated packet", e);
        }
    }
}
