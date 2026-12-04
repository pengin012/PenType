# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
param(
    [Parameter(Mandatory)][string]$PortableZip,
    [Parameter(Mandatory)][string]$OutputDirectory,
    [string]$Version = '4.0.0-alpha.1'
)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'PowerShell 7 on Windows is required.' }
if ($Version -notmatch '^\d+\.\d+\.\d+(?:-[a-zA-Z0-9.-]+)?$') { throw 'Invalid package version.' }
$zip = (Resolve-Path -LiteralPath $PortableZip).Path
$output = New-Item -ItemType Directory -Path $OutputDirectory -Force
$work = Join-Path ([IO.Path]::GetTempPath()) ('PenTypeSetup-' + [Guid]::NewGuid().ToString('N'))
$setup = Join-Path $output.FullName "PenType-$Version-win-x64-Setup.exe"
if (Test-Path -LiteralPath $setup) { throw "Output already exists: $setup" }

try {
    [IO.Compression.ZipFile]::ExtractToDirectory($zip, $work)
    $payload = Join-Path $work 'PenType'
    foreach ($name in @('PenType.exe', 'PenType.portable', 'MeltypeSettings.exe', 'LICENSE', 'mozc/meltype_mozc_helper.exe')) {
        if (-not (Test-Path -LiteralPath (Join-Path $payload $name) -PathType Leaf)) {
            throw "Portable package is incomplete: $name"
        }
    }
    $compiler = & (Join-Path $PSScriptRoot 'Find-InnoSetup.ps1')
    & $compiler "/DPenTypeSource=$payload" "/DPenTypeOutput=$($output.FullName)" "/DPenTypeVersion=$Version" (Join-Path $PSScriptRoot 'PenType.iss')
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path -LiteralPath $setup -PathType Leaf)) {
        throw 'PenType installer build failed.'
    }
} finally {
    if (Test-Path -LiteralPath $work) { Remove-Item -LiteralPath $work -Recurse -Force }
}
