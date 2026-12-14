# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Runs the offline smoke test against freshly compiled bundle classes.
# On a machine with network access the Tycho build (mvn verify) runs the JUnit
# suite in tests/io.github.suheng1921.keycrate.tests instead.
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [string] $JdkBin,
    [string] $DBeaverHome
)

$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot '_dbeaver.ps1')
$DBeaverHome = Resolve-DBeaverHome $DBeaverHome
if (-not $JdkBin) {
    if ($env:JAVA_HOME) { $JdkBin = Join-Path $env:JAVA_HOME 'bin' } else { $JdkBin = $null }
}
$javac = Resolve-JavaTool -Tool 'javac' -JdkBin $JdkBin
$java = Resolve-JavaTool -Tool 'java' -JdkBin $JdkBin

$bundle = Join-Path $repo 'bundles\io.github.suheng1921.keycrate'
$classes = Join-Path $repo 'build\classes'
$smokeClasses = Join-Path $repo 'build\smoke-classes'
$dbeaverPlugins = (Join-Path $DBeaverHome 'plugins') + '\*'

if (-not (Test-Path $classes)) { throw "Run tools\build.ps1 first: missing $classes" }

Write-Host "== javac (release 25) ==" -ForegroundColor Cyan
if (Test-Path $smokeClasses) { Remove-Item $smokeClasses -Recurse -Force }
New-Item -ItemType Directory -Path $smokeClasses -Force | Out-Null
$sources = @(Get-ChildItem -Path (Join-Path $repo 'tools\smoke') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
& $javac -encoding UTF-8 --release 25 -nowarn -cp "$classes;$dbeaverPlugins" -d $smokeClasses @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit code $LASTEXITCODE" }

Write-Host "== smoke test ==" -ForegroundColor Cyan
& $java -cp "$smokeClasses;$classes;$dbeaverPlugins" io.github.suheng1921.keycrate.tools.CodecSmoke
if ($LASTEXITCODE -ne 0) { throw "smoke test failed with exit code $LASTEXITCODE" }
Write-Host 'TESTS OK' -ForegroundColor Green
