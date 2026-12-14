<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Online installation (plan)

Status: **planned, not published.** The offline paths in [install.md](install.md) are the supported
way to install KeyCrate today.

## Goal

`Help → Install New Software… → Add…` with
`https://suheng1921.github.io/keycrate/p2/` and the **KeyCrate** category listed, so any DBeaver
26.3.x user can install with three clicks.

## What already exists

* `tools\publish-site.ps1` produces a valid p2 site (`content.jar`, `artifacts.jar`, `plugins\`,
  `features\`, category included) in `releng\p2repo`.
* `.github\workflows\release.yml` builds on a `v*` tag, copies `releng\p2repo` to `site\p2`, and
  deploys it with `actions/deploy-pages`.
* `.github\workflows\build.yml` proves the site is regenerated on every push (artifact upload).

## Remaining steps

1. Enable GitHub Pages for the repository (branch `gh-pages` produced by the deploy job).
2. Run the release workflow once (tag `v<version>`, matching `version.txt`) and confirm
   `https://suheng1921.github.io/keycrate/p2/content.jar` downloads.
3. In a clean DBeaver, install from that URL and confirm the menu entry appears after restart.
4. Update `README.md` and this file with the verified URL.

## Risks

| Risk | Mitigation |
| --- | --- |
| Unsigned plug-ins trigger the *unsigned content* warning | Expected for a community project; document it and keep the release checksums in the release notes |
| Pages serves stale metadata | The directory is rebuilt per release; clients can re-check with *Reload* in the install wizard |
| DBeaver changes its internal API | Version ranges in the manifest make the bundle unresolvable instead of crashing; publish a new KeyCrate release for each DBeaver minor line |
