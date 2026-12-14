<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Master password

An optional gate in front of the actions that touch saved passwords: showing, copying, exporting
plain text, importing and batch password changes.

## Storage

File: `<workspace>\General\.dbeaver\keycrate\master.json`, written through
`DBPPlatform#getLocalConfigurationFile("keycrate/master.json")`.

```json
{
  "version": 1,
  "algorithm": "PBKDF2WithHmacSHA256",
  "iterations": 200000,
  "salt": "…",
  "verifier": "…",
  "createdAt": "2026-12-14T07:30:00Z"
}
```

* Salt: 16 random bytes from a `SecureRandom`.
* Key: PBKDF2-HMAC-SHA256, 200 000 iterations, 256-bit — derived on every check and wiped afterwards.
* Verifier: `HMAC-SHA256(key, "keycrate-master-password-v1")`, Base64.
* The file contains no password and nothing that could be reused without the password.

## Session behaviour

| Topic | Behaviour |
| --- | --- |
| Scope | One verification per settings window; the answer lives only in the open dialog |
| Persistence | None. Reopening *Database connections settings* asks again |
| Gate points | Show passwords, copy password, export with plain text, import, bulk password change |
| Wrong password | The action is refused (error message), nothing is revealed or written |
| Applies to | KeyCrate only — DBeaver's own secure storage stays DPAPI-managed |
| Not gated | Export without plain text, `.dbcm` export/import (they use their own passphrase) |

There is deliberately no "unlock for N minutes" state and no *Lock now* button: the verification flag
is owned by `ConnectionsSettingsDialog` and is cleared when the window closes or when the master
password is set, changed or removed.

## Operations

| Button | Effect |
| --- | --- |
| 设置主密码… | Prompts twice (minimum 8 characters), stores a fresh salt and verifier |
| 修改主密码… | Verifies the current password, then prompts twice for the new one |
| 移除主密码… | Verifies the current password and deletes `master.json` |
| 关闭 | Closes the dialog (Esc works too) |

## Recovery

There is no recovery path by design: without the password the `.dbcm` packages cannot be opened.
Deleting `master.json` (or *移除主密码…*) resets the gate — the DBeaver passwords themselves are
untouched because they live in DBeaver's own storage.
