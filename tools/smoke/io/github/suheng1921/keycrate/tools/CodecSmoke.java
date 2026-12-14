/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.tools;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.core.MasterPasswordService;
import io.github.suheng1921.keycrate.internal.util.PasswordStrength;
import io.github.suheng1921.keycrate.internal.ui.BatchPasswordDialog;
import io.github.suheng1921.keycrate.internal.util.codec.CsvFormat;
import io.github.suheng1921.keycrate.internal.util.codec.DbcmFormat;
import io.github.suheng1921.keycrate.internal.util.codec.JsonFormat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Offline smoke test used by tools/test.ps1 on machines where the Tycho/JUnit build cannot run.
 *
 * <p>Run with the compiled bundle classes on the class path; exits with a non-zero status on
 * failure.</p>
 */
public final class CodecSmoke {

    private static int checks;
    private static int failures;

    private CodecSmoke() {
    }

    public static void main(String[] args) throws Exception {
        char[] passphrase = "smoke-test-passphrase".toCharArray();

        roundTrip(new CsvFormat(), new FormatOptions(true, null), "csv-plaintext");
        roundTrip(new JsonFormat(), new FormatOptions(true, null), "json-plaintext");
        roundTrip(new DbcmFormat(), FormatOptions.withSecrets(passphrase), "dbcm");

        byte[] csv = new CsvFormat().write(List.of(snapshot("csv")), FormatOptions.PLAIN);
        byte[] json = new JsonFormat().write(List.of(snapshot("json")), FormatOptions.PLAIN);
        check("csv has no BOM", !startsWithBom(csv));
        check("json has no BOM", !startsWithBom(json));
        check("csv hides secrets", !new String(csv, StandardCharsets.UTF_8).contains("s3cr3t"));
        check("json hides secrets", !new String(json, StandardCharsets.UTF_8).contains("s3cr3t"));

        byte[] sealed = new DbcmFormat().write(List.of(snapshot("sealed")), FormatOptions.withSecrets(passphrase));
        check("dbcm starts with magic", sealed.length > 5 && new String(sealed, 0, 5, StandardCharsets.US_ASCII).equals("DBCM1"));
        try {
            new DbcmFormat().read(sealed, FormatOptions.withSecrets("wrong".toCharArray()));
            check("dbcm rejects wrong passphrase", false);
        } catch (Exception expected) {
            check("dbcm rejects wrong passphrase", true);
        }

        masterPasswordChecks();
        strengthChecks();
        batchTargetChecks();

        System.out.println("SMOKE checks=" + checks + " failures=" + failures);
        if (failures > 0) {
            System.exit(1);
        }
    }

    /** The master password only verifies; it must not keep any session state of its own. */
    private static void masterPasswordChecks() throws Exception {
        Path dir = Files.createTempDirectory("keycrate-smoke");
        Path file = dir.resolve("master.json");
        try {
            MasterPasswordService service = new MasterPasswordService(file);
            check("master initially disabled", !service.isEnabled());
            try {
                service.verify("anything".toCharArray());
                check("verify without a master password fails", false);
            } catch (Exception expected) {
                check("verify without a master password fails", true);
            }
            try {
                service.enable("short".toCharArray());
                check("enable rejects fewer than 8 characters", false);
            } catch (Exception expected) {
                check("enable rejects fewer than 8 characters", true);
            }
            service.enable("first-secret".toCharArray());
            check("master enabled after enable()", service.isEnabled());
            boolean accepted;
            try {
                service.verify("first-secret".toCharArray());
                accepted = true;
            } catch (Exception e) {
                accepted = false;
            }
            check("verify accepts the right passphrase", accepted);
            try {
                service.verify("not-the-secret".toCharArray());
                check("verify rejects a wrong passphrase", false);
            } catch (Exception expected) {
                check("verify rejects a wrong passphrase", true);
            }
            service.change("first-secret".toCharArray(), "second-secret".toCharArray());
            boolean changed;
            try {
                service.verify("second-secret".toCharArray());
                changed = true;
            } catch (Exception e) {
                changed = false;
            }
            check("change() replaces the passphrase", changed);
            service.disable("second-secret".toCharArray());
            check("disable() removes the file", !service.isEnabled() && !Files.exists(file));
        } finally {
            if (Files.isDirectory(dir)) {
                try (var stream = Files.list(dir)) {
                    for (Path path : stream.toList()) {
                        Files.deleteIfExists(path);
                    }
                }
                Files.deleteIfExists(dir);
            }
        }
    }

