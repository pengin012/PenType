# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
param([Parameter(Mandatory)][string]$Installer)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'PowerShell 7 on Windows is required.' }
$installerPath = (Resolve-Path -LiteralPath $Installer).Path
$work = New-Item -ItemType Directory -Path (Join-Path ([IO.Path]::GetTempPath()) ('PenTypeSetupTest-' + [Guid]::NewGuid().ToString('N')))
$target = Join-Path $work.FullName 'PenType'
$uninstall = Join-Path $target 'unins000.exe'
$innoFlags = @('/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART')

function Run-Checked([string]$Path, [string[]]$Arguments) {
    $result = Start-Process -FilePath $Path -ArgumentList $Arguments -Wait -PassThru
    if ($result.ExitCode -ne 0) { throw "$(Split-Path -Leaf $Path) failed with exit code $($result.ExitCode)." }
}

function Get-InputLayoutPreference {
    foreach ($location in @('HKCU:\Keyboard Layout\Preload', 'HKCU:\Keyboard Layout\Substitutes')) {
        $key = Get-Item -LiteralPath $location -ErrorAction SilentlyContinue
        if ($key) {
            $key.GetValueNames() | Sort-Object | ForEach-Object { "$location\$_=$($key.GetValue($_))" }
        }
    }
}

try {
    $keyboardBefore = (Get-InputLayoutPreference) -join "`n"
    Run-Checked $installerPath ($innoFlags + "/DIR=`"$target`"")
    if (Get-Process -Name PenType -ErrorAction SilentlyContinue) { throw 'Setup launched PenType automatically.' }
    foreach ($notice in @('LICENSE', 'NOTICES.md', 'THIRD-PARTY-NOTICES.md', 'benizara-MIT.txt',
            'mozc/MOZC-LICENSE.txt', 'mozc/MOZC-CREDITS.html', 'ThirdParty/dotnet-license.txt',
            'ThirdParty/dotnet-third-party-notices.txt', 'ThirdParty/dotnet-nativeaot-license.txt',
            'ThirdParty/dotnet-nativeaot-third-party-notices.txt', 'ThirdParty/windowsdesktop-license',
            'ThirdParty/Avalonia.txt', 'ThirdParty/FluentAvalonia.txt', 'ThirdParty/MicroCom.txt',
            'ThirdParty/skiasharp-win32-third-party-notices.txt', 'ThirdParty/harfbuzzsharp-win32-third-party-notices.txt')) {
        $file = Get-Item -LiteralPath (Join-Path $target $notice)
        if ($file.Length -eq 0) { throw "Empty license notice: $notice" }
    }
    $report = Join-Path $work.FullName 'self-test.txt'
    Run-Checked (Join-Path $target 'PenType.exe') @('--selftest', "`"$report`"")
    Get-Content -LiteralPath $report

    New-Item -ItemType Directory -Path (Join-Path $target 'data') -Force | Out-Null
    $dictionary = Join-Path $target 'data/userdict.txt'
    Set-Content -LiteralPath $dictionary -Value 'user data marker'
    Run-Checked $uninstall $innoFlags
    if (Test-Path -LiteralPath (Join-Path $target 'PenType.exe')) { throw 'Uninstall left the executable installed.' }
    if ((Get-Content -LiteralPath $dictionary -Raw).Trim() -ne 'user data marker') { throw 'Uninstall changed user data.' }
    if (((Get-InputLayoutPreference) -join "`n") -ne $keyboardBefore) { throw 'Setup or uninstall changed the current keyboard preferences.' }
} finally {
    if (Test-Path -LiteralPath $uninstall) { Run-Checked $uninstall $innoFlags }
    Remove-Item -LiteralPath $work.FullName -Recurse -Force
}
