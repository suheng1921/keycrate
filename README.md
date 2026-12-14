# KeyCrate · DBeaver Credential Manager

[![CI](https://github.com/suheng1921/keycrate/actions/workflows/build.yml/badge.svg)](https://github.com/suheng1921/keycrate/actions/workflows/build.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![DBeaver](https://img.shields.io/badge/DBeaver-26.3.x-382a2a.svg)](https://dbeaver.io)
[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://adoptium.net)

**English** · [简体中文](README.zh-CN.md)

KeyCrate is an Eclipse plugin for **DBeaver Community Edition** that puts every saved database
connection in one window: URL, driver, user name and password. Passwords are masked by default and
revealed only after an explicit confirmation. It also provides export/import, batch password change
and an optional master password on top of DBeaver's own secure storage.

```
Database(D)
└── Manage DB Connections                              Ctrl+Alt+Shift+M

┌─ KeyCrate - Database connections ───────────────────────────────────────────┐
│ Connection    Driver   URL                            User    Password       │
│ demo-sqlite   SQLite   jdbc:sqlite:C:\demo\shop.db            (integrated)  │
│ demo-mysql    MySQL    jdbc:mysql://db.example.com:3306/  demo  ●●●●●●●●●    │
├─────────────────────────────────────────────────────────────────────────────┤
│ [Show passwords] [Copy password] [Refresh] [Export…] [Import…]              │
│ [Change passwords…]                          [Master password…]    [Close]   │
└─────────────────────────────────────────────────────────────────────────────┘
```

> No screenshots ship with this repository on purpose: real ones would expose local file
> paths, workbench titles and host names. Generate your own with sanitized data if you need them.

> **Unofficial project.** Not affiliated with, endorsed by or sponsored by DBeaver Corp.
> "DBeaver" is a trademark of DBeaver Corp. See [NOTICE](NOTICE).

## Scope

KeyCrate does **one** thing: it shows and manages the connection information DBeaver already saved.
Testing connections, running SQL, browsing databases and tables, and managing database users stay in
DBeaver, where they belong. See [docs/scope.md](docs/scope.md) for the full in-scope / non-goal list.

## Features

| Feature | What it does |
| --- | --- |
| Connection overview | `Database → Manage DB Connections` opens *Database connections settings* with name / driver / URL / user / password for every saved connection. The window is modeless — the main DBeaver window keeps working while it is open, and re-running the command focuses the existing window. |
| Masked by default | Passwords show as `●●●●●●●●`. *Show passwords* warns once per window, and asks for the master password (once per window) when one is configured. |
| Export | CSV, JSON, clipboard (CSV or JSON text) and encrypted `.dbcm` package. The target file is chosen before the export starts and offered in the file manager afterwards. Plain-text passwords are opt-in and clearly marked. |
| Import | CSV / JSON / `.dbcm` with a preview and three matching strategies (`URL + user`, `connection name`, always create new). |
| Batch password change | Set one new login password for connections that store a password. Only the stored definition is written — no database server is contacted — and password-less logins such as integrated authentication are left untouched. A strength hint is shown as advice and never blocks the change. |
| Master password | Optional gate in front of showing, copying, exporting plain text, importing and batch password changes. PBKDF2-HMAC-SHA256 (200 000 iterations) stores a verifier; once entered correctly it stays valid until the settings window closes. |

## Installation

### 1. Local update site (folder)

```powershell
.\tools\build.ps1        -JdkBin "C:\Java\jdk-25\bin"
.\tools\publish-site.ps1 -JdkBin "C:\Java\jdk-25\bin" -Zip
```

The first command builds `dist\*.jar`, the second publishes `releng\p2repo\` and — with `-Zip` — packs
it into `dist\KeyCrate-<version>-p2repo.zip`.

Then in DBeaver: `Help → Install New Software… → Add… → Local…` → select `releng\p2repo` → check
**KeyCrate** → `Next` → accept the unsigned-content prompt → restart DBeaver.

### 2. Local archive (single zip)

Download `KeyCrate-<version>-p2repo.zip` from the release page (or build it with
`tools\publish-site.ps1 -Zip`), then `Help → Install New Software… → Add… → Archive…` and pick the
zip. Nothing has to be unpacked.

> The wizard only reads `content.jar` / `artifacts.jar` from the **root** of the archive. A zip that
> keeps the repository in a sub-folder cannot be used with *Archive…* — unzip it and use *Local…*.

### 3. Online update site

`https://suheng1921.github.io/keycrate/p2/` — published by the release workflow on every `v*` tag.
In DBeaver: `Help → Install New Software… → Add…`, name it `KeyCrate`, enter that URL, check
**KeyCrate** → `Next` → accept the unsigned-content prompt → restart DBeaver.

See [docs/online-install-plan.md](docs/online-install-plan.md) for how the site is published.

Details, options and troubleshooting: [docs/install.md](docs/install.md).

### Uninstall

`Help → About → Installation Details → Installed Software` → select **KeyCrate** → `Uninstall…` →
restart DBeaver.

## Compatibility

| Component | Supported |
| --- | --- |
| DBeaver | 26.3.x (Community or Enterprise, Windows x64 tested) |
| Java runtime | bundled JRE 25 (DBeaver 26.3 ships Temurin 25) |
| Eclipse platform | the one shipped inside DBeaver 26.3 |

KeyCrate calls DBeaver internal APIs (`DBPConnectionConfiguration`,
`AuthModelDatabaseNativeCredentials`). Those are not a public API, so the bundle pins the platform
version range in its manifest and must be rebuilt for a new DBeaver minor line.

## How passwords are read

DBeaver keeps connection passwords in its own secure storage (Windows DPAPI through
`org.eclipse.equinox.security.win32`). KeyCrate runs inside the DBeaver process and asks DBeaver for
the plain value; it never parses or decrypts storage files itself:

1. `DBPConnectionConfiguration.getUserPassword()`
2. `getAuthModel().loadCredentials(container, config)` → `AuthModelDatabaseNativeCredentials`
3. read-only enumeration through `org.jkiss.dbeaver.model.secret`
4. otherwise the row is marked `(not saved)`

See [docs/credential-access.md](docs/credential-access.md) for the exact call chain and limits.

## Security model

* Nothing is written to disk unless you export or set a master password.
* When a master password is configured, showing, copying, exporting plain text, importing and bulk
  password changes ask for it once per window and refuse to continue on a wrong entry.
* Plain-text export still requires an explicit checkbox plus confirmation; `.dbcm` export and import
  always require their own passphrase.
* The master password protects **KeyCrate actions only**. It is not DBeaver's keyring and
  changing it does not re-encrypt DBeaver's own storage.
* Reports of vulnerabilities: see [SECURITY.md](SECURITY.md).

## Build

Requirements: Maven 3.9+, JDK 25 and network access for the first Tycho run.

```powershell
# full build: bundle + feature + p2 repository
mvn -B verify

# JDK-only unit tests (no DBeaver required)
mvn -B -pl tests/io.github.suheng1921.keycrate.tests test
```

Without Maven, the script path is fully offline and only needs the JDK plus a DBeaver installation:

```powershell
.\tools\build.ps1        -JdkBin "C:\Java\jdk-25\bin"
.\tools\test.ps1         -JdkBin "C:\Java\jdk-25\bin"
.\tools\publish-site.ps1 -JdkBin "C:\Java\jdk-25\bin" -Zip

# smoke tests that need no DBeaver installation
.\tools\test.ps1 -JdkBin "C:\Java\jdk-25\bin" -JdkOnly
```

The DBeaver installation is detected automatically (registry, `%DBEAVER_HOME%`, usual folders);
pass `-DBeaverHome <folder>` to override it.

More: [docs/development.md](docs/development.md).

## Documentation

| Document | Contents |
| --- | --- |
| [docs/scope.md](docs/scope.md) | What KeyCrate does — and what it deliberately leaves to DBeaver |
| [docs/install.md](docs/install.md) | All three installation paths in detail, uninstall, troubleshooting |
| [docs/credential-access.md](docs/credential-access.md) | How credentials are read inside the DBeaver process |
| [docs/export-format.md](docs/export-format.md) | CSV / JSON / `.dbcm` formats, encoding rules, matching strategies |
| [docs/master-password.md](docs/master-password.md) | Master password file, KDF parameters, gate points, recovery |
| [docs/architecture.md](docs/architecture.md) | Bundle layout, extension points, package structure |
| [docs/development.md](docs/development.md) | Build, debug, target platform, release process |
| [docs/versioning.md](docs/versioning.md) | Calendar versioning, the single `version.txt` source, release checklist |
| [docs/online-install-plan.md](docs/online-install-plan.md) | GitHub Pages update site: status and remaining steps |

Releases use calendar versioning (`YYYY.MM.PATCH`, currently `2026.12.0`); every manifest,
feature, category and pom takes its version from `version.txt`.

## Contributing

Issues and pull requests are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md).
Commits must carry a DCO `Signed-off-by` line.

## License

Apache License 2.0 — see [LICENSE](LICENSE).
