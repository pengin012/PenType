#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
# 開発版の配置と更新。入力ソースの選択は利用者に任せる。
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
source_ime="$here/build/PenType.app"
source_settings="$here/build/PenType Settings.app"
ime_id=io.github.pengin012.inputmethod.PenType
settings_id=io.github.pengin012.PenType.Settings
target_ime="$HOME/Library/Input Methods/PenType.app"
target_settings="$HOME/Applications/PenType Settings.app"
support="$source_ime/Contents/MacOS/MeltypeInstallSupport"
lsregister=/System/Library/Frameworks/CoreServices.framework/Frameworks/LaunchServices.framework/Support/lsregister

bundle_has_id() {
    local app="$1" expected="$2" id
    [[ -d "$app" && ! -L "$app" && -d "$app/Contents" && ! -L "$app/Contents" ]] || return 1
    id="$(/usr/libexec/PlistBuddy -c 'Print :CFBundleIdentifier' "$app/Contents/Info.plist" 2>/dev/null)" || return 1
    [[ "$id" == "$expected" ]]
}

verify_bundle() {
    bundle_has_id "$1" "$2" || { echo "PenType のバンドル識別子を確認できません: $1" >&2; return 1; }
    /usr/bin/codesign --verify --deep --strict "$1"
}

validate_target() {
    [[ -e "$1" || -L "$1" ]] || return 0
    if [[ "$mode" != --upgrade ]]; then
        echo 'PenType のインストール先が既に存在します。上書きせず停止します。更新する場合は --upgrade を指定してください。' >&2
        return 1
    fi
    bundle_has_id "$1" "$2" || { echo "更新先の PenType を確認できません: $1" >&2; return 1; }
}

locked=false
if [[ "${1:-}" == --locked && $# == 2 ]]; then
    locked=true
    shift
fi
mode="${1:---install}"
if [[ $# -gt 1 || ( "$mode" != --install && "$mode" != --verify && "$mode" != --upgrade ) ]]; then
    echo '使い方: install-pentype-test.sh [--verify | --upgrade]' >&2
    exit 2
fi
if [[ "$mode" != --verify ]]; then
    validate_target "$target_ime" "$ime_id"
    validate_target "$target_settings" "$settings_id"
fi
verify_bundle "$source_ime" "$ime_id"
verify_bundle "$source_settings" "$settings_id"
if [[ "$mode" == --verify ]]; then exit 0; fi
if ! "$locked"; then
    /bin/mkdir -p "${target_ime%/*}" "${target_settings%/*}"
    exec "$support" --lock "${target_ime%/*}/.PenType.install.lock" /bin/bash "$here/install-pentype-test.sh" --locked "$mode"
fi

stage_ime= stage_settings= placed_ime= placed_settings= registration_started=false
rollback_bundle() {
    local staged="$1" target="$2" placed="$3"
    case "$placed" in
        swapped) "$support" "$staged/Contents" "$target/Contents" ;;
        fresh) "$support" --move "$target" "$staged" ;;
    esac
}

cleanup() {
    local result=$? stage
    trap - EXIT
    if [[ $result -ne 0 ]]; then
        if ! rollback_bundle "$stage_settings/PenType Settings.app" "$target_settings" "$placed_settings"; then
            echo "設定アプリの復旧用ファイルを保存しました: $stage_settings" >&2
            stage_settings=
        fi
        if ! rollback_bundle "$stage_ime/PenType.app" "$target_ime" "$placed_ime"; then
            echo "入力アプリの復旧用ファイルを保存しました: $stage_ime" >&2
            stage_ime=
        fi
        if "$registration_started"; then
            for target in "$target_ime" "$target_settings"; do
                if [[ -d "$target" ]]; then "$lsregister" -f "$target" || true; fi
            done
        fi
    fi
    for stage in "$stage_ime" "$stage_settings"; do
        if [[ -n "$stage" ]]; then /bin/rm -rf -- "$stage" || true; fi
    done
    exit "$result"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM HUP

# Prepare both apps on their target volumes before modifying either installation.
stage_ime="$(/usr/bin/mktemp -d "${target_ime%/*}/.PenType.stage.XXXXXX")"
stage_settings="$(/usr/bin/mktemp -d "${target_settings%/*}/.PenType.stage.XXXXXX")"
/usr/bin/ditto "$source_ime" "$stage_ime/PenType.app"
/usr/bin/ditto "$source_settings" "$stage_settings/PenType Settings.app"
verify_bundle "$stage_ime/PenType.app" "$ime_id"
verify_bundle "$stage_settings/PenType Settings.app" "$settings_id"

place_bundle() {
    local staged="$1" target="$2" identifier="$3"
    validate_target "$target" "$identifier" || return 1
    if [[ -d "$target" ]]; then
        # Keep the outer bundle at its registered path throughout the update.
        "$support" "$staged/Contents" "$target/Contents" || return 1
        echo swapped
    else
        "$support" --move "$staged" "$target" || return 1
        echo fresh
    fi
}
placed_ime="$(place_bundle "$stage_ime/PenType.app" "$target_ime" "$ime_id")"
placed_settings="$(place_bundle "$stage_settings/PenType Settings.app" "$target_settings" "$settings_id")"
verify_bundle "$target_ime" "$ime_id"
verify_bundle "$target_settings" "$settings_id"
registration_started=true
"$lsregister" -f "$target_ime"
"$lsregister" -f "$target_settings"
# 同じ ID のビルドコピーが登録先として選ばれないようにする。
"$lsregister" -u "$source_ime" 2>/dev/null || true
# Launch Services への登録だけでは入力ソースとして発見されないため、TIS にも登録する。
status=0
"$target_ime/Contents/MacOS/MeltypeRegisterInputSource" "$target_ime" --keep-input-menu || status=$?
case "$status" in
    0) echo 'PenType を登録しました。' ;;
    2) echo 'PenType を登録しましたが、macOS がまだ入力ソースとして認識していません。ログアウトして再ログイン後、入力ソースの追加画面を確認してください。' ;;
    *) echo "入力ソースの登録に失敗しました (終了コード $status)。" >&2; exit "$status" ;;
esac
echo 'システム設定のキーボード → 入力ソースから PenType を追加してください。現在の入力ソースは自動で変更しません。'
