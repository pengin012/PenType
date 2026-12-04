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

verify_only=false
if [[ "${1:-}" == --verify && $# == 1 ]]; then
    verify_only=true
elif [[ $# != 0 ]]; then
    echo '使い方: install-pentype-test.sh [--verify]' >&2
    exit 2
fi
if ! "$verify_only" && [[ -e "$target_ime" || -L "$target_ime" || -e "$target_settings" || -L "$target_settings" ]]; then
    echo 'PenType のインストール先が既に存在します。上書きせず停止します。' >&2
    exit 1
fi
for pair in "$source_ime:io.github.pengin012.inputmethod.PenType" "$source_settings:io.github.pengin012.PenType.Settings"; do
    app="${pair%:*}"
    expected="${pair##*:}"
    [[ -d "$app" && ! -L "$app" ]] || { echo "ビルド済みアプリがありません: $app" >&2; exit 1; }
    actual="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Contents/Info.plist")"
    [[ "$actual" == "$expected" ]] || { echo "不正なアプリ ID: $actual" >&2; exit 1; }
    codesign --verify --deep --strict "$app"
done
if "$verify_only"; then exit 0; fi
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
# 同じ ID のビルドコピーが登録先として選ばれないようにする。
/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister -u "$source_ime" 2>/dev/null || true
# Launch Services への登録だけでは入力ソースとして発見されないため、TIS にも登録する。
status=0
"$target_ime/Contents/MacOS/MeltypeRegisterInputSource" "$target_ime" --keep-input-menu || status=$?
case "$status" in
    0) echo 'PenType を登録しました。' ;;
    2) echo 'PenType を登録しましたが、macOS がまだ入力ソースとして認識していません。ログアウトして再ログイン後、入力ソースの追加画面を確認してください。' ;;
    *) echo "入力ソースの登録に失敗しました (終了コード $status)。" >&2; exit "$status" ;;
esac
echo 'システム設定のキーボード → 入力ソースから PenType を追加してください。現在の入力ソースは自動で変更しません。'
