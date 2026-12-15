# Changelog

All notable changes to this project are documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); the plugin uses
calendar versioning (`YYYY.MM.PATCH`, see [docs/versioning.md](docs/versioning.md)) while the
exported `io.github.suheng1921.keycrate.api` package keeps
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- Sanitized example screenshots (Database menu entry, masked connections window, revealed
  passwords) in `docs/images/`, embedded into both READMEs.

### Changed

- CI now restores the local Maven/Tycho repository through `actions/cache` with a
  restore-key prefix instead of `actions/setup-java`'s pom-hash-only cache, so dependency
  bumps no longer discard the p2 target-platform cache and Tycho verify stays near a minute.
- Pushes that only touch Markdown files or `docs/` no longer trigger the build workflow;
  pull requests still run the full verify.
- The online update site is live at `https://suheng1921.github.io/keycrate/p2/`; the READMEs and
  `docs\install.md` now list it as an installation path instead of a plan, and
  `docs\online-install-plan.md` documents the `github-pages` environment tag rule (`v*`) that the
  release workflow needs.

## [2026.12.0] - 2026-12-14

### Changed

- `tools\publish-site.ps1` now repairs the metadata the bundled p2 publisher generates: the
  repository is named `KeyCrate` instead of its build URL, the category unit is
  `io.github.suheng1921.keycrate.category` at the release version instead of
  `file:/…/category.xml.keycrate`, and publishing fails if `content.xml` or `artifacts.xml` still
  contains an absolute path. Sites and archives no longer leak the build machine's path.
- `.properties` files are stored as ASCII with `\uXXXX` escapes (`tools\escape-properties.ps1`),
  because the p2 publisher reads them as ISO-8859-1; `tools\verify-versions.ps1` enforces it.
- The version number comes from a single `version.txt`: `tools\set-version.ps1` rewrites every
  manifest, `feature.xml`, `category.xml`, `pom.xml` and this heading, `tools\verify-versions.ps1`
  fails the build when any of them drifts, and `build.ps1` / `devdeploy.ps1` / `publish-site.ps1`
  read the file instead of carrying a literal. Rules are documented in `docs\versioning.md`.
- Numbering switched from `1.0.x` to calendar versioning `YYYY.MM.PATCH`, starting at **2026.12.0**.
- Bulk password change now only touches connections that actually **store a password**. Integrated
  authentication and other password-less logins keep their configuration untouched, and the dialog
  reports the number of connections it will really change. Selecting only password-less connections
  shows an explanation instead of opening the form.
- The KeyCrate window is modeless: it no longer blocks the DBeaver main window, so connections can be
  inspected or edited while it stays open. Re-running *Manage DB Connections* focuses the existing
  window instead of opening a second one, and the list refreshes when the window is activated again.
- Dialogs started from the KeyCrate window (export, import, bulk change, master password, passphrase)
  are now modal to that window only, never to the whole workbench.
- Every Markdown document and files under `.github/` carry an
  `SPDX-License-Identifier: Apache-2.0` header; scripts no longer mention a specific machine layout
  (`tools\_dbeaver.ps1` examples use `C:\DBeaver`, `tools\devdeploy.ps1` and `docs\architecture.md`
  use `C:\DBeaver-copy`), and `tools\publish-site.ps1` rejects any remaining absolute drive path in
  the published metadata instead of looking for a hard-coded drive letter.

### Fixed

- The Tycho build failed because the `pom.xml` files carried `2026.12.0-SNAPSHOT` while the
  manifests carry `2026.12.0`; Tycho requires both to be equal, so the poms now use the plain
  version and `tools\verify-versions.ps1` refuses a `-SNAPSHOT`.
- The tests fragment required `org.junit.jupiter.api`, a symbolic name that does not exist in the
  Eclipse 2026-06 repository (the bundles are `junit-jupiter-api` / `junit-jupiter-engine`); the
  manifest now requires the real names and `tools\verify-versions.ps1` rejects the old ones.
- `tools\test.ps1` had no `-JdkOnly` switch and its smoke test needs DBeaver classes, so the
  `JDK-only self test` CI job always failed; `-JdkOnly` now compiles the dependency-free subset and
  runs `tools\smoke-jdk\…\JdkOnlySmoke` (same 27 assertions, no DBeaver required).
- The Chinese bundle name in the update-site metadata was mojibake (`KeyCrate - DBeaver è¿æ¥å­æ®¡çå¨`)
  because `plugin_zh.properties` was read as ISO-8859-1; it now reads
  `KeyCrate - DBeaver 连接凭据管理器`.
