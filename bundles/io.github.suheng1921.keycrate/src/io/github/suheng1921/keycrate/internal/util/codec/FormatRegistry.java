/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util.codec;

import io.github.suheng1921.keycrate.api.ConnectionFormat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Registry of the formats offered by the export/import dialogs. */
public final class FormatRegistry {

    private final Map<String, ConnectionFormat> formats = new LinkedHashMap<>();

    /** Registry with the built-in CSV, JSON and {@code .dbcm} formats. */
    public static FormatRegistry withDefaults() {
        FormatRegistry registry = new FormatRegistry();
        registry.register(new CsvFormat());
        registry.register(new JsonFormat());
        registry.register(new DbcmFormat());
        return registry;
    }

    public FormatRegistry register(ConnectionFormat format) {
        formats.put(format.id().toLowerCase(Locale.ROOT), format);
        return this;
    }

    public List<ConnectionFormat> all() {
        return List.copyOf(new ArrayList<>(formats.values()));
    }

    public ConnectionFormat byId(String id) {
        return id == null ? null : formats.get(id.toLowerCase(Locale.ROOT));
    }

    public ConnectionFormat byExtension(String extension) {
        if (extension == null) {
            return null;
        }
        String normalized = extension.toLowerCase(Locale.ROOT);
        for (ConnectionFormat format : formats.values()) {
            if (format.fileExtension().equalsIgnoreCase(normalized)) {
                return format;
            }
        }
        return null;
    }

    /** Formats that can only store data when a passphrase is supplied. */
    public List<ConnectionFormat> encrypted() {
        List<ConnectionFormat> result = new ArrayList<>();
        for (ConnectionFormat format : formats.values()) {
            if (format.isEncrypted()) {
                result.add(format);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
