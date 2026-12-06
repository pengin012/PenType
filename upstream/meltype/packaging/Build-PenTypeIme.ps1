# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
param(
    [Parameter(Mandatory)][string]$OutputDirectory,
    [string]$Version = '4.0.0-alpha.3'
)

$ErrorActionPreference = 'Stop'
if (-not $IsWindows) { throw 'PowerShell 7 on Windows is required.' }
if ($Version -notmatch '^\d+\.\d+\.\d+(?:-[a-zA-Z0-9.-]+)?$') { throw 'Invalid package version.' }
$root = Split-Path -Parent $PSScriptRoot
$project = Join-Path $root '../..'
$tip = Join-Path $root 'native/tip/bin'
$output = New-Item -ItemType Directory -Path $OutputDirectory -Force
$digests = @{}
foreach ($arch in 'x64', 'x86') {
    foreach ($name in 'MeltypeTip.dll', 'MeltypeTipImpl.dll') {
        $dll = Join-Path $tip "$arch/$name"
        $hash = (Get-Content -LiteralPath "$dll.sha256" -Raw).Trim()
        if ($hash -notmatch '^[0-9a-fA-F]{64}$' -or (Get-FileHash -LiteralPath $dll -Algorithm SHA256).Hash -ne $hash) {
            throw "TSF の SHA-256 が一致しません: $arch/$name"
        }
        if ($name -eq 'MeltypeTipImpl.dll') { $digests[$arch] = $hash }
    }
}
$compiler = & (Join-Path $PSScriptRoot 'Find-InnoSetup.ps1')
& $compiler "/DRepoRoot=$root" "/DProjectRoot=$project" "/DTipSource=$tip" "/DX64Digest=$($digests.x64)" "/DX86Digest=$($digests.x86)" `
    "/DPenTypeOutput=$($output.FullName)" "/DPenTypeVersion=$Version" (Join-Path $PSScriptRoot 'PenTypeIme.iss')
if ($LASTEXITCODE -ne 0) { throw 'PenType IME のインストーラーを作成できませんでした。' }
