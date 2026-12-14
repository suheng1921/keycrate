<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Versioning

KeyCrate uses **calendar versioning** for the plugin and **semantic versioning**
for its Java package. The two are deliberately independent.

## The plugin version

```
YYYY.MM.PATCH           e.g. 2026.12.0
YYYY.MM.PATCH-qualifier e.g. 2026.12.0-v20261214-1730   (multiple builds of one release)
```

| Segment | Meaning |
|---|---|
| `YYYY` | four digit year of the release |
| `MM` | month, zero padded (`01`..`12`) |
| `PATCH` | number of the release inside that month, starting at `0` |

This is a valid OSGi version: `Bundle-Version` accepts `major.minor.micro.qualifier`
with the first three segments as integers, so no translation layer is needed. It is
also monotonic — `2026.12.0` sorts above `1.0.3` — which is what p2 compares.

Rules:

* A new month starts again at `PATCH` `0`: `2026.12.0` → `2027.01.0`.
* A second release inside the same month increments the patch: `2026.12.1`.
* The patch number does **not** promise API compatibility; mark breaking changes in
  `CHANGELOG.md` (`### Changed` / `### Removed`) and in the release notes.
* The qualifier is only for CI or for building the same release twice; releases ship
  the plain three segment version so that `dist\..._2026.12.0.jar` is reproducible.

## Single source of truth

The version lives in exactly one hand-edited place: [`version.txt`](../version.txt).

```powershell
pwsh tools\set-version.ps1 -Version 2027.01.0 -DryRun   # preview
pwsh tools\set-version.ps1 -Version 2027.01.0           # rewrite everything
pwsh tools\verify-versions.ps1                          # prove nothing drifted
```

`set-version` rewrites the OSGi manifests, `feature.xml`, `category.xml`, the five
`pom.xml` files and the newest `CHANGELOG.md` section, then writes `version.txt`.
`build.ps1`, `devdeploy.ps1` and `publish-site.ps1` all read `version.txt`, so no
script carries a literal version any more.
The `pom.xml` files carry the plain version without a `-SNAPSHOT` suffix, because Tycho
requires a module's Maven version to be equal to its OSGi version.

`verify-versions.ps1` is the guard against drift and runs in CI: it compares the
metadata with `version.txt`, refuses a `-SNAPSHOT` in a pom, refuses a literal version
inside the scripts, refuses a hard coded artifact name in the docs and refuses a
leftover `.qualifier`.

## The Java package version

```text
Export-Package: io.github.suheng1921.keycrate.api;version="1.0.0"
```

The exported API package keeps **semantic versioning** so that `Import-Package`
ranges keep their meaning for anyone who ever consumes it. It changes only when the
`api` package itself changes: `1.0.0` → `1.1.0` for additions, `2.0.0` for breaking
changes.

## Release checklist

1. `pwsh tools\set-version.ps1 -Version YYYY.MM.PATCH`
2. `pwsh tools\verify-versions.ps1`
3. `pwsh tools\build.ps1 -JdkBin <jdk>\bin`
4. `pwsh tools\test.ps1 -JdkBin <jdk>\bin`
5. `pwsh tools\publish-site.ps1 -Zip`
6. Update `CHANGELOG.md` prose, commit, tag `vYYYY.MM.PATCH`, push.

## Upgrading an existing installation

p2 treats an identical version as already installed and keeps the old jars. Because
`YYYY.MM.PATCH` sorts above every `1.x` version, an older installation upgrades by
uninstalling the previous KeyCrate version (`Help → About → Installation Details →
Installed Software`) and installing the new update site or archive.
