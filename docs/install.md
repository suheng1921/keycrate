<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Installation

Three ways to install. All of them use Eclipse's own
*Install New Software* wizard and end with the same result: the `io.github.suheng1921.keycrate`
bundle registered in DBeaver and a new `Database → Manage DB Connections`
( `Ctrl+Alt+Shift+M` ) entry.

Requirements: DBeaver 26.3.x on Windows x64.

There is deliberately **no script installer**: p2 already knows how to install an update site, and
a wrapper around the director duplicated that logic while adding a second failure mode (the bundled
`jlink` runtime reports `Files.isWritable() == false` for most paths, which used to abort the
director with *“the folder … is read only”*). Installations performed through the wizard run inside
DBeaver's own JVM and are unaffected by that quirk.

## 1. Local update site (recommended for offline machines)

1. Build the site once:

   ```powershell
   .\tools\build.ps1   -JdkBin "C:\Java\jdk-25\bin" -DBeaverHome "C:\Program Files\DBeaver"
   .\tools\publish-site.ps1 -JdkBin "C:\Java\jdk-25\bin" -DBeaverHome "C:\Program Files\DBeaver" -Zip
   ```

   This produces `releng\p2repo\` (`content.jar`, `artifacts.jar`, `plugins\`, `features\`) and,
   with `-Zip`, the ready-to-ship `dist\KeyCrate-<version>-p2repo.zip`.

2. In DBeaver: `Help → Install New Software… → Add… → Local…` and select the `releng\p2repo`
   folder. Check **KeyCrate** → `Next` → accept the unsigned-content prompt → restart.

3. Verify: `Database` menu shows *Manage DB Connections*; `Help → About → Installation Details →
   Plug-ins` lists `io.github.suheng1921.keycrate`.

The same folder can be published over HTTP and used as a remote update site; the project does
exactly that on GitHub Pages — see [online-install-plan.md](online-install-plan.md).

## 2. Local archive (single zip)

The same repository can be consumed straight from a zip, which is the simplest route for a machine
that has no access to the build output:

1. Get `KeyCrate-<version>-p2repo.zip` (release asset, or build it with
   `tools\publish-site.ps1 -Zip`).
2. In DBeaver: `Help → Install New Software… → Add… → Archive…` and select the zip.
3. Check **KeyCrate** → `Next` → accept the unsigned-content prompt → restart.

The wizard accepts `*.jar` and `*.zip` archives and turns them into a `jar:` repository URL, so the
zip must hold `content.jar` / `artifacts.jar` at its **root** (which is what
`publish-site.ps1 -Zip` produces). A zip that nests the repository inside a folder cannot be used
here — unzip it and use *Local…* instead.

## 3. Online update site (GitHub Pages)

Location: `https://suheng1921.github.io/keycrate/p2/`

1. In DBeaver: `Help → Install New Software… → Add…`, name it `KeyCrate`, enter the URL above.
2. Check **KeyCrate** → `Next` → accept the unsigned-content prompt → restart DBeaver.

The site is rebuilt by `.github\workflows\release.yml` on every `v*` tag; see
[online-install-plan.md](online-install-plan.md) for the publishing setup.

## Uninstall

`Help → About → Installation Details → Installed Software` → select **KeyCrate** → `Uninstall…` →
restart DBeaver.

The master password file (`<workspace>\.metadata\config\keycrate\master.json`) and your exports are
**not** removed by the uninstaller; delete them by hand if you want a clean slate.

The p2 engine records the bundle in `configuration\org.eclipse.equinox.simpleconfigurator\bundles.info`
and keeps the plug-in jar under `configuration\org.eclipse.osgi\<n>\data\<hash>\plugins\`. Deleting
either by hand leaves the profile inconsistent — uninstall through the wizard.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| Menu entry missing | Bundle not loaded. Check `Help → About → Installation Details → Plug-ins`; if absent, reinstall. |
| Log: `The extensions and extension-points from the bundle … are ignored. The bundle is not marked as singleton.` | `Bundle-SymbolicName` must carry `;singleton:=true`. |
| Log: `Could not resolve module: io.github.suheng1921.keycrate` | One of the `Require-Bundle` entries is missing from this DBeaver build (usually `org.jkiss.dbeaver.ui`). Match the DBeaver version range. |
| Every row shows *（未保存）* / *(not saved)* | The password is not stored for that connection (`Save password` unchecked), or it is an integrated-auth connection. |
| Chinese labels show as `%menu.manageConnections.label` | `plugin.properties` / `plugin_zh.properties` were not packaged into the jar. Rebuild with `tools\build.ps1`. |
| *Add → Archive…* reports *No repository found* | The zip does not have `content.jar` / `artifacts.jar` at its root, or it is a plain jar rather than a built repository. Use the `p2repo.zip` produced by `publish-site.ps1 -Zip`. |
| Old version still loads after reinstalling the same version | p2 treats an identical version as *already installed* and keeps the existing jars (they live under `configuration\org.eclipse.osgi\<n>\data\<hash>\plugins\`). Install a **higher** version (see `version.txt` for the version this repository builds), or uninstall KeyCrate in `Help → About → Installation Details → Installed Software` and install again. `Help → About → Installation Details → Plug-ins` shows which version is actually running. |
| Installing the same version again fails with `Error reading signed content … FileNotFoundException` | You deleted the jar of an already-installed version by hand. p2 still lists it in the destination artifact area, so delete the whole `configuration\org.eclipse.osgi\<n>\data\<hash>\` folder for KeyCrate (it holds only KeyCrate artifacts) and install again, or uninstall first and then remove the leftover jar. |
