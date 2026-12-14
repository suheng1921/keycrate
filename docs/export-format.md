<!--
  SPDX-License-Identifier: Apache-2.0
  Copyright (c) 2026 suheng1921
-->

# Export and import formats

All four exporters share one record shape. Text files are **UTF-8 without BOM**; the importer
tolerates a BOM in case another tool added one.

| Field | Meaning |
| --- | --- |
| `name` | Connection name (required) |
| `provider` | DBeaver provider id, for example `mysql` |
| `driverId` | Driver id, for example `mysql8` |
| `driverName` | Human readable driver label |
| `url` | JDBC URL |
| `userName` | User name |
| `password` | Password; empty when secrets are excluded |
| `savePassword` | Whether DBeaver stores the password for this connection |

## CSV

Header row, then one line per connection, CRLF line endings, RFC 4180 quoting (fields containing
`,`, `"` or a line break are quoted, `"` is doubled).

```
name,provider,driverId,driverName,url,userName,password,savePassword
demo-mysql,mysql,mysql8,MySQL,jdbc:mysql://db.example.com:3306/shop,demo,secret,true
```

Excel opens a BOM-less UTF-8 CSV as ANSI and mangles non-ASCII text. Use *Data → From Text/CSV* and
pick UTF-8, or export JSON instead.

## JSON

```json
{
  "schemaVersion": 1,
  "exportedAt": "2026-12-14T07:30:00Z",
  "connections": [
    {
      "name": "demo-mysql",
      "provider": "mysql",
      "driverId": "mysql8",
      "driverName": "MySQL",
      "url": "jdbc:mysql://db.example.com:3306/shop",
      "userName": "demo",
      "password": null,
      "savePassword": true
    }
  ]
}
```

`password` is `null` when secrets are excluded.

## Clipboard

The clipboard is offered as a format of its own, not as a modifier: *Clipboard (CSV text)* and
*Clipboard (JSON text)* appear in the same list as the file formats. Choosing one disables the
target-file row and copies the rendered text instead of writing a file. Handy for pasting into a
chat or a password manager.

Encrypted `.dbcm` packages are binary, so they have no clipboard variant.

## Choosing the target file

For the file formats the dialog shows a *Target file* row with a *Choose file...* button, so the
destination is picked before the export starts. The row is prefilled with
`keycrate-export.<extension>` in the user home directory (or the folder used last in this session)
and follows the selected format. An existing file is never overwritten silently: the dialog asks
for confirmation first.

After a successful export the dialog asks *Open the containing folder?*. Answering yes reveals the
file in the platform file manager; answering no leaves only the summary message.

## .dbcm (encrypted package)

Binary container, always encrypted with the KeyCrate master password:

```
offset 0   5 bytes   magic "DBCM1"
offset 5   1 byte    format version (1)
offset 6   4 bytes   PBKDF2 iterations, big endian
offset 10  1 byte    salt length (16)
offset 11  n bytes   salt
          1 byte     IV length (12)
          n bytes    IV
          1 byte     tag length (16)
          n bytes    GCM tag
          4 bytes    ciphertext length, big endian
          n bytes    ciphertext (AES/GCM/NoPadding, UTF-8 JSON payload)
```

Wrong passwords fail the GCM tag check and raise an error instead of returning partial data.

## Import

1. Pick a `.csv`, `.json` or `.dbcm` file (`.dbcm` asks for the master password).
2. A preview lists every row with the action that will be taken: **new**, **update** or **skip**.
3. Matching strategy:

| Strategy | Match key | Notes |
| --- | --- | --- |
| `URL + user name` | `url` and `userName` | Default; survives renamed connections |
| `Connection name` | `name` | Useful when URLs change |
| `Always create new` | — | Existing names get a ` (2)` suffix |

4. On execution, updates write `userName`, `url` and `password` (missing values keep the current
   one) and persist the connection; new rows create a connection with the driver resolved from
   `driverId`. Rows whose driver cannot be resolved are skipped instead of aborting the import.
