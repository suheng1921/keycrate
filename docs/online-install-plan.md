<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Online installation

Status: **live.** The update site is served at
`https://suheng1921.github.io/keycrate/p2/` and is rebuilt by `.github\workflows\release.yml` on
every `v*` tag. The offline paths in [install.md](install.md) remain available.

## Goal

`Help → Install New Software… → Add…` with
`https://suheng1921.github.io/keycrate/p2/` and the **KeyCrate** category listed, so any DBeaver
26.3.x user can install with three clicks.

## What already exists

* `tools\publish-site.ps1` produces a valid p2 site (`content.jar`, `artifacts.jar`, `plugins\`,
  `features\`, category included) in `releng\p2repo`.
* `.github\workflows\release.yml` builds on a `v*` tag, copies the site to `site\p2`, and deploys it
  with `actions/upload-pages-artifact` + `actions/deploy-pages`.
* `.github\workflows\build.yml` runs the Tycho build and the JDK-only self test on every push.

## Repository settings required for publishing

* **Settings → Pages → Build and deployment → Source: GitHub Actions**.
* **Settings → Environments → github-pages → Deployment branches and tags**: the default rule allows
  only the default branch (`main`), so a tag push is rejected before the job starts with
  `Tag "v<version>" is not allowed to deploy to github-pages due to environment protection rules.`
  Add a **Tag** rule with the pattern `v*` (the type must be *Tag*, not *Branch*). The page then
  reports `1 branch and 1 tag allowed`.
* Verify after a release run that `https://suheng1921.github.io/keycrate/p2/content.jar` returns 200.

## Risks

| Risk | Mitigation |
| --- | --- |
| Unsigned plug-ins trigger the *unsigned content* warning | Expected for a community project; document it and keep the release checksums in the release notes |
| Pages serves stale metadata | The directory is rebuilt per release; clients can re-check with *Reload* in the install wizard |
| DBeaver changes its internal API | Version ranges in the manifest make the bundle unresolvable instead of crashing; publish a new KeyCrate release for each DBeaver minor line |
