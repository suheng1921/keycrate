# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Single source of truth for the KeyCrate version number.
#
# The value itself lives in <repo>\version.txt; every build and release script
# dot-sources this file instead of carrying its own literal, and
# tools\set-version.ps1 rewrites the OSGi / p2 / Maven metadata from it.
# ---------------------------------------------------------------------------

function Get-KeyCrateVersion {
    [CmdletBinding()]
    param(
        [string] $RepoRoot
    )

    if (-not $RepoRoot) { $RepoRoot = Split-Path -Parent $PSScriptRoot }
    $file = Join-Path $RepoRoot 'version.txt'
    if (-not (Test-Path -LiteralPath $file)) { throw "version.txt is missing: $file" }

    $version = ([System.IO.File]::ReadAllText($file)).Trim()
    if ($version -notmatch '^\d{4}\.\d{2}\.\d+(?:-[A-Za-z0-9_-]+)?$') {
        throw "version.txt must look like YYYY.MM.PATCH (optionally YYYY.MM.PATCH-qualifier), found '$version'."
    }

    $month = [int] ($version.Split('.')[1])
    if ($month -lt 1 -or $month -gt 12) {
        throw "version.txt month must be 01..12, found '$version'."
    }

    return $version
}
