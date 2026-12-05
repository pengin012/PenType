# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
param([Parameter(Mandatory)][string]$Installer)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows -or $env:GITHUB_ACTIONS -ne 'true') { throw 'Run this install/uninstall test on a disposable Windows CI runner.' }
$clsid = '{932A663E-B7F9-4685-AFB3-86865E4ADFA7}'
$profile = '{E8A22712-0DA4-45B6-9E66-180B05159F14}'
$legacyClsid = '{417D801B-A9BD-4C26-BD16-356A825A6998}'
$installerPath = (Resolve-Path -LiteralPath $Installer).Path
$flags = @('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART')
$root = Join-Path $env:ProgramFiles 'PenType IME'
$uninstaller = Join-Path $root 'unins000.exe'

function Run-Checked([string]$Path) {
    $result = Start-Process -FilePath $Path -ArgumentList $flags -Wait -PassThru
    if ($result.ExitCode -ne 0) { throw "$(Split-Path -Leaf $Path) failed ($($result.ExitCode))." }
}

function Get-ComServer([string]$Id, [Microsoft.Win32.RegistryView]$View) {
    $hive = [Microsoft.Win32.RegistryKey]::OpenBaseKey([Microsoft.Win32.RegistryHive]::LocalMachine, $View)
    try {
        $key = $hive.OpenSubKey("SOFTWARE\Classes\CLSID\$Id\InprocServer32")
        if ($null -ne $key) {
            try { $key.GetValue('') }
            finally { $key.Dispose() }
        }
    } finally { $hive.Dispose() }
}

function Get-KeyboardPreferences {
    $keys = 'HKCU:\Keyboard Layout\Preload', 'HKCU:\Keyboard Layout\Substitutes', 'HKCU:\Control Panel\International\User Profile'
    foreach ($location in $keys) {
        $parent = Get-Item -LiteralPath $location -ErrorAction SilentlyContinue
        if ($null -eq $parent) { continue }
        $children = Get-ChildItem -LiteralPath $location -ErrorAction SilentlyContinue
        foreach ($key in @($parent) + @($children)) {
            if ($null -eq $key) { continue }
            $key.GetValueNames() | Sort-Object | ForEach-Object { "$($key.Name)\$_=$($key.GetValue($_))" }
        }
    }
}

$keyboardBefore = (Get-KeyboardPreferences | Sort-Object) -join "`n"
$legacyBefore = Get-ComServer $legacyClsid Registry64
if ((Test-Path -LiteralPath $root) -or (Get-ComServer $clsid Registry64) -or (Get-ComServer $clsid Registry32)) {
    throw 'PenType IME is already installed on this runner.'
}

try {
    Run-Checked $installerPath
    foreach ($target in @(@('x64', 'Registry64'), @('x86', 'Registry32'))) {
        $arch = $target[0]
        [Microsoft.Win32.RegistryView]$view = $target[1]
        $folder = Join-Path $root "tip/$arch"
        $stub = Join-Path $folder 'MeltypeTip.dll'
        if ((Get-ComServer $clsid $view) -ne $stub -or -not (Test-Path -LiteralPath $stub)) { throw "Missing $arch PenType COM registration." }
        $digest = (Get-Content -LiteralPath (Join-Path $folder 'MeltypeTipImpl.dll.sha256') -Raw).Trim()
        $impl = Join-Path $folder "impl/$digest/MeltypeTipImpl.dll"
        if ((Get-FileHash -LiteralPath $impl -Algorithm SHA256).Hash -ne $digest) { throw "Installed $arch implementation did not match its digest." }
    }
    $service = "HKLM:\SOFTWARE\Microsoft\CTF\TIP\$clsid"
    $registeredProfile = Join-Path $service "LanguageProfile\0x00000411\$profile"
    if (-not (Test-Path -LiteralPath $registeredProfile)) { throw 'The PenType Japanese input profile is missing.' }
    if (((Get-KeyboardPreferences | Sort-Object) -join "`n") -ne $keyboardBefore) { throw 'Setup modified the user keyboard preferences.' }
    if ((Get-ComServer $legacyClsid Registry64) -ne $legacyBefore) { throw 'Setup changed the Meltype COM registration.' }

    Run-Checked $uninstaller
    if ((Get-ComServer $clsid Registry64) -or (Get-ComServer $clsid Registry32) -or (Test-Path -LiteralPath $registeredProfile)) {
        throw 'Uninstall left the PenType IME registered.'
    }
    if (((Get-KeyboardPreferences | Sort-Object) -join "`n") -ne $keyboardBefore -or (Get-ComServer $legacyClsid Registry64) -ne $legacyBefore) {
        throw 'Uninstall changed keyboard preferences or Meltype registration.'
    }
    Write-Host 'PenType IME registration and uninstall verified (x64/x86).'
} finally {
    if (Test-Path -LiteralPath $uninstaller) { Run-Checked $uninstaller }
}
