package com.example.energier.server.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

/**
 * Opaque, deterministic external identifiers for database rows.
 * Internal numeric ids never leave the API; existing numeric request values
 * remain accepted for a controlled transition, while emitted values are
 * authenticated encryption tokens bound to the DTO type and field name.
 */
@Component
public class PublicIdCodec {
    private static final String PREFIX = "p_";
    private static final int MAX_TOKEN_LENGTH = 512;
    private static volatile PublicIdCodec instance;

    private final SecretKeySpec encryptionKey;
    private final SecretKeySpec nonceKey;
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
    private final Base64.Decoder decoder = Base64.getUrlDecoder();

    public PublicIdCodec(@Value("${app.public-id-secret:${PUBLIC_ID_SECRET:${spring.app.jwtSecret}}}") String secret) {
        if (secret == null || secret.length() < 16) {
            throw new IllegalStateException("PUBLIC_ID_SECRET or JWT_SECRET is required");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            encryptionKey = new SecretKeySpec(digest.digest(("volts-public-id-encryption-v1:" + secret)
                    .getBytes(StandardCharsets.UTF_8)), "AES");
            nonceKey = new SecretKeySpec(digest.digest(("volts-public-id-nonce-v1:" + secret)
                    .getBytes(StandardCharsets.UTF_8)), "HmacSHA256");
        } catch (Exception e) {
            throw new IllegalStateException("Could not initialize public id codec", e);
        }
        instance = this;
    }

    static PublicIdCodec require() {
        PublicIdCodec codec = instance;
        if (codec == null) throw new IllegalStateException("Public id codec is not initialized");
        return codec;
    }

    public String encode(String context, long value) {
        if (value <= 0) throw new IllegalArgumentException("Identifier must be positive");
        String plaintext = context + "|" + value;
        byte[] bytes = plaintext.getBytes(StandardCharsets.UTF_8);
        try {
            byte[] nonce = Arrays.copyOf(hmac(bytes), 12);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey, new GCMParameterSpec(128, nonce));
            byte[] encrypted = cipher.doFinal(bytes);
            byte[] combined = new byte[nonce.length + encrypted.length];
            System.arraycopy(nonce, 0, combined, 0, nonce.length);
            System.arraycopy(encrypted, 0, combined, nonce.length, encrypted.length);
            return PREFIX + encoder.encodeToString(combined);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encode public identifier", e);
        }
    }

    /** Decodes an opaque token or a legacy positive number; rejects arbitrary strings. */
    public long decode(String value) {
        if (value == null) throw new IllegalArgumentException("Identifier is required");
        String token = value.trim();
        if (token.isEmpty() || token.length() > MAX_TOKEN_LENGTH) {
            throw new IllegalArgumentException("Invalid identifier");
        }
        if (!token.startsWith(PREFIX)) {
            if (!token.matches("[1-9][0-9]{0,17}")) throw new IllegalArgumentException("Invalid identifier");
            return Long.parseLong(token);
        }
        try {
            byte[] combined = decoder.decode(token.substring(PREFIX.length()));
            if (combined.length < 12 + 16) throw new IllegalArgumentException("Invalid identifier");
            byte[] nonce = Arrays.copyOfRange(combined, 0, 12);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey, new GCMParameterSpec(128, nonce));
            String plaintext = new String(cipher.doFinal(combined, 12, combined.length - 12), StandardCharsets.UTF_8);
            int separator = plaintext.lastIndexOf('|');
            if (separator < 0) throw new IllegalArgumentException("Invalid identifier");
            String numeric = plaintext.substring(separator + 1);
            if (!numeric.matches("[1-9][0-9]{0,17}")) throw new IllegalArgumentException("Invalid identifier");
            return Long.parseLong(numeric);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid identifier");
        }
    }

    private byte[] hmac(byte[] input) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(nonceKey);
        return mac.doFinal(input);
    }
}
