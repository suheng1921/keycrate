/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.api;

/**
 * Signals that connections or credentials could not be read, exported or imported.
 */
public class CredentialException extends Exception {

    private static final long serialVersionUID = 1L;

    public CredentialException(String message) {
        super(message);
    }

    public CredentialException(String message, Throwable cause) {
        super(message, cause);
    }
}
