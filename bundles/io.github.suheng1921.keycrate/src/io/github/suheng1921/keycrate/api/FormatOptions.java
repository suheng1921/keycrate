/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.api;

/**
 * Knobs passed to {@link ConnectionFormat} implementations.
 *
 * @param includePasswords when {@code false} passwords are replaced by {@code null}
 * @param passphrase       passphrase for encrypted formats; ignored by plain formats
 */
public record FormatOptions(boolean includePasswords, char[] passphrase) {

    public static final FormatOptions PLAIN = new FormatOptions(false, null);

    public FormatOptions {
        passphrase = passphrase == null ? null : passphrase.clone();
    }

    public static FormatOptions withSecrets(char[] passphrase) {
        return new FormatOptions(true, passphrase);
    }

    public boolean hasPassphrase() {
        return passphrase != null && passphrase.length > 0;
    }
}
