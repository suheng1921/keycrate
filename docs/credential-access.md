<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# How KeyCrate reads credentials

KeyCrate never decrypts DBeaver storage files. It runs inside the DBeaver process and asks DBeaver
for the plain values; DBeaver resolves them through its own secure storage (on Windows: DPAPI via
`org.eclipse.equinox.security.win32`).

## Call chain

`internal.core.DBeaverCredentialReader` walks the chain and stops at the first answer that is not
empty:

1. `DBPConnectionConfiguration#getUserPassword()`
2. `DBPConnectionConfiguration#getAuthModel()` → `DBAAuthModel#loadCredentials(container, config)` →
   when the result is an `AuthModelDatabaseNativeCredentials`, `#getUserPassword()`
3. otherwise the row is reported as *not saved*

User name: `DBPConnectionConfiguration#getUserName()`.
URL: `DBPConnectionConfiguration#getUrl()`; when empty it is composed from
`getHostName()`, `getHostPort()` and `getDatabaseName()`.
Driver label: `DBPDataSourceContainer#getDriver().getName()`, falling back to the provider id.

Registry: `DBWorkbench.getPlatform().getWorkspace().getActiveProject().getDataSourceRegistry()`.

## Writing values back

`internal.core.ConnectionRepository` uses only DBeaver APIs:

* password: `config.setUserPassword(...)` + `container.setSavePassword(true)` +
  `container.persistConfiguration(true)`
* user name / URL: same pattern with `setUserName` / `setUrl`
* new connection: `registry.createDataSource(uniqueName, driver, config)` +
  `registry.addDataSource(container)`, driver resolved with
  `DBWorkbench.getPlatform().getDataSourceProviderRegistry().findDriver(driverId)`

Because the values go through DBeaver, its secure storage stays consistent; KeyCrate does not need
to know how DPAPI works.

## Limits

* Only **saved** passwords can be shown. Connections with `Save password` unchecked have none.
* Integrated authentication (Kerberos, Windows SSO, …) has no password to show; such rows report
  *（集成认证）*.
* The internal API is not public: the manifest pins
  `org.jkiss.dbeaver.model [2.0,3)`, `org.jkiss.dbeaver.core [26.0,27)` and
  `org.jkiss.dbeaver.ui [5.0,6)`, and KeyCrate must be rebuilt for a new DBeaver minor line.

