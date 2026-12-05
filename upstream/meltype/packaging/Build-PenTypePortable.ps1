# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
param(
    [Parameter(Mandatory)][string]$Output,
    [string]$TipBuild,
    [string]$Version = '4.0.0-alpha.3'
)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'PowerShell 7 on Windows is required.' }
$root = Split-Path -Parent $PSScriptRoot
$project = Join-Path $root '../..'
$work = Join-Path ([IO.Path]::GetTempPath()) ('PenType-' + [Guid]::NewGuid().ToString('N'))
$app = Join-Path $work 'PenType'
$mozc = Join-Path $root 'native/mozc/bin'
foreach ($name in @('meltype_mozc_helper.exe', 'MOZC-LICENSE.txt', 'MOZC-CREDITS.html')) {
    if (-not (Test-Path -LiteralPath (Join-Path $mozc $name) -PathType Leaf)) {
        throw "The Windows Mozc helper and notices must be built first: $name"
    }
}
if (Test-Path -LiteralPath $Output) { throw "Output already exists: $Output" }
try {
    New-Item -ItemType Directory -Path $app | Out-Null
    dotnet publish (Join-Path $root 'src/Meltype.Windows') -c Release -r win-x64 --self-contained -o $app -p:Version=$Version
    if ($LASTEXITCODE -ne 0) { throw 'PenType build failed.' }
    $settings = Join-Path $work 'settings'
    dotnet publish (Join-Path $root 'src/Meltype.Settings') -c Release -r win-x64 -o $settings -p:Version=$Version
    if ($LASTEXITCODE -ne 0) { throw 'Settings GUI build failed.' }
    Copy-Item -Path (Join-Path $settings '*.dll'), (Join-Path $settings 'MeltypeSettings.exe') -Destination $app
    New-Item -ItemType File -Path (Join-Path $app 'PenType.portable') | Out-Null
    if ($TipBuild) {
        foreach ($arch in 'x64', 'x86') {
            $folder = New-Item -ItemType Directory -Path (Join-Path $app "tip/$arch") -Force
            Copy-Item -LiteralPath (Join-Path $TipBuild "$arch/MeltypeTipImpl.dll.sha256") -Destination $folder.FullName
        }
    }
    $mozcTarget = New-Item -ItemType Directory -Path (Join-Path $app 'mozc')
    Get-ChildItem -LiteralPath $mozc -File | Copy-Item -Destination $mozcTarget.FullName
    Copy-Item -LiteralPath (Join-Path $root 'LICENSE'), (Join-Path $root 'THIRD-PARTY-NOTICES.md') -Destination $app
    Copy-Item -LiteralPath (Join-Path $project 'NOTICES.md'), (Join-Path $root 'licenses/benizara-MIT.txt') -Destination $app
    $notices = Join-Path $app 'ThirdParty'
    Copy-Item -LiteralPath (Join-Path $root 'mac/Resources/ThirdParty') -Destination $notices -Recurse
    foreach ($component in 'Meltype.Windows', 'Meltype.Settings') {
        python (Join-Path $root 'tools/copy-native-licenses.py') (Join-Path $root "src/$component/obj/project.assets.json") win-x64 $notices
        if ($LASTEXITCODE -ne 0) { throw "Unable to copy licenses for $component." }
    }
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'PenType-Portable.txt') -Destination $app
    $report = Join-Path $work 'self-test.txt'
    $process = Start-Process -FilePath (Join-Path $app 'PenType.exe') -ArgumentList '--selftest', ('"' + $report + '"') -Wait -PassThru
    Get-Content -LiteralPath $report
    if ($process.ExitCode -ne 0) { throw 'The portable self-test failed.' }
    Compress-Archive -LiteralPath $app -DestinationPath $Output
} finally {
    if (Test-Path -LiteralPath $work) { Remove-Item -LiteralPath $work -Recurse -Force }
}
