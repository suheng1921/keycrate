/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.util.codec.CsvFormat;
import io.github.suheng1921.keycrate.internal.util.codec.DbcmFormat;
import io.github.suheng1921.keycrate.internal.util.codec.JsonFormat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Round-trip tests for the three public formats. */
class ConnectionFormatTest {

    private static final char[] PASSPHRASE = "correct horse battery".toCharArray();

    private static ConnectionSnapshot sample(String name, String password) {
        return new ConnectionSnapshot(name, "mysql", "mysql8", "MySQL 8", "jdbc:mysql://db:3306/app", "root", password, true);
    }

    private static void assertRoundTrip(ConnectionFormat format, FormatOptions options) throws Exception {
        ConnectionSnapshot source = sample("warehouse, \"primary\"", "p@ss \"word\"\nline2\t中文");
        byte[] encoded = format.write(List.of(source), options);
        assertTrue(encoded.length > 0, format.id() + " wrote nothing");
        List<ConnectionSnapshot> decoded = format.read(encoded, options);
        assertEquals(1, decoded.size());
        ConnectionSnapshot copy = decoded.get(0);
        assertEquals(source.name(), copy.name());
        assertEquals(source.provider(), copy.provider());
        assertEquals(source.driverId(), copy.driverId());
        assertEquals(source.driverName(), copy.driverName());
        assertEquals(source.url(), copy.url());
        assertEquals(source.userName(), copy.userName());
        assertEquals(source.savePassword(), copy.savePassword());
        if (options.includePasswords()) {
            assertEquals(source.password(), copy.password());
        }
    }

    @Test
    void csvRoundTripKeepsSecrets() throws Exception {
        assertRoundTrip(new CsvFormat(), new FormatOptions(true, null));
    }

    @Test
    void csvWithoutSecretsDropsPasswords() throws Exception {
        byte[] encoded = new CsvFormat().write(List.of(sample("a", "secret-value")), FormatOptions.PLAIN);
        String text = new String(encoded, StandardCharsets.UTF_8);
        assertFalse(text.contains("secret-value"));
        List<ConnectionSnapshot> decoded = new CsvFormat().read(encoded, FormatOptions.PLAIN);
        assertEquals("", decoded.get(0).password());
    }

    @Test
    void jsonRoundTripKeepsSecrets() throws Exception {
        assertRoundTrip(new JsonFormat(), new FormatOptions(true, null));
    }

    @Test
    void jsonWithoutSecretsDropsPasswords() throws Exception {
        byte[] encoded = new JsonFormat().write(List.of(sample("a", "secret-value")), FormatOptions.PLAIN);
        String text = new String(encoded, StandardCharsets.UTF_8);
        assertFalse(text.contains("secret-value"));
        assertTrue(text.contains("\"schemaVersion\""));
    }

    @Test
    void dbcmRoundTripKeepsSecrets() throws Exception {
        assertRoundTrip(new DbcmFormat(), FormatOptions.withSecrets(PASSPHRASE));
    }

    @Test
    void dbcmRejectsWrongPassphrase() throws Exception {
        DbcmFormat format = new DbcmFormat();
        byte[] encoded = format.write(List.of(sample("a", "secret")), FormatOptions.withSecrets(PASSPHRASE));
        assertThrows(Exception.class, () -> format.read(encoded, FormatOptions.withSecrets("wrong".toCharArray())));
    }

    @Test
    void encodedTextStartsWithNoByteOrderMark() throws Exception {
        byte[] csv = new CsvFormat().write(List.of(sample("a", "b")), FormatOptions.PLAIN);
        byte[] json = new JsonFormat().write(List.of(sample("a", "b")), FormatOptions.PLAIN);
        assertFalse(csv.length >= 3 && (csv[0] & 0xFF) == 0xEF && (csv[1] & 0xFF) == 0xBB && (csv[2] & 0xFF) == 0xBF);
        assertFalse(json.length >= 3 && (json[0] & 0xFF) == 0xEF && (json[1] & 0xFF) == 0xBB && (json[2] & 0xFF) == 0xBF);
        assertNotNull(new String(json, StandardCharsets.UTF_8));
    }
}
