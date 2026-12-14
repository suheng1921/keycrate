# SPDX-License-Identifier: Apache-2.0
# Copyright (c) 2026 suheng1921
#
# Shared helper for the build tooling: finds a DBeaver installation.
#
# Dot-source this file, then call Resolve-DBeaverHome. Resolution order:
#   1. an explicit path given by the caller (-DBeaverHome)
#   2. the DBEAVER_HOME environment variable
#   3. the DBeaver entry of the Windows uninstall registry
#   4. the usual install folders (Program Files, LocalAppData, C:\DBeaver)
# ---------------------------------------------------------------------------

function Test-DBeaverHome {
    param([string] $Path)
    if (-not $Path) { return $false }
    if (-not (Test-Path -LiteralPath $Path)) { return $false }
    return (Test-Path -LiteralPath (Join-Path $Path 'plugins')) -and
           (Test-Path -LiteralPath (Join-Path $Path 'dbeaver.exe'))
}

function Get-DBeaverHomeFromRegistry {
    $roots = @(
        'HKCU:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall',
        'HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall',
        'HKLM:\SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall'
    )
    $found = New-Object System.Collections.Generic.List[string]
    foreach ($root in $roots) {
        if (-not (Test-Path -LiteralPath $root)) { continue }
        foreach ($entry in Get-ChildItem -LiteralPath $root -ErrorAction SilentlyContinue) {
            $props = Get-ItemProperty -LiteralPath $entry.PSPath -ErrorAction SilentlyContinue
            if (-not $props -or $props.DisplayName -notlike '*DBeaver*') { continue }
            if ($props.InstallLocation) { $found.Add($props.InstallLocation) }
            # DisplayIcon looks like "C:\DBeaver\dbeaver.exe,0"
            if ($props.DisplayIcon) {
                $icon = ($props.DisplayIcon -split ',')[0].Trim().Trim('"')
                if ($icon) { $found.Add((Split-Path -Parent $icon)) }
            }
            # UninstallString looks like "\"C:\DBeaver\Uninstall.exe\" /currentuser"
            if ($props.UninstallString) {
                $uninstall = $props.UninstallString
                if ($uninstall -match '"([^"]+\.exe)"') { $uninstall = $Matches[1] }
                else { $uninstall = ($uninstall -split ' ')[0] }
                if ($uninstall) { $found.Add((Split-Path -Parent $uninstall)) }
            }
        }
    }
    return $found
}

function Resolve-DBeaverHome {
    param([string] $Explicit)

    # An explicit path is authoritative: a typo must fail loudly instead of silently
    # publishing against a different installation.
    if ($Explicit) {
        if (Test-DBeaverHome $Explicit) { return (Resolve-Path -LiteralPath $Explicit).Path }
        throw ("DBeaver installation not found at '$Explicit'. Pass the folder that contains " +
               "dbeaver.exe and plugins\.")
    }

    $candidates = New-Object System.Collections.Generic.List[string]
    if ($env:DBEAVER_HOME) { $candidates.Add($env:DBEAVER_HOME) }
    foreach ($path in (Get-DBeaverHomeFromRegistry)) { $candidates.Add($path) }
    foreach ($root in @($env:ProgramFiles, ${env:ProgramFiles(x86)}, $env:LOCALAPPDATA)) {
        if (-not $root) { continue }
        $candidates.Add((Join-Path $root 'DBeaver'))
        $candidates.Add((Join-Path $root 'Programs\DBeaver'))
    }
    $candidates.Add('C:\DBeaver')

    foreach ($candidate in $candidates) {
        if (Test-DBeaverHome $candidate) {
            return (Resolve-Path -LiteralPath $candidate).Path
        }
    }

    throw ("Could not find a DBeaver installation. Pass -DBeaverHome <folder containing dbeaver.exe and plugins\> " +
           "or set the DBEAVER_HOME environment variable.")
}

function Resolve-JavaTool {
    param(
        [Parameter(Mandatory = $true)][string] $Tool,
        [string] $JdkBin,
        [string] $DBeaverHome
    )
    $name = if ($Tool -match '\.exe$') { $Tool } else { "$Tool.exe" }
    $candidates = New-Object System.Collections.Generic.List[string]
    if ($JdkBin) { $candidates.Add((Join-Path $JdkBin $name)) }
    if ($env:JAVA_HOME) { $candidates.Add((Join-Path (Join-Path $env:JAVA_HOME 'bin') $name)) }
    $onPath = Get-Command $name -ErrorAction SilentlyContinue
    if ($onPath) { $candidates.Add($onPath.Source) }
    # The JRE that ships with DBeaver can run the p2 applications, but it is a jlink
    # image without javac/jar and its Files.isWritable() probe is unreliable.
    if ($DBeaverHome) { $candidates.Add((Join-Path (Join-Path (Join-Path $DBeaverHome 'jre') 'bin') $name)) }

    foreach ($candidate in $candidates) {
        if ($candidate -and (Test-Path -LiteralPath $candidate)) { return (Resolve-Path -LiteralPath $candidate).Path }
    }
    if ($JdkBin) {
        throw "$name not found in '$JdkBin'. Pass a JDK 25 bin folder with -JdkBin."
    }
    throw "$name not found. Pass -JdkBin <jdk>\bin or set the JAVA_HOME environment variable."
}
