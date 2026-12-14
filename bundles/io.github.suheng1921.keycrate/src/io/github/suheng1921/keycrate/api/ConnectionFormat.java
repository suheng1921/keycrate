/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.api;

import java.util.List;

/**
 * A serialization format for connection snapshots (CSV, JSON, encrypted package, ...).
 * <p>
 * Implementations are stateless and must be safe to use from the UI thread for small inputs;
 * file I/O is done by the caller.
 * </p>
 */
public interface ConnectionFormat {

    /** Stable identifier, also used in documentation and tests. */
    String id();

    /** Human readable name, already localized by the caller when needed. */
    String displayName();

    /** Suffix including the dot, for example {@code ".csv"}. */
    String fileExtension();

    /** {@code true} when the payload is encrypted and needs a passphrase. */
    boolean isEncrypted();

    /**
     * Serializes the rows.
     *
     * @param rows    connections to write
     * @param options what may be written, including the passphrase for encrypted formats
     * @return the encoded payload
     * @throws CredentialException when the rows cannot be encoded (for example a missing passphrase)
     */
    byte[] write(List<ConnectionSnapshot> rows, FormatOptions options) throws CredentialException;

    /**
     * Parses a payload.
     *
     * @param content       raw file content or clipboard text
     * @param formatOptions options carrying the passphrase for encrypted payloads
     * @return the parsed connections, in file order
     * @throws CredentialException when the payload is malformed or the passphrase is wrong
     */
    List<ConnectionSnapshot> read(byte[] content, FormatOptions formatOptions) throws CredentialException;
}
