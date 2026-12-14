/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.core;

import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;

import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.app.DBPDataSourceRegistry;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.connection.DBPDriver;
import org.jkiss.dbeaver.runtime.DBWorkbench;

/**
 * Write access to DBeaver connections: password changes, updates from an import and creation of
 * new connection descriptors.
 * <p>
 * Everything happens in memory and is persisted through
 * {@link DBPDataSourceContainer#persistConfiguration(boolean)}; DBeaver stores the values with its
 * own mechanism, KeyCrate never writes credentials to disk itself.
 * </p>
 */
public final class ConnectionRepository {

    private final DBeaverCredentialReader reader = new DBeaverCredentialReader();

    /** Current snapshot of a connection by name, or {@code null}. */
    public ConnectionSnapshot find(String name) throws CredentialException {
        for (ConnectionSnapshot snapshot : reader.readAll()) {
            if (snapshot.name().equals(name)) {
                return snapshot;
            }
        }
        return null;
    }

    /**
     * Changes only the password of an existing connection that already stores one.
     * <p>
     * Connections that authenticate another way (integrated authentication, Kerberos, the bundled
     * sample) must not be turned into connections with a stored secret by accident, so this method
     * refuses them; {@link #update(DBPDataSourceContainer, ConnectionSnapshot)} is the path that is
     * allowed to establish a stored password from an import file.
     * </p>
     */
    public void changePassword(DBPDataSourceContainer container, String newPassword) throws CredentialException {
        if (newPassword == null || newPassword.isEmpty()) {
            throw new CredentialException("The new password must not be empty");
        }
        if (!container.isSavePassword()) {
            throw new CredentialException("Connection " + container.getName() + " does not store a password");
        }
        DBPConnectionConfiguration configuration = container.getConnectionConfiguration();
        if (configuration == null) {
            throw new CredentialException("Connection " + container.getName() + " has no configuration");
        }
        configuration.setUserPassword(newPassword);
        container.setSavePassword(true);
        persist(container);
    }

    /** Applies a snapshot read from an import file to an existing connection. */
    public void update(DBPDataSourceContainer container, ConnectionSnapshot incoming) throws CredentialException {
        DBPConnectionConfiguration configuration = container.getConnectionConfiguration();
        if (configuration == null) {
            throw new CredentialException("Connection " + container.getName() + " has no configuration");
        }
        if (hasText(incoming.url())) {
            configuration.setUrl(incoming.url());
        }
        if (hasText(incoming.userName())) {
            configuration.setUserName(incoming.userName());
        }
        if (hasText(incoming.password())) {
            configuration.setUserPassword(incoming.password());
            container.setSavePassword(true);
        }
        persist(container);
    }

    /**
     * Creates a new connection from a snapshot.
     *
     * @return the snapshot of the created connection
     * @throws CredentialException when the driver is unknown or DBeaver refuses the descriptor
     */
    public ConnectionSnapshot create(ConnectionSnapshot incoming) throws CredentialException {
        DBPDataSourceRegistry registry = DBeaverCredentialReader.registry();
        if (registry == null) {
            throw new CredentialException("No DBeaver project is open");
        }
        if (!hasText(incoming.driverId())) {
            throw new CredentialException("Connection " + incoming.name() + " has no driver id");
        }
        DBPDriver driver;
        try {
            driver = DBWorkbench.getPlatform().getDataSourceProviderRegistry().findDriver(incoming.driverId());
        } catch (RuntimeException e) {
            throw new CredentialException("Cannot resolve driver " + incoming.driverId() + ": " + e.getMessage(), e);
        }
        if (driver == null) {
            throw new CredentialException("Driver " + incoming.driverId() + " is not installed");
        }
        DBPConnectionConfiguration configuration = new DBPConnectionConfiguration();
        configuration.setUrl(incoming.url());
        configuration.setUserName(incoming.userName());
        if (hasText(incoming.password())) {
            configuration.setUserPassword(incoming.password());
        }
        try {
            DBPDataSourceContainer created = registry.createDataSource(uniqueName(registry, incoming.name()), driver, configuration);
            created.setSavePassword(incoming.savePassword() || hasText(incoming.password()));
            registry.addDataSource(created);
            created.persistConfiguration(true);
            return new ConnectionSnapshot(
                    created.getName(),
                    incoming.provider(),
                    incoming.driverId(),
                    incoming.driverName(),
                    incoming.url(),
                    incoming.userName(),
                    incoming.password(),
                    created.isSavePassword());
        } catch (Exception e) {
            throw new CredentialException("Cannot create connection " + incoming.name() + ": " + e.getMessage(), e);
        }
    }

    private static void persist(DBPDataSourceContainer container) throws CredentialException {
        try {
            container.persistConfiguration(true);
        } catch (Exception e) {
            throw new CredentialException("Cannot save connection " + container.getName() + ": " + e.getMessage(), e);
        }
    }

    private static String uniqueName(DBPDataSourceRegistry registry, String wanted) {
        String name = wanted == null || wanted.isBlank() ? "connection" : wanted.trim();
        String candidate = name;
        int suffix = 2;
        while (exists(registry, candidate)) {
            candidate = name + " (" + suffix++ + ")";
        }
        return candidate;
    }

    private static boolean exists(DBPDataSourceRegistry registry, String name) {
        try {
            return registry.getDataSource(name) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
