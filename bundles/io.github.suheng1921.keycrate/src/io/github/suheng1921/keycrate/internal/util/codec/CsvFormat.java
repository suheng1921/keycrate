/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util.codec;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.util.Csv;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Plain CSV export/import format (RFC 4180, CRLF, UTF-8 without BOM). */
public final class CsvFormat implements ConnectionFormat {

    /** Columns in output order; also the minimum accepted header for input. */
    public static final String[] COLUMNS = {
        "name", "provider", "driverId", "driverName", "url", "userName", "password", "savePassword"
    };

    private static final String ID = "csv";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "CSV";
    }

    @Override
    public String fileExtension() {
        return "csv";
    }

    @Override
    public boolean isEncrypted() {
        return false;
    }

    @Override
    public byte[] write(List<ConnectionSnapshot> connections, FormatOptions options) {
        boolean withPasswords = options != null && options.includePasswords();
        List<String[]> rows = new ArrayList<>();
        rows.add(COLUMNS.clone());
        for (ConnectionSnapshot connection : connections) {
            rows.add(new String[] {
                connection.name(),
                connection.provider(),
                connection.driverId(),
                connection.driverName(),
                connection.url(),
                connection.userName(),
                withPasswords ? connection.password() : "",
                Boolean.toString(connection.savePassword())
            });
        }
        return Csv.write(rows).getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public List<ConnectionSnapshot> read(byte[] content, FormatOptions options) throws CredentialException {
        if (content == null || content.length == 0) {
            throw new CredentialException("The CSV file is empty");
        }
        List<String[]> rows = Csv.read(new String(content, StandardCharsets.UTF_8));
        if (rows.isEmpty()) {
            throw new CredentialException("The CSV file is empty");
        }
        String[] header = rows.get(0);
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < header.length; i++) {
            index.put(header[i].trim().toLowerCase(Locale.ROOT), i);
        }
        if (!index.containsKey("name") || (!index.containsKey("url") && !index.containsKey("drivername"))) {
            throw new CredentialException("The CSV header must contain at least 'name' and 'url' columns");
        }
        List<ConnectionSnapshot> result = new ArrayList<>();
        for (int r = 1; r < rows.size(); r++) {
            String[] row = rows.get(r);
            if (isEmptyRow(row)) {
                continue;
            }
            String name = value(row, index, "name");
            if (name.isBlank()) {
                throw new CredentialException("Row " + (r + 1) + " has no connection name");
            }
            result.add(new ConnectionSnapshot(
                    name,
                    value(row, index, "provider"),
                    value(row, index, "driverid"),
                    value(row, index, "drivername"),
                    value(row, index, "url"),
                    value(row, index, "username"),
                    value(row, index, "password"),
                    Boolean.parseBoolean(value(row, index, "savepassword"))));
        }
        return result;
    }

    private static boolean isEmptyRow(String[] row) {
        return Arrays.stream(row).allMatch(cell -> cell == null || cell.isBlank());
    }

    private static String value(String[] row, Map<String, Integer> index, String column) {
        Integer position = index.get(column);
        if (position == null || position >= row.length) {
            return "";
        }
        String cell = row[position];
        return cell == null ? "" : cell;
    }
}
