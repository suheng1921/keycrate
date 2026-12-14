/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util;

import io.github.suheng1921.keycrate.api.CredentialException;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Passphrase based symmetric encryption used by the encrypted export container.
 * <p>
 * Key derivation: PBKDF2-HMAC-SHA256 (200 000 iterations, 16 byte random salt, 256 bit key).
 * Encryption: AES-256/GCM/NoPadding with a random 12 byte IV and a 16 byte authentication tag.
 * </p>
 */
public final class SecretBox {

    /** Salt length in bytes. */
    public static final int SALT_LENGTH = 16;
    /** IV length in bytes. */
    public static final int IV_LENGTH = 12;
    /** Authentication tag length in bytes. */
    public static final int TAG_LENGTH = 16;
    /** Default PBKDF2 iteration count. */
    public static final int DEFAULT_ITERATIONS = 200_000;
    /** Derived key length in bits. */
    public static final int KEY_BITS = 256;

    private static final String KDF = "PBKDF2WithHmacSHA256";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final SecureRandom RANDOM = new SecureRandom();

    private SecretBox() {
    }

    /** Encrypted payload with all material required for decryption. */
    public record Sealed(int iterations, byte[] salt, byte[] iv, byte[] ciphertext, byte[] tag) {

        public Sealed {
            salt = salt == null ? new byte[0] : salt.clone();
            iv = iv == null ? new byte[0] : iv.clone();
            ciphertext = ciphertext == null ? new byte[0] : ciphertext.clone();
            tag = tag == null ? new byte[0] : tag.clone();
        }
    }

    public static byte[] randomBytes(int length) {
        byte[] bytes = new byte[length];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    public static byte[] deriveKey(char[] password, byte[] salt, int iterations) throws CredentialException {
        if (password == null || password.length == 0) {
            throw new CredentialException("Passphrase must not be empty");
        }
        if (salt == null || salt.length < SALT_LENGTH) {
            throw new CredentialException("Salt is too short");
        }
        if (iterations < 10_000) {
            throw new CredentialException("Iteration count is too low");
        }
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF);
            byte[] key = factory.generateSecret(spec).getEncoded();
            try {
                return key.clone();
            } finally {
                Arrays.fill(key, (byte) 0);
            }
        } catch (GeneralSecurityException e) {
            throw new CredentialException("Cannot derive key: " + e.getMessage(), e);
        } finally {
            spec.clearPassword();
        }
    }

    public static Sealed seal(byte[] plaintext, char[] password) throws CredentialException {
        return seal(plaintext, password, DEFAULT_ITERATIONS);
    }

    public static Sealed seal(byte[] plaintext, char[] password, int iterations) throws CredentialException {
        byte[] salt = randomBytes(SALT_LENGTH);
        byte[] iv = randomBytes(IV_LENGTH);
        byte[] key = deriveKey(password, salt, iterations);
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_LENGTH * 8, iv));
            byte[] combined = cipher.doFinal(plaintext == null ? new byte[0] : plaintext);
            int split = combined.length - TAG_LENGTH;
            byte[] ciphertext = Arrays.copyOfRange(combined, 0, split);
            byte[] tag = Arrays.copyOfRange(combined, split, combined.length);
            return new Sealed(iterations, salt, iv, ciphertext, tag);
        } catch (GeneralSecurityException e) {
            throw new CredentialException("Cannot encrypt payload: " + e.getMessage(), e);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public static byte[] open(Sealed sealed, char[] password) throws CredentialException {
        if (sealed == null) {
            throw new CredentialException("Sealed payload is missing");
        }
        byte[] key = deriveKey(password, sealed.salt(), sealed.iterations());
        try {
            Cipher cipher = Cipher.getInstance(CIPHER);
            SecretKey secretKey = new SecretKeySpec(key, "AES");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH * 8, sealed.iv()));
            byte[] combined = new byte[sealed.ciphertext().length + sealed.tag().length];
            System.arraycopy(sealed.ciphertext(), 0, combined, 0, sealed.ciphertext().length);
            System.arraycopy(sealed.tag(), 0, combined, sealed.ciphertext().length, sealed.tag().length);
            return cipher.doFinal(combined);
        } catch (GeneralSecurityException e) {
            throw new CredentialException("Wrong passphrase or corrupted data", e);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Wipes a {@code char[]} derived from a passphrase. */
    public static void wipe(char[] secret) {
        if (secret != null) {
            Arrays.fill(secret, '\0');
        }
    }

    /** Encodes a passphrase to UTF-8 bytes; callers must wipe the result. */
    public static byte[] utf8(char[] secret) {
        if (secret == null) {
            return new byte[0];
        }
        CharBuffer buffer = CharBuffer.wrap(secret);
        return StandardCharsets.UTF_8.encode(buffer).array();
    }
}
