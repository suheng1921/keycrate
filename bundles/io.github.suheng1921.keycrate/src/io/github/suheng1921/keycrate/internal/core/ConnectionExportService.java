/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.core;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Serialises connections with one of the registered {@link ConnectionFormat}s.
 * <p>
 * Text formats are always encoded as <em>UTF-8 without byte order mark</em>.
 * </p>
 */
public final class ConnectionExportService {

    private final io.github.suheng1921.keycrate.internal.util.codec.FormatRegistry formats;

    public ConnectionExportService(io.github.suheng1921.keycrate.internal.util.codec.FormatRegistry formats) {
        this.formats = formats;
    }

    public byte[] render(String formatId, List<ConnectionSnapshot> connections, FormatOptions options)
            throws CredentialException {
        ConnectionFormat format = formats.byId(formatId);
        if (format == null) {
            throw new CredentialException("Unknown export format: " + formatId);
        }
        if (format.isEncrypted() && (options == null || !options.hasPassphrase())) {
            throw new CredentialException("Format " + format.displayName() + " requires a passphrase");
        }
        try {
            return format.write(connections, options == null ? FormatOptions.PLAIN : options);
        } catch (CredentialException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new CredentialException("Cannot export connections: " + e.getMessage(), e);
        }
    }

    /** Renders a text payload for the clipboard. */
    public String renderText(String formatId, List<ConnectionSnapshot> connections, FormatOptions options)
            throws CredentialException {
        return new String(render(formatId, connections, options), StandardCharsets.UTF_8);
    }

    /** Writes the payload to {@code target}, overwriting an existing file. */
    public void write(Path target, String formatId, List<ConnectionSnapshot> connections, FormatOptions options)
            throws CredentialException {
        if (target == null) {
            throw new CredentialException("No export file was selected");
        }
        byte[] payload = render(formatId, connections, options);
        try {
            Files.write(target, payload);
        } catch (IOException e) {
            throw new CredentialException("Cannot write " + target + ": " + e.getMessage(), e);
        }
    }
}
