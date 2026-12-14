/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.tools;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.core.ConnectionExportService;
import io.github.suheng1921.keycrate.internal.util.PasswordStrength;
import io.github.suheng1921.keycrate.internal.util.codec.CsvFormat;
import io.github.suheng1921.keycrate.internal.util.codec.DbcmFormat;
import io.github.suheng1921.keycrate.internal.util.codec.FormatRegistry;
import io.github.suheng1921.keycrate.internal.util.codec.JsonFormat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Dependency-free smoke test used by {@code tools/test.ps1 -JdkOnly} in CI.
 *
 * <p>Only the part of the bundle that compiles without DBeaver, SWT or OSGi on the
 * class path is exercised: the public formats, the export service, the password
 * strength rating and the "does this connection store a password" rule.</p>
 *
 * <p>Exits with a non-zero status on failure.</p>
 */
public final class JdkOnlySmoke {

    private static int checks;
    private static int failures;

    private JdkOnlySmoke() {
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
        check("dbcm starts with magic",
                sealed.length > 5 && new String(sealed, 0, 5, StandardCharsets.US_ASCII).equals("DBCM1"));
        try {
            new DbcmFormat().read(sealed, FormatOptions.withSecrets("wrong".toCharArray()));
            check("dbcm rejects wrong passphrase", false);
        } catch (Exception expected) {
            check("dbcm rejects wrong passphrase", true);
        }

        registryChecks();
        exportChecks();
        strengthChecks();
        storedPasswordChecks();

        System.out.println("SMOKE checks=" + checks + " failures=" + failures);
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void registryChecks() {
        FormatRegistry registry = FormatRegistry.withDefaults();
        check("registry has csv, json and dbcm", registry.all().size() == 3);
        check("registry finds csv by id", registry.byId("csv") != null && "csv".equals(registry.byId("csv").id()));
        check("registry finds dbcm by extension and marks it encrypted",
                registry.byExtension("dbcm") != null && registry.byExtension("dbcm").isEncrypted());
        check("registry returns null for an unknown id", registry.byId("nope") == null);
        check("registry returns null for an unknown extension", registry.byExtension("nope") == null);
    }

    private static void exportChecks() throws Exception {
        FormatRegistry registry = FormatRegistry.withDefaults();
        ConnectionExportService exporter = new ConnectionExportService(registry);
        List<ConnectionSnapshot> rows = List.of(snapshot("exported"));

        String text = exporter.renderText("json", rows, FormatOptions.PLAIN);
        check("export renders json text without the secret",
                text.contains("exported") && !text.contains("s3cr3t"));

        Path dir = Files.createTempDirectory("keycrate-jdkonly");
        Path file = dir.resolve("export.csv");
        try {
            exporter.write(file, "csv", rows, FormatOptions.PLAIN);
            byte[] written = Files.readAllBytes(file);
            check("exported file has no BOM", !startsWithBom(written));
            check("exported file keeps the rows",
                    new String(written, StandardCharsets.UTF_8).contains("exported"));
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }

        try {
            exporter.render("unknown", rows, FormatOptions.PLAIN);
            check("unknown export format is rejected", false);
        } catch (CredentialException expected) {
            check("unknown export format is rejected", true);
        }
        try {
            exporter.render("dbcm", rows, FormatOptions.PLAIN);
            check("dbcm export without a passphrase is rejected", false);
        } catch (CredentialException expected) {
            check("dbcm export without a passphrase is rejected", true);
        }
    }

    private static void strengthChecks() {
        check("short password is weak", PasswordStrength.of("abc") == PasswordStrength.Level.WEAK);
        check("empty password is weak", PasswordStrength.of("") == PasswordStrength.Level.WEAK);
        check("null password is weak", PasswordStrength.of(null) == PasswordStrength.Level.WEAK);
        check("mixed password is at least medium",
                PasswordStrength.of("Abcdefgh1").ordinal() >= PasswordStrength.Level.MEDIUM.ordinal());
        check("long mixed password is strong", PasswordStrength.of("Abcdefgh1!xyz") == PasswordStrength.Level.STRONG);
    }

    private static void storedPasswordChecks() {
        ConnectionSnapshot stored = new ConnectionSnapshot("stored", "mysql", "mysql8", "MySQL",
                "jdbc:mysql://db:3306/app", "root", "s3cr3t", true);
        ConnectionSnapshot integrated = new ConnectionSnapshot("integrated", "sqlite", "sqlite_jdbc", "SQLite",
                "jdbc:sqlite:sample.db", "", "", true);
        ConnectionSnapshot notSaved = new ConnectionSnapshot("not-saved", "mysql", "mysql8", "MySQL",
                "jdbc:mysql://db:3306/app", "root", "s3cr3t", false);
        check("stored password is eligible", stored.hasStoredPassword());
        check("password-less connection is not eligible", !integrated.hasStoredPassword());
        check("not-saved connection is not eligible", !notSaved.hasStoredPassword());
    }

    private static ConnectionSnapshot snapshot(String name) {
        return new ConnectionSnapshot(name, "mysql", "mysql8", "MySQL 8",
                "jdbc:mysql://db:3306/app", "root", "s3cr3t", true);
    }

    private static void roundTrip(ConnectionFormat format, FormatOptions options, String label) throws Exception {
        ConnectionSnapshot source = new ConnectionSnapshot("warehouse, \"primary\"", "postgresql", "postgres-jdbc",
                "PostgreSQL", "jdbc:postgresql://db:5432/app", "app_user", "p@ss \"word\"\nline2\t\u4e2d\u6587", true);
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