- Writing a password to a connection that has no saved password silently turned integrated
  authentication into a stored credential; the write path now refuses such containers.

## [1.0.2] - 2026-12-14

### Changed

- The master password is verified **once per settings window** instead of opening a 15 minute
  unlock window. A wrong entry refuses the action; a correct one covers showing, copying, exporting
  plain text, importing and bulk password changes until the window is closed or the master password
  itself changes.
- The master password dialog manages state only: *Set master password…* becomes *Change master
  password…* once a password exists, and *Remove master password…* is disabled otherwise.
- Bulk password change labels its fields *New password* / *Confirm password*, explains that it only
  rewrites the stored login password, and shows a strength hint that never blocks submission.

### Removed

- The *Unlock…* and *Lock now* buttons, the stored unlock deadline and the 15 minute session state.

### Fixed

- The master password dialog printed `899 saved connections`: it rendered the remaining unlock
  seconds through the `{0} saved connections` message template.
- The *Close* button of the master password dialog did nothing (JFace only handles OK/Cancel button
  ids, so a `CLOSE_ID` button needs explicit handling); Esc closes it now as well.
- *Lock now* claimed the gate was locked even when no master password existed.
- `Import…` was not covered by the master password gate at all.
- The verifier file location is now resolved once per service instance. DBeaver answers
  `getLocalConfigurationFile` from whichever configuration controller is active, and the answer can
  change while the workbench starts, so the dialog could report a path it was not actually checking.

## [1.0.1] - 2026-12-14

### Added

- Simplified Chinese README (`README.zh-CN.md`) with a language switcher in both variants.
- Export dialog offers the clipboard as a format (*Clipboard (CSV text)* / *Clipboard (JSON text)*)
  and asks whether to open the containing folder after a successful export.

### Changed

- The build scripts detect the DBeaver installation automatically (`-DBeaverHome` is now optional)
  and fail with an actionable message instead of a `Copy-Item` error when the path is wrong; a
  mistyped `-DBeaverHome` is rejected rather than silently replaced by the detected installation.
- The export dialog picks the target file up front (`Target file` row with *Choose file...*) instead
  of asking only after the format was confirmed, and the export scope is a radio group instead of two
  independent check boxes.
- Documentation and tooling defaults no longer contain machine-specific paths, host names or
  addresses; screenshots were dropped from the repository because they exposed local paths and
  workbench titles.

### Removed

- The PowerShell installer/uninstaller package (`pkg\`, `tools\pack-offline.ps1` and the
  `*-offline-installer.zip` release asset). Installation now goes exclusively through
  *Install New Software* — `Local…` with a folder or `Archive…` with the p2 repository zip that
  `tools\publish-site.ps1 -Zip` produces.

### Fixed

- `Export` always failed with `SWTException: Widget is disposed`: the dialog answers were read after
  its shell had been closed. They are now captured in `okPressed()`.
- After fixing that, the chosen target file was still ignored (the answer snapshot was read before it
  was computed), so the export fell back to a second *Save as* dialog.

## [1.0.0] - 2026-12-14

### Added

- `Database → Manage DB Connections` menu entry (also bound to `Ctrl+Alt+Shift+M`) opening the
  *Database connections settings* dialog.
- Connection overview with name, driver, URL, user name and masked password for every saved
  DBeaver connection.
- *Show passwords* with one-time confirmation, reset when the dialog closes.
- Export to CSV, JSON, clipboard and encrypted `.dbcm` package; passwords opt-in for CSV, JSON and
  clipboard, always encrypted for `.dbcm`.
- Import from CSV, JSON and `.dbcm` with a preview table and three matching strategies
  (`URL + user name`, connection name, always create new).
- Batch password change for local connection definitions, with an in-session undo of the previous
  values.
- Optional master password protecting reveal, export and import (PBKDF2-HMAC-SHA256, 200 000
  iterations, AES-256-GCM payload, 15 minute unlock window).
- p2 update site, offline update-site archive and a PowerShell fallback installer.

[Unreleased]: https://github.com/suheng1921/keycrate/compare/v2026.12.0...HEAD
[2026.12.0]: https://github.com/suheng1921/keycrate/releases/tag/v2026.12.0
[1.0.2]: https://github.com/suheng1921/keycrate/releases/tag/v1.0.2
[1.0.1]: https://github.com/suheng1921/keycrate/releases/tag/v1.0.1
[1.0.0]: https://github.com/suheng1921/keycrate/releases/tag/v1.0.0
