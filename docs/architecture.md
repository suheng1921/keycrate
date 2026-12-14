<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Architecture

## Bundle

```
bundles/io.github.suheng1921.keycrate/
├── META-INF/MANIFEST.MF      Require-Bundle: eclipse UI stack + DBeaver model/core/ui
├── plugin.xml                commands, handlers, menus, bindings
├── plugin.properties(.zh)    bundle name, vendor, command/menu labels
├── messages.properties(.zh)  NLS strings used by Messages.java
├── build.properties          PDE binary/source layout
├── icons/keycrate.png
└── src/io/github/suheng1921/keycrate/
    ├── api/                  stable surface: ConnectionSnapshot, CredentialReader,
    │                         ConnectionFormat, FormatOptions, CredentialException
    └── internal/             implementation, not exported
        ├── core/             DBeaverCredentialReader, ConnectionRepository,
        │                     ConnectionExportService, ConnectionImportService,
        │                     MasterPasswordService
        ├── ui/               ConnectionsSettingsDialog, ExportDialog, ImportDialog,
        │                     BatchPasswordDialog, MasterPasswordDialog,
        │                     PassphraseDialog, Messages, handlers/
        └── util/             Json, Csv, SecretBox, codec/{Json,Csv,Dbcm}Format,
                              FormatRegistry, PasswordStrength
```

Only `io.github.suheng1921.keycrate.api` is exported; everything else is internal and may change.

## Extension points

| Extension point | Contribution |
| --- | --- |
| `org.eclipse.ui.commands` | category `…commands.category`, command `…commands.manageConnections` |
| `org.eclipse.ui.handlers` | `internal.ui.handlers.ShowConnectionsHandler` |
| `org.eclipse.ui.menus` | `<menuContribution locationURI="menu:dataSourceMenu?after=additions">` — the *Database* menu of DBeaver |
| `org.eclipse.ui.bindings` | `M1+M2+M3+M` (`Ctrl+Alt+Shift+M`) |

The menu id `dataSourceMenu` comes from
`org.jkiss.dbeaver.core` (`plugin.xml`, `locationURI="menu:org.eclipse.ui.main.menu?before=window"`).

## Master password gate

`MasterPasswordService` only stores and verifies the verifier file; it keeps no session state.
The "already verified" flag lives in `ConnectionsSettingsDialog` (`secretsVerified`) and is cleared
when the window closes or when the master password is set, changed or removed. Every sensitive action
calls `ensureSecretsAllowed()` first:

`toggleReveal()` → `copyPassword()` → `exportConnections()` (only with plain text) →
`importConnections()` → `batchChangePassword()`

A wrong passphrase aborts the action; there is no timed unlock window and no *Lock now* action.

## Window behaviour

`ConnectionsSettingsDialog` is deliberately **modeless**: its shell style is
`SWT.SHELL_TRIM | SWT.RESIZE | SWT.MAX | SWT.MIN`, which carries no `APPLICATION_MODAL` /
`PRIMARY_MODAL` bit, and `setBlockOnOpen(false)` lets `open()` return at once. JFace only offers
`Dialog(Shell)` and `Dialog(IShellProvider)` here, and both default to `APPLICATION_MODAL`, so the
style has to be replaced with `setShellStyle(...)` in the constructor. Because of that:

* The DBeaver main window stays fully usable while the window is open.
* `openWindow(Shell)` keeps a single instance and merely restores/focuses an existing window.
* A `DisposeListener` clears that reference; `shellActivated` reloads the table when the window is
  brought back to the front (unless passwords are currently revealed).

Dialogs started *from* the window (`ExportDialog`, `ImportDialog`, `BatchPasswordDialog`,
`MasterPasswordDialog`, `PassphraseDialog`) drop `APPLICATION_MODAL` and keep only
`PRIMARY_MODAL`, so they block the KeyCrate window alone.

## Bulk password targets

A connection is eligible for bulk password change only when
`ConnectionSnapshot.hasStoredPassword()` is true, that is `save-password=true` **and** a non-empty
password could be read. The flag alone is not enough: DBeaver keeps `save-password=true` on the
bundled SQLite sample connection and on integrated authentication, where no password exists. The
filter lives in `BatchPasswordDialog.eligibleForBatch(...)`, drives the `{0}` count in the dialog
message, and is re-checked per container in `ConnectionRepository.changePassword(...)`, which refuses
containers without a saved password.
If a future DBeaver renames it, move the contribution to `menu:dataSourceMenu?after=tools` or to a
command-only entry.

Do **not** use `<not><null/></not>` inside `visibleWhen`/`enabledWhen`: this Eclipse version throws
`AssertionFailedException: null argument` while reading the menu registry and the workbench then
fails to start.

## Runtime flow

1. `ShowConnectionsHandler` opens `ConnectionsSettingsDialog`.
2. The dialog loads rows on a background `Job` via `DBeaverCredentialReader.readAll()` and updates
   the table with `Display.asyncExec`.
3. Password cells render `●●●●●●●●` unless the dialog is in revealed mode; the mode is per session
   and reset on close.
4. Export/import/bulk operations call the core services and refresh the table afterwards.

## Development loop

```powershell
.\tools\build.ps1     -JdkBin "C:\Java\jdk-25\bin" -DBeaverHome "C:\Program Files\DBeaver"
.\tools\test.ps1      -JdkBin "C:\Java\jdk-25\bin"
.\tools\devdeploy.ps1 -DBeaverHome "C:\DBeaver-copy"
```

`devdeploy.ps1` copies `dist\*.jar` into `plugins\` / `features\` and rewrites the single
`bundles.info` line, so a rebuild can be tested without reinstalling through p2. Release acceptance
uses the real p2 path instead: install `dist\KeyCrate-<ver>-p2repo.zip` (or `releng\p2repo`) into a
pristine DBeaver copy with *Install New Software*, then check the menu entry.
