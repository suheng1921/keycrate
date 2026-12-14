/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV reader/writer.
 * <p>
 * Written records use {@code CRLF} line separators and only quote a field when it contains a
 * comma, a double quote, {@code CR} or {@code LF}, or starts/ends with whitespace. The reader
 * accepts {@code LF}, {@code CRLF} and a leading byte order mark so files produced by other
 * tools remain readable.
 * </p>
 */
public final class Csv {

    private Csv() {
    }

    /** Serialises rows (without trailing empty row) using {@code CRLF}. */
    public static String write(List<String[]> rows) {
        StringBuilder sb = new StringBuilder(256);
        for (int i = 0; i < rows.size(); i++) {
            if (i > 0) {
                sb.append("\r\n");
            }
            String[] row = rows.get(i);
            for (int c = 0; c < row.length; c++) {
                if (c > 0) {
                    sb.append(',');
                }
                sb.append(escape(row[c]));
            }
        }
        return sb.toString();
    }

    /** Quotes a single field when required. */
    public static String escape(String field) {
        String value = field == null ? "" : field;
        boolean quote = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0
                || (!value.isEmpty() && (value.startsWith(" ") || value.endsWith(" ")));
        if (!quote) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }

    /**
     * Parses CSV text into rows.
     *
     * @param text CSV content, may start with a byte order mark
     * @return rows, empty input yields an empty list
     */
    public static List<String[]> read(String text) {
        List<String[]> rows = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return rows;
        }
        String source = text.startsWith("\uFEFF") ? text.substring(1) : text;
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < source.length() && source.charAt(i + 1) == '"') {
                        field.append('"');
                        i += 2;
                        continue;
                    }
                    quoted = false;
                    i++;
                    continue;
                }
                field.append(c);
                i++;
                continue;
            }
            switch (c) {
                case '"' -> {
                    quoted = true;
                    i++;
                }
                case ',' -> {
                    row.add(field.toString());
                    field.setLength(0);
                    i++;
                }
                case '\r' -> {
                    if (i + 1 < source.length() && source.charAt(i + 1) == '\n') {
                        i++;
                    }
                    row.add(field.toString());
                    field.setLength(0);
                    rows.add(row.toArray(new String[0]));
                    row = new ArrayList<>();
                    i++;
                }
                case '\n' -> {
                    row.add(field.toString());
                    field.setLength(0);
                    rows.add(row.toArray(new String[0]));
                    row = new ArrayList<>();
                    i++;
                }
                default -> {
                    field.append(c);
                    i++;
                }
            }
        }
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row.toArray(new String[0]));
        }
        return rows;
    }
}
