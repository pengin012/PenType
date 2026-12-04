#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
# 初回テスト用。既存アプリを置換せず、入力ソースも自動選択しない。
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
source_ime="$here/build/PenType.app"
source_settings="$here/build/PenType Settings.app"
target_ime="$HOME/Library/Input Methods/PenType.app"
target_settings="$HOME/Applications/PenType Settings.app"

if [[ -e "$target_ime" || -L "$target_ime" || -e "$target_settings" || -L "$target_settings" ]]; then
    echo 'PenType のインストール先が既に存在します。上書きせず停止します。' >&2
    exit 1
fi
for pair in "$source_ime:io.github.pengin012.PenType.InputMethod" "$source_settings:io.github.pengin012.PenType.Settings"; do
    app="${pair%:*}"
    expected="${pair##*:}"
    [[ -d "$app" && ! -L "$app" ]] || { echo "ビルド済みアプリがありません: $app" >&2; exit 1; }
    actual="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Contents/Info.plist")"
    [[ "$actual" == "$expected" ]] || { echo "不正なアプリ ID: $actual" >&2; exit 1; }
    codesign --verify --deep --strict "$app"
done
mkdir -p "$HOME/Library/Input Methods" "$HOME/Applications"
# 各出力先を mkdir で確保し、別のアプリを上書きしない。
mkdir "$target_ime" || exit 1
if ! mkdir "$target_settings"; then rmdir "$target_ime"; exit 1; fi
if ! ditto "$source_ime" "$target_ime" || ! ditto "$source_settings" "$target_settings"; then
    echo 'コピーに失敗しました。作成途中の PenType.app と PenType Settings.app を確認してください。' >&2
    exit 1
fi
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$target_ime"
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -f "$target_settings"
echo 'PenType を配置しました。システム設定のキーボード → 入力ソースから PenType を追加してください。'
echo '表示されない場合はログアウトして再ログインしてください。現在の入力ソースは自動で変更しません。'
