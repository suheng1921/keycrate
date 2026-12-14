/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.core;

import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.CredentialReader;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.access.DBAAuthCredentials;
import org.jkiss.dbeaver.model.access.DBAAuthModel;
import org.jkiss.dbeaver.model.app.DBPDataSourceRegistry;
import org.jkiss.dbeaver.model.app.DBPProject;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.connection.DBPDriver;
import org.jkiss.dbeaver.model.impl.auth.AuthModelDatabaseNativeCredentials;
import org.jkiss.dbeaver.runtime.DBWorkbench;

/**
 * Reads the connections of the active DBeaver project through DBeaver's own model API.
 * <p>
 * The values returned here are exactly what DBeaver itself would use to connect: the plain
 * {@code user-password} slot first, then the configured authentication model (which is backed by
 * the Eclipse secure storage keyring on Windows).
 * </p>
 */
public final class DBeaverCredentialReader implements CredentialReader {

    @Override
    public List<ConnectionSnapshot> readAll() throws CredentialException {
        List<ConnectionSnapshot> result = new ArrayList<>();
        for (DBPDataSourceContainer container : dataSources()) {
            result.add(toSnapshot(container));
        }
        return result;
    }

    @Override
    public Optional<ConnectionSnapshot> read(String connectionName) throws CredentialException {
        if (connectionName == null || connectionName.isBlank()) {
            throw new CredentialException("A connection name is required");
        }
        for (DBPDataSourceContainer container : dataSources()) {
            if (connectionName.equals(container.getName())) {
                return Optional.of(toSnapshot(container));
            }
        }
        return Optional.empty();
    }

    /** All connection descriptors of the active project. */
    public List<DBPDataSourceContainer> dataSources() throws CredentialException {
        DBPDataSourceRegistry registry = registry();
        List<DBPDataSourceContainer> result = new ArrayList<>();
        if (registry == null) {
            return result;
        }
        try {
            for (DBPDataSourceContainer container : registry.getDataSources()) {
                result.add(container);
            }
        } catch (RuntimeException e) {
            throw new CredentialException("Cannot enumerate DBeaver connections: " + e.getMessage(), e);
        }
        return result;
    }

    /** Registry of the active project, or {@code null} when no project is open. */
    public static DBPDataSourceRegistry registry() {
        try {
            DBPProject project = DBWorkbench.getPlatform().getWorkspace().getActiveProject();
            return project == null ? null : project.getDataSourceRegistry();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private ConnectionSnapshot toSnapshot(DBPDataSourceContainer container) {
        String name = blankToEmpty(container.getName());
        boolean savePassword = false;
        String driverId = "";
        String driverName = "";
        String provider = "";
        String url = "";
        String userName = "";
        String password = "";
        try {
            savePassword = container.isSavePassword();
            DBPDriver driver = container.getDriver();
            if (driver != null) {
                driverId = blankToEmpty(driver.getId());
                driverName = blankToEmpty(driver.getName());
                provider = blankToEmpty(driver.getProviderId());
            }
            DBPConnectionConfiguration configuration = container.getConnectionConfiguration();
            if (configuration != null) {
                url = resolveUrl(configuration);
                userName = blankToEmpty(configuration.getUserName());
                password = resolvePassword(container, configuration);
            }
        } catch (RuntimeException e) {
            // A single broken descriptor must not hide the other connections.
            password = "";
        }
        return new ConnectionSnapshot(name, provider, driverId, driverName, url, userName, password, savePassword);
    }

    private static String resolveUrl(DBPConnectionConfiguration configuration) {
        String url = configuration.getUrl();
        if (url != null && !url.isBlank()) {
            return url;
        }
        String host = blankToEmpty(configuration.getHostName());
        String port = blankToEmpty(configuration.getHostPort());
        String database = blankToEmpty(configuration.getDatabaseName());
        StringBuilder sb = new StringBuilder();
        if (!host.isEmpty()) {
            sb.append(host);
        }
        if (!port.isEmpty()) {
            sb.append(':').append(port);
        }
        if (!database.isEmpty()) {
            if (!sb.isEmpty()) {
                sb.append('/');
            }
            sb.append(database);
        }
        return sb.toString();
    }

    private static String resolvePassword(DBPDataSourceContainer container, DBPConnectionConfiguration configuration) {
        String password = configuration.getUserPassword();
        if (password != null && !password.isEmpty()) {
            return password;
        }
        try {
            @SuppressWarnings("rawtypes")
            DBAAuthModel model = configuration.getAuthModel();
            if (model == null) {
                return "";
            }
            @SuppressWarnings("unchecked")
            DBAAuthCredentials credentials = (DBAAuthCredentials) model.loadCredentials(container, configuration);
            if (credentials instanceof AuthModelDatabaseNativeCredentials nativeCredentials) {
                String loaded = nativeCredentials.getUserPassword();
                if (loaded != null && !loaded.isEmpty()) {
                    return loaded;
                }
            }
        } catch (Exception | LinkageError ignored) {
            // No saved credentials for this connection (integrated auth, unsaved password, ...).
        }
        return "";
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value;
    }
}
