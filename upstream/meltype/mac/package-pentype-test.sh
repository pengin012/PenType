#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
bash "$here/install-pentype-test.sh" --verify
plist=/usr/libexec/PlistBuddy
ime="$here/build/PenType.app"
version="$("$plist" -c 'Print :CFBundleShortVersionString' "$ime/Contents/Info.plist")"
min_os="$("$plist" -c 'Print :LSMinimumSystemVersion' "$ime/Contents/Info.plist")"
arch="$(lipo -archs "$ime/Contents/MacOS/Meltype")"
case "$arch" in arm64|x86_64) ;; *) echo '単一のアーキテクチャのビルドが必要です。' >&2; exit 1 ;; esac
stage="$(mktemp -d)"
trap 'rm -rf -- "$stage"' EXIT
app="$stage/volume/Install PenType.app"
resources="$app/Contents/Resources"
helpers="$app/Contents/Helpers"
mkdir -p "$resources" "$helpers" "$app/Contents/MacOS"
for bundle in 'PenType.app' 'PenType Settings.app'; do
    ditto "$here/build/$bundle" "$helpers/$bundle"
done
ln -s ../Helpers "$resources/build"
cp "$here/install-pentype-test.sh" "$resources/"
cp "$here/../../../NOTICES.md" "$here/../LICENSE" "$here/../THIRD-PARTY-NOTICES.md" "$resources/"
sips -s format icns "$here/Resources/Settings/icon.png" --out "$resources/Installer.icns" >/dev/null
cp "$here/Installer/Info.plist" "$app/Contents/Info.plist"
"$plist" -c "Set :CFBundleShortVersionString $version" "$app/Contents/Info.plist"
"$plist" -c "Set :LSMinimumSystemVersion $min_os" "$app/Contents/Info.plist"
xcrun swiftc -parse-as-library -swift-version 5 -target "$arch-apple-macos$min_os" \
    "$here/Installer/main.swift" -o "$app/Contents/MacOS/PenTypeInstaller"
codesign --force --sign - "$app"
codesign --verify --deep --strict "$app"
bash "$resources/install-pentype-test.sh" --verify
name="PenType-$version-macOS-$arch.dmg"
hdiutil create -srcfolder "$stage/volume" -volname 'PenType インストーラー' -format UDZO "$stage/$name"
hdiutil verify "$stage/$name"
mv "$stage/$name" "$here/build/$name"
echo "$here/build/$name"