    /** Strength is advice only: the rating must never throw and never block. */
    private static void strengthChecks() {
        check("short password is weak", PasswordStrength.of("abc") == PasswordStrength.Level.WEAK);
        check("empty password is weak", PasswordStrength.of("") == PasswordStrength.Level.WEAK);
        check("null password is weak", PasswordStrength.of(null) == PasswordStrength.Level.WEAK);
        check("mixed password is at least medium",
                PasswordStrength.of("Abcdefgh1").ordinal() >= PasswordStrength.Level.MEDIUM.ordinal());
        check("long mixed password is strong", PasswordStrength.of("Abcdefgh1!xyz") == PasswordStrength.Level.STRONG);
    }

    /** Only connections that currently store a password may be rewritten by a batch change. */
    private static void batchTargetChecks() {
        ConnectionSnapshot stored = new ConnectionSnapshot("stored", "mysql", "mysql8", "MySQL",
                "jdbc:mysql://db:3306/app", "root", "s3cr3t", true);
        ConnectionSnapshot integrated = new ConnectionSnapshot("integrated", "sqlite", "sqlite_jdbc", "SQLite",
                "jdbc:sqlite:sample.db", "", "", true);
        ConnectionSnapshot notSaved = new ConnectionSnapshot("not-saved", "mysql", "mysql8", "MySQL",
                "jdbc:mysql://db:3306/app", "root", "s3cr3t", false);

        check("stored password is eligible", stored.hasStoredPassword());
        check("password-less connection is not eligible", !integrated.hasStoredPassword());
        check("not-saved connection is not eligible", !notSaved.hasStoredPassword());

        List<ConnectionSnapshot> eligible = BatchPasswordDialog.eligibleForBatch(
                List.of(stored, integrated, notSaved));
        check("batch keeps only stored passwords", eligible.size() == 1 && eligible.get(0).name().equals("stored"));
        check("batch accepts null", BatchPasswordDialog.eligibleForBatch(null).isEmpty());
    }

    private static ConnectionSnapshot snapshot(String name) {
        return new ConnectionSnapshot(name, "mysql", "mysql8", "MySQL 8", "jdbc:mysql://db:3306/app", "root", "s3cr3t", true);
    }

    private static void roundTrip(ConnectionFormat format, FormatOptions options, String label) throws Exception {
        ConnectionSnapshot source = new ConnectionSnapshot("warehouse, \"primary\"", "postgresql", "postgres-jdbc", "PostgreSQL",
                "jdbc:postgresql://db:5432/app", "app_user", "p@ss \"word\"\nline2\t中文", true);
        byte[] encoded = format.write(List.of(source), options);
        List<ConnectionSnapshot> decoded = format.read(encoded, options);
        boolean same = decoded.size() == 1
                && source.name().equals(decoded.get(0).name())
                && source.url().equals(decoded.get(0).url())
                && source.userName().equals(decoded.get(0).userName())
                && source.password().equals(decoded.get(0).password());
        check(label + " round trip", same);
    }

    private static boolean startsWithBom(byte[] data) {
        return data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF;
    }

    private static void check(String name, boolean condition) {
        checks++;
        if (!condition) {
            failures++;
            System.out.println("FAIL " + name);
        } else {
            System.out.println("ok   " + name);
        }
    }
}
