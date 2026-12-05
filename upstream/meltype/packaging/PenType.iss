; SPDX-License-Identifier: GPL-3.0-or-later
; Copyright (C) 2026 Meltype Contributors

[Setup]
AppId={{6AB7449F-C191-4094-9FF6-A606DB2845B0}
AppName=PenType
AppVersion={#PenTypeVersion}
AppPublisher=PenType Contributors
AppPublisherURL=https://github.com/pengin012/PenType
AppSupportURL=https://github.com/pengin012/PenType/issues
DefaultDirName={localappdata}\Programs\PenType
DefaultGroupName=PenType
DisableDirPage=yes
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64os
ArchitecturesInstallIn64BitMode=x64os
LicenseFile={#PenTypeSource}\LICENSE
UninstallDisplayIcon={app}\PenType.exe
AppMutex=Local\PenType.SingleInstance
SetupMutex=Local\PenType.Setup
CloseApplications=no
RestartApplications=no
OutputDir={#PenTypeOutput}
OutputBaseFilename=PenType-{#PenTypeVersion}-win-x64-Setup
WizardStyle=modern
Compression=lzma2

[Languages]
Name: "ja"; MessagesFile: "compiler:Languages\Japanese.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"

[Files]
Source: "{#PenTypeSource}\*"; DestDir: "{app}"; Excludes: "data,PenType-Portable.txt"; Flags: ignoreversion recursesubdirs

[Icons]
Name: "{group}\PenType"; Filename: "{app}\PenType.exe"; WorkingDir: "{app}"
Name: "{group}\PenType Settings"; Filename: "{app}\MeltypeSettings.exe"; WorkingDir: "{app}"
