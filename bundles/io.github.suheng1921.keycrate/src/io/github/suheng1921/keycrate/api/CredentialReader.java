/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.api;

import java.util.List;
import java.util.Optional;

/**
 * Reads saved connections and their credentials.
 * <p>
 * Implementations run inside the DBeaver process; the reader never parses secure-storage files
 * on its own and never persists anything.
 * </p>
 */
public interface CredentialReader {

    /**
     * @return every connection of the active project, ordered by name; never {@code null}
     * @throws CredentialException when the DBeaver workspace or project is not available
     */
    List<ConnectionSnapshot> readAll() throws CredentialException;

    /**
     * @param connectionName the display name of the connection
     * @return the matching connection, or empty when no connection carries that name
     * @throws CredentialException when the workspace is not available
     */
    Optional<ConnectionSnapshot> read(String connectionName) throws CredentialException;
}
