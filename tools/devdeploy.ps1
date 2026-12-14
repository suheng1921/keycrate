# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Development loop: drops the freshly built jars straight into a DBeaver
# installation instead of running the p2 director.
#
#   .\devdeploy.ps1 -DBeaverHome 'C:\DBeaver-copy'
#
# It writes only inside the given DBeaver folder:
#   <home>\plugins\io.github.suheng1921.keycrate_<version>.jar
#   <home>\features\io.github.suheng1921.keycrate.feature_<version>.jar   (when present)
#   one bundles.info line pointing at the plugin above
# and removes stale copies that the p2 director may have left behind.
# The OSGi cache itself is left intact.
# ---------------------------------------------------------------------------
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string] $DBeaverHome
)

$ErrorActionPreference = 'Stop'
$sym = 'io.github.suheng1921.keycrate'
$feature = 'io.github.suheng1921.keycrate.feature'

$repo = Split-Path -Parent $PSScriptRoot
. (Join-Path $PSScriptRoot '_version.ps1')
$version = Get-KeyCrateVersion $repo
$dist = Join-Path $repo 'dist'
$pluginJar = Join-Path $dist "$($sym)_$version.jar"
$featureJar = Join-Path $dist "$($feature)_$version.jar"
if (-not (Test-Path $pluginJar)) { throw "Build first: $pluginJar is missing." }

$target = (Resolve-Path $DBeaverHome).Path
$bundlesInfo = Join-Path $target 'configuration\org.eclipse.equinox.simpleconfigurator\bundles.info'
if (-not (Test-Path $bundlesInfo)) { throw "Not a DBeaver installation: $bundlesInfo is missing." }

Write-Host "Home    : $target" -ForegroundColor Cyan
Write-Host "Plugin  : $pluginJar"

$plugins = Join-Path $target 'plugins'
Copy-Item $pluginJar -Destination $plugins -Force
if (Test-Path $featureJar) {
    $features = Join-Path $target 'features'
    if (Test-Path $features) {
        Copy-Item $featureJar -Destination $features -Force
    }
}

# Remove stale copies installed by the p2 director.
$osgi = Join-Path $target 'configuration\org.eclipse.osgi'
Get-ChildItem $osgi -Recurse -Filter "$($sym)_*.jar" -File -ErrorAction SilentlyContinue |
    ForEach-Object {
        Write-Host "removing stale $($_.FullName)"
        Remove-Item $_.FullName -Force
    }

$entry = "$sym,$version,plugins/$($sym)_$version.jar,4,false"
$lines = @(Get-Content $bundlesInfo | Where-Object { $_ -notmatch "^$([regex]::Escape($sym))," })
$lines += $entry
Set-Content -Path $bundlesInfo -Value $lines -Encoding ASCII

$check = Select-String -Path $bundlesInfo -Pattern "^$([regex]::Escape($sym)),"
Write-Host "bundles.info: $($check.Line)"
Write-Host 'DEVDEPLOY OK - restart DBeaver' -ForegroundColor Green
