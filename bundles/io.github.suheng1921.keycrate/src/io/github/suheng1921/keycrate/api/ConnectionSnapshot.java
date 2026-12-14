/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.api;

import java.util.Objects;

/**
 * Immutable view of one saved DBeaver connection.
 * <p>
 * The password is the plain-text value resolved in-process from DBeaver's own secure storage.
 * It is {@code null} when the connection has no stored password (integrated authentication,
 * "do not save password", or a connection that was never used).
 * </p>
 */
public record ConnectionSnapshot(
        String name,
        String provider,
        String driverId,
        String driverName,
        String url,
        String userName,
        String password,
        boolean savePassword) {

    public ConnectionSnapshot {
        Objects.requireNonNull(name, "name");
        provider = nullToEmpty(provider);
        driverId = nullToEmpty(driverId);
        driverName = nullToEmpty(driverName);
        url = nullToEmpty(url);
        userName = nullToEmpty(userName);
    }

    /** A new snapshot for the same connection with a different stored password. */
    public ConnectionSnapshot withPassword(String newPassword) {
        return new ConnectionSnapshot(name, provider, driverId, driverName, url, userName,
                newPassword, savePassword);
    }

    /** A new snapshot for the same connection with a different user name. */
    public ConnectionSnapshot withUserName(String newUserName) {
        return new ConnectionSnapshot(name, provider, driverId, driverName, url, newUserName,
                password, savePassword);
    }

    /** A new snapshot for the same connection with a different URL. */
    public ConnectionSnapshot withUrl(String newUrl) {
        return new ConnectionSnapshot(name, provider, driverId, driverName, newUrl, userName,
                password, savePassword);
    }

    /** {@code true} when a non-empty password is available. */
    public boolean hasPassword() {
        return password != null && !password.isEmpty();
    }

    /**
     * {@code true} when DBeaver holds a password for this connection that KeyCrate could rewrite.
     * <p>
     * The {@code savePassword} flag alone is not enough: DBeaver keeps it set for connections such
     * as the bundled SQLite sample and for integrated-authentication logins, where no password is
     * stored at all. Writing a password to those would turn an authentication-free connection into
     * one with a stored secret, so batch operations must use this predicate instead.
     * </p>
     */
    public boolean hasStoredPassword() {
        return savePassword && hasPassword();
    }

    /** This snapshot without the password, suitable for plain export or logging. */
    public ConnectionSnapshot withoutPassword() {
        return hasPassword() ? withPassword(null) : this;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
