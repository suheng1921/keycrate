<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Security Policy

## Supported versions

| Version | Supported |
| --- | --- |
| 2026.12.x | ✅ |
| < 2026.12 | ❌ |

## Reporting a vulnerability

Please **do not** open a public issue for security problems.

- Use GitHub *Security → Report a vulnerability* (private advisory) on
  <https://github.com/suheng1921/keycrate/security/advisories/new>, or
- open a minimal public issue asking for a private channel if the advisory form is unavailable.

Include: affected version, DBeaver version, reproduction steps and impact. You can expect an initial
response within seven days.

## Threat model (what KeyCrate does and does not protect)

KeyCrate is a **local convenience tool** that runs with the privileges of the DBeaver process.

* **In scope**
  - Revealing saved connection passwords requires an explicit action; with a master password
    configured it also requires the master password.
  - Plain-text export is opt-in, announced in the UI and marked in the file name.
  - `.dbcm` packages are authenticated and encrypted (AES-256-GCM, PBKDF2-HMAC-SHA256 with 200 000
    iterations).
  - KeyCrate never writes credentials to disk on its own, and never writes them to the DBeaver log.
* **Out of scope**
  - An attacker who can already run code in your user session, read your DBeaver workspace, or
    decrypt your Windows DPAPI blobs. Saved passwords inherit the OS user's protection level.
  - DBeaver's own secure storage. KeyCrate asks DBeaver for plain values; it does not weaken or
    re-implement that storage.
  - Sending credentials to remote databases. Batch password change only edits the *local*
    connection definition.
  - Screenshots, clipboard managers or other software that copies revealed passwords.

## Operator guidance

- Set a master password if the machine is shared.
- Prefer `.dbcm` over CSV/JSON when exporting.
- Delete exported files and clear the clipboard after use; `Ctrl+C` on a revealed password stays in
  the Windows clipboard until it is overwritten.
