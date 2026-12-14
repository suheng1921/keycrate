# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Rewrites .properties files so that every non-ASCII character is stored as a \uXXXX escape.
#
# Why: java.util.Properties (and therefore java.util.ResourceBundle) treats .properties as
# ISO-8859-1 unless the loader is told otherwise - JDK 18+ defaults to UTF-8, but the p2 publisher
# that ships with DBeaver still reads them as ISO-8859-1, which turned the Chinese bundle name in
# content.xml into mojibake. A \uXXXX escape is decoded the same way by both loaders, so escaping is
# the only representation that is safe for the runtime and for the metadata generator.
#
# Usage:
#   .\tools\escape-properties.ps1 -Path bundles\...\messages_zh.properties
#   .\tools\escape-properties.ps1 -Path <files> -CheckOnly   # exit 1 if anything is unescaped
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string[]] $Path,
    [switch] $CheckOnly
)

$ErrorActionPreference = 'Stop'
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
$needsEscape = 0

foreach ($file in $Path) {
    if (-not (Test-Path -LiteralPath $file)) { throw "Not found: $file" }
    $text = [System.IO.File]::ReadAllText((Resolve-Path -LiteralPath $file).Path)

    $sb = New-Object System.Text.StringBuilder
    foreach ($ch in $text.ToCharArray()) {
        $code = [int] $ch
        if ($code -lt 0x80) {
            [void] $sb.Append($ch)
        }
        else {
            # \uXXXX works for BMP characters; anything above needs a surrogate pair, which .NET
            # already hands us as two chars, so escaping each half is exactly what Properties expects.
            [void] $sb.AppendFormat('\u{0:x4}', $code)
        }
    }
    $escaped = $sb.ToString()

    if ($escaped -ceq $text) { continue }
    if ($CheckOnly) {
        $needsEscape++
        Write-Host "  unescaped: $file" -ForegroundColor Red
        continue
    }
    [System.IO.File]::WriteAllText((Resolve-Path -LiteralPath $file).Path, $escaped, $utf8NoBom)
    Write-Host "  escaped: $file"
}

if ($CheckOnly -and $needsEscape -gt 0) {
    throw "$needsEscape file(s) still contain non-ASCII characters. Run tools\escape-properties.ps1 -Path <files>."
}
if (-not $CheckOnly) { Write-Host 'ESCAPE OK' }
