<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Development

## Prerequisites

| Tool | Version | Used for |
| --- | --- | --- |
| JDK | 25 (Temurin) | Compiling (`--release 25`) and running the scripts |
| DBeaver | 26.3.x (Windows x64) | Target platform (`plugins\*.jar` on the classpath) |
| Maven + Tycho | 3.9.x / 5.0.2 | CI build (`mvn -B verify`), requires network |
| Git | any | Version control, DCO sign-off |

The local scripts need no network: they compile with `javac`, package with `jar`, publish a p2 site
with the DBeaver-bundled Equinox launcher.

## Scripts

| Script | Purpose |
| --- | --- |
| `tools\build.ps1` | Compile, build the plugin and feature jars into `dist\` |
| `tools\test.ps1` | Compile and run the offline smoke tests (`CodecSmoke`); `-JdkOnly` compiles only the dependency-free subset and runs `tools\smoke-jdk\…\JdkOnlySmoke` without DBeaver |
| `tools\publish-site.ps1` | Turn `dist\` into a p2 update site in `releng\p2repo`; `-Zip` also writes `dist\KeyCrate-<ver>-p2repo.zip` |
| `tools\devdeploy.ps1` | Drop the jars into a DBeaver copy for a fast test round-trip |
| `tools\set-version.ps1` | Rewrite every version holder from `version.txt` (`-Version 2027.1.0`, `-DryRun`) |
| `tools\verify-versions.ps1` | Fail when the metadata, the poms or the docs disagree with `version.txt` |
| `tools\escape-properties.ps1` | Escape non-ASCII characters in `.properties` files so the p2 publisher does not mangle them |
| `tools\_version.ps1`, `tools\_dbeaver.ps1` | Helpers shared by the scripts above (current version, DBeaver/JDK discovery) |

Common parameters: `-JdkBin <jdk>\bin`, `-DBeaverHome <DBeaver folder>`.

Release steps: `.\tools\set-version.ps1 -Version <version>`, `.\tools\verify-versions.ps1`,
`.\tools\build.ps1`, `.\tools\test.ps1`, `.\tools\publish-site.ps1 -Zip`, then commit and tag
`v<version>`. See [versioning.md](versioning.md).

Both are optional. `-DBeaverHome` defaults to `%DBEAVER_HOME%`, then to the DBeaver entry of the
Windows uninstall registry, then to the usual install folders; an explicit path that does not
contain `dbeaver.exe` and `plugins\` is rejected instead of being silently ignored.
`-JdkBin` defaults to `%JAVA_HOME%\bin`, then to `PATH`, then to the JRE that ships with DBeaver
(fine for `publish-site.ps1`, useless for `build.ps1`/`test.ps1` because that image has no
`javac`/`jar`).

## Tests

`tests\io.github.suheng1921.keycrate.tests` is a fragment bundle so the JUnit tests can see the
internal codecs. The CI runs Tycho Surefire; the offline script runs the same assertions through a
`main()` harness (`SMOKE checks=… failures=0`).

Covered today: CSV/JSON round trips including quoting, UTF-8 without BOM in every text export,
secret exclusion, `.dbcm` round trip, wrong-passphrase rejection and the container magic.

`tools\test.ps1 -JdkOnly` needs no DBeaver installation: it compiles only the classes whose imports
stay inside the JDK and runs `tools\smoke-jdk\io\github\suheng1921\keycrate\tools\JdkOnlySmoke`, which
covers the formats, the export service, the password strength rating and the "does this connection
store a password" rule. The `JDK-only self test` CI job runs exactly this mode.

## Build notes

* `javac` needs `--release 25`; `-release` alone is rejected by this JDK.
* The OSGi API jars live in `<DBeaverHome>\plugins`; `build.ps1` puts the whole
  `plugins\*` directory on the classpath (compiling therefore needs a DBeaver installation).
* Tycho does not run offline here: `~\.m2` has no Tycho artefacts and Maven Central / Eclipse /
  DBeaver update sites are unreachable, so `mvn verify` is a CI-only path.
* After changing `plugin.xml` or the manifest, use `tools\devdeploy.ps1` (clears stale bundles) —
  reinstalling the same version through p2 is a no-op.
* The bundled p2 publisher bakes build-machine paths into the metadata: the repository name becomes
  the repository URL and the *category* unit id becomes `file:/…/category.xml.keycrate` with a random
  qualifier. Neither `CategoryPublisher -id` nor `FeaturesAndBundlesPublisher -name` overrides that,
  so `tools\publish-site.ps1` rewrites `content.xml`/`artifacts.xml` after publishing (repository
  name `KeyCrate`, category unit `io.github.suheng1921.keycrate.category` at the release version) and
  then fails if any absolute path is left. The archive therefore ships no local paths.
* `.properties` files must stay ASCII. The publisher reads them as ISO-8859-1, so a raw UTF-8
  Chinese value ended up as `è¿æ¥…` in `content.xml` (`zh.Bundle-Name`). `tools\escape-properties.ps1`
  converts every non-ASCII character to `\uXXXX`, which both the ISO-8859-1 and the UTF-8 loaders
  decode identically; `tools\verify-versions.ps1` fails the build when a raw non-ASCII character
  reappears.
* Tycho requires the Maven version of every module to be equal to its OSGi version, so the
  `pom.xml` files carry `2026.12.0` rather than `2026.12.0-SNAPSHOT`; `tools\verify-versions.ps1`
  rejects a `-SNAPSHOT` in any pom.
* The Eclipse 2026-06 repository names the JUnit bundles `junit-jupiter-api` and
  `junit-jupiter-engine` — there is no `org.junit.jupiter.api` symbolic name — so the tests
  manifest requires those two names.
* The `build` and `release` workflows restore `~/.m2/repository` with `actions/cache` and the
  restore-key prefix `maven-<os>-`. `actions/setup-java`'s built-in Maven cache is keyed by
  `**/pom.xml` and deliberately has no restore keys, so every dependency bump (Dependabot)
  discarded the p2 target-platform cache and made Tycho verify take about two minutes instead
  of one.
* Pushes to `main` that change only `**.md` or `docs/**` skip the build workflow
  (`paths-ignore`); `pull_request` and `workflow_dispatch` still run the full verify.

## Release checklist

1. `tools\build.ps1`, `tools\test.ps1` — green.
2. `tools\publish-site.ps1 -Zip` — site content lists `keycrate.feature.feature.group` and the
   category; `dist\KeyCrate-<ver>-p2repo.zip` is created.
3. Fresh DBeaver copy → *Install New Software* with that zip (`Archive…`) or with `releng\p2repo`
   (`Local…`) → start DBeaver, check `Database → Manage DB Connections`.
4. Confirm the zip root contains `content.jar`, `artifacts.jar`, `plugins\`, `features\`
   (required for *Archive…*).
5. Update `CHANGELOG.md`, tag `v<version>` (matching `version.txt`), push; the release workflow attaches the archives.

The `release` workflow deploys to the `github-pages` environment. The repository setting
**Settings → Environments → github-pages → Deployment branches and tags** must include a **Tag**
rule for `v*`; the default rule only allows `main`, which rejects a tag push before any step runs
with *“Tag "v…" is not allowed to deploy to github-pages due to environment protection rules.”*
