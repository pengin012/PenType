; SPDX-License-Identifier: GPL-3.0-or-later
; Copyright (C) 2026 Meltype Contributors

[Setup]
AppId={{EB7F6A23-456D-4A6F-8265-FF51DB875C2A}
AppName=PenType IME
AppVersion={#PenTypeVersion}
AppPublisher=PenType Contributors
AppPublisherURL=https://github.com/pengin012/PenType
AppSupportURL=https://github.com/pengin012/PenType/issues
DefaultDirName={autopf}\PenType IME
DisableDirPage=yes
DisableProgramGroupPage=yes
PrivilegesRequired=admin
ArchitecturesAllowed=x64os
ArchitecturesInstallIn64BitMode=x64os
CloseApplications=no
RestartApplications=no
LicenseFile={#RepoRoot}\LICENSE
OutputDir={#PenTypeOutput}
OutputBaseFilename=PenType-{#PenTypeVersion}-win-x64-IME
WizardStyle=modern

[Languages]
Name: "ja"; MessagesFile: "compiler:Languages\Japanese.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"

[Files]
Source: "{#RepoRoot}\LICENSE"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#ProjectRoot}\NOTICES.md"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#RepoRoot}\THIRD-PARTY-NOTICES.md"; DestDir: "{app}"; Flags: ignoreversion
Source: "{#TipSource}\x64\MeltypeTipImpl.dll"; DestDir: "{app}\tip\x64\impl\{#X64Digest}"; Flags: ignoreversion
Source: "{#TipSource}\x86\MeltypeTipImpl.dll"; DestDir: "{app}\tip\x86\impl\{#X86Digest}"; Flags: ignoreversion
Source: "{#TipSource}\x64\MeltypeTipImpl.dll.sha256"; DestDir: "{app}\tip\x64"; Flags: ignoreversion
Source: "{#TipSource}\x86\MeltypeTipImpl.dll.sha256"; DestDir: "{app}\tip\x86"; Flags: ignoreversion
Source: "{#TipSource}\x64\MeltypeTip.dll"; DestDir: "{app}\tip\x64"; Flags: 64bit ignoreversion regserver
Source: "{#TipSource}\x86\MeltypeTip.dll"; DestDir: "{app}\tip\x86"; Flags: 32bit ignoreversion regserver

[Code]
function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  { DLLs are loaded in other apps. Keep them under Program Files even if /DIR was supplied. }
  if CompareText(ExpandConstant('{app}'), ExpandConstant('{autopf}\PenType IME')) <> 0 then
    Result := 'PenType IME must be installed in the PenType IME folder under Program Files.';
end;
