/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.core;

import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.internal.util.Json;
import io.github.suheng1921.keycrate.internal.util.SecretBox;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.jkiss.dbeaver.runtime.DBWorkbench;

/**
 * Optional master password that guards revealing, exporting, importing and bulk-changing passwords.
 * <p>
 * The verifier file lives next to the DBeaver workspace metadata and contains a PBKDF2 salt plus an
 * HMAC of a fixed string. The passphrase itself is never stored and the derived key is never kept in
 * memory: verifying a passphrase only answers "is this the right one", it does not open a timed
 * session. Keeping the "already verified" flag is the caller's job.
 * </p>
 */
public final class MasterPasswordService {

    private static final String FILE_NAME = "keycrate/master.json";
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final String VERIFIER_TEXT = "keycrate-master-password-v1";
    private static final int VERSION = 1;
    private static final int MIN_LENGTH = 8;

    private final Path explicitFile;

    /**
     * Resolved location, remembered after the first lookup. DBeaver answers
     * {@code getLocalConfigurationFile} from whichever configuration controller is active, and the
     * answer can change once the workbench finishes starting. The verifier file is private to
     * KeyCrate, so pinning the first answer keeps writing, checking and reporting in agreement.
     */
    private Path resolved;

    /** Uses the DBeaver workspace metadata folder. */
    public MasterPasswordService() {
        this(null);
    }

    /** Pins the verifier file to an explicit location (used by the offline tests). */
    public MasterPasswordService(Path file) {
        this.explicitFile = file;
    }

    /** Minimum length accepted by {@link #enable(char[])}; strength beyond that is the user's call. */
    public static int minimumLength() {
        return MIN_LENGTH;
    }

    /** Location of the verifier file. */
    public Path file() {
        if (explicitFile != null) {
            return explicitFile;
        }
        if (resolved != null) {
            return resolved;
        }
        try {
            resolved = DBWorkbench.getPlatform().getLocalConfigurationFile(FILE_NAME);
        } catch (RuntimeException e) {
            resolved = Path.of(System.getProperty("user.home"), ".keycrate", "master.json");
        }
        return resolved;
    }

    public boolean isEnabled() {
        try {
            return Files.isRegularFile(file());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Creates the verifier file. */
    public void enable(char[] passphrase) throws CredentialException {
        if (passphrase == null || passphrase.length < MIN_LENGTH) {
            throw new CredentialException("The master password must be at least " + MIN_LENGTH + " characters long");
        }
        byte[] salt = SecretBox.randomBytes(SecretBox.SALT_LENGTH);
        int iterations = SecretBox.DEFAULT_ITERATIONS;
        String verifier = computeVerifier(passphrase, salt, iterations);
        Json.Obj root = Json.object()
                .putNumber("version", VERSION)
                .putString("algorithm", ALGORITHM)
                .putNumber("iterations", iterations)
                .putString("salt", Base64.getEncoder().encodeToString(salt))
                .putString("verifier", verifier)
                .putString("createdAt", Instant.now().toString());
        Path target = file();
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, Json.write(root).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new CredentialException("Cannot write " + target + ": " + e.getMessage(), e);
        }
    }

    /** Replaces the passphrase after verifying the current one. */
    public void change(char[] current, char[] next) throws CredentialException {
        verify(current);
        enable(next);
    }

    /** Removes the verifier file (the gate is disabled afterwards). */
    public void disable(char[] current) throws CredentialException {
        verify(current);
        try {
            Files.deleteIfExists(file());
        } catch (IOException e) {
            throw new CredentialException("Cannot delete " + file() + ": " + e.getMessage(), e);
        }
    }

    /** Verifies a passphrase; throws when it is wrong or when no master password is configured. */
    public void verify(char[] passphrase) throws CredentialException {
        Json.Obj root = readFile();
        int iterations = root.integer("iterations", SecretBox.DEFAULT_ITERATIONS);
        byte[] salt = decode(root.string("salt", ""));
        String expected = root.string("verifier", "");
        String actual = computeVerifier(passphrase, salt, iterations);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
            throw new CredentialException("The master password is not correct");
        }
    }

    private Json.Obj readFile() throws CredentialException {
        Path source = file();
        if (!Files.isRegularFile(source)) {
            throw new CredentialException("No master password is configured");
        }
        try {
            String text = Files.readString(source, StandardCharsets.UTF_8);
            if (!(Json.parse(text) instanceof Json.Obj root)) {
                throw new CredentialException("The master password file is corrupted");
            }
            if (root.integer("version", VERSION) != VERSION) {
                throw new CredentialException("Unsupported master password file version");
            }
            return root;
        } catch (IOException e) {
            throw new CredentialException("Cannot read " + source + ": " + e.getMessage(), e);
        } catch (Json.JsonException e) {
            throw new CredentialException("The master password file is corrupted: " + e.getMessage(), e);
        }
    }

    private static byte[] decode(String base64) throws CredentialException {
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            throw new CredentialException("The master password file is corrupted (invalid salt)");
        }
    }

    private static String computeVerifier(char[] passphrase, byte[] salt, int iterations) throws CredentialException {
        byte[] key = SecretBox.deriveKey(passphrase, salt, iterations);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(VERIFIER_TEXT.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new CredentialException("Cannot compute the verifier: " + e.getMessage(), e);
        } finally {
            java.util.Arrays.fill(key, (byte) 0);
        }
    }
}
