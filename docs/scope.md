<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Scope and non-goals

KeyCrate exists for one purpose:

> **Show every saved DBeaver connection in one place — name, driver, URL, user name and password —
> and let the user work with that information (reveal, copy, export, import, bulk change, protect).**

Everything else is DBeaver's job.

## In scope

| Area | Included |
| --- | --- |
| Overview | One window listing every saved connection: name, driver, URL, user name, password |
| Secrets | Masked by default (`●●●●●●●●`), revealed on request, copied to clipboard |
| Export | CSV, JSON, clipboard, encrypted `.dbcm`; single or bulk; UTF-8 **without BOM** |
| Import | CSV, JSON, `.dbcm`; preview, three matching strategies, create or update |
| Bulk change | One new password for many local connection definitions (no server contact) |
| Protection | Optional master password in front of reveal / export / import |

## Non-goals (delegated to DBeaver)

These were considered and deliberately **left out of the plugin**. Use DBeaver's own features:

| Not in KeyCrate | Where it lives in DBeaver |
| --- | --- |
| Test connection | Connection context menu → *Test connection* |
| SQL execution, editors, multi-session clients | SQL editor / *SQL console*, one per connection |
| Server status, variables, process list | SQL editor (run `SHOW STATUS`, `SHOW VARIABLES`, …) |
| Database and table browsing, create/drop | Database Navigator + SQL editor |
| User / grant management | SQL editor (`CREATE USER`, `GRANT`, `SET PASSWORD`, …) |
| Driver management | *Database → Driver Manager* |
| Credential storage and decryption | DBeaver secure storage (Windows DPAPI) |

Adding any of the above to KeyCrate is a scope change and must be agreed with the maintainer first.

## Constraints

* **No database dialect code.** KeyCrate never speaks a database protocol; it only reads DBeaver's
  local connection definitions and asks DBeaver for the stored values.
* **No writes to DBeaver's secure storage format.** Passwords that are changed are written back
  through DBeaver's own API so that the secure storage stays consistent.
* **DBeaver pinning.** The bundle uses DBeaver internal APIs, so its manifest pins the platform
  version range (`org.jkiss.dbeaver.model [2.0,3)`, `org.jkiss.dbeaver.core [26.0,27)`,
  `org.jkiss.dbeaver.ui [5.0,6)`).
* **Reference implementations are read-only.** Earlier prototypes that live outside this repository
  are reference material only: they are not built, patched or modified by this project.

