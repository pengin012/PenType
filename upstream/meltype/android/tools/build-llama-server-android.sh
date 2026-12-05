#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
#
# Android 版に同梱する llama.cpp の llama-server (CPU 版) を、native/zenzai/zenzai.env の版のソースから NDK でビルドする。
#   ANDROID_NDK_HOME=/path/to/ndk bash android/tools/build-llama-server-android.sh
# できたものは android/app/src/main/jniLibs/<ABI>/libllama-server.so に置く。
# Android 10 以降は書き込み可能なアプリ領域の実行ファイルを実行できない (W^X) ので、アセットから展開して実行する方式は使えない。
# 代わりにネイティブライブラリとして APK の lib/<ABI>/ に入れると、システムがインストール時に nativeLibraryDir へ
# 実行権限付きで展開する (lib*.so の名前であることと、android:extractNativeLibs="true" が条件)。アプリはその場所のものを実行する。
# モデルは同梱しない (利用者が設定の「モデル」で取り込む)。ライセンスの全文は android/app/prebuilt/licenses/ に置く。
# 必要なもの: curl、cmake、NDK (ANDROID_NDK_HOME)。Android のビルドは llama.cpp 公式の docs/build.md の NDK の節の指定を使う。
# CI では .github/workflows/android-alpha.yml がこのスクリプトを呼ぶ (成果物はキャッシュする)。
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [[ ! -d "$NDK/build/cmake" ]]; then
  echo "Set ANDROID_NDK_HOME to an installed Android NDK directory" >&2; exit 1
fi
command -v cmake >/dev/null || { echo "Install cmake" >&2; exit 1; }
command -v curl >/dev/null || { echo "Install curl" >&2; exit 1; }
# shellcheck source=../zenzai/zenzai.env
source "$ROOT/native/zenzai/zenzai.env"
cache="$ROOT/native/zenzai/cache"
src="$cache/llama.cpp-$LLAMA_BUILD"
build="$cache/llama.cpp-$LLAMA_BUILD-android-build"
archive="$cache/llama.cpp-$LLAMA_BUILD-src.tar.gz"

mkdir -p "$cache"
if [[ ! -f "$archive" ]] || [[ "$(sha256sum "$archive" | cut -d' ' -f1)" != "$LLAMA_SOURCE_SHA256" ]]; then
    curl -fsSL --retry 3 -o "$archive" "https://github.com/ggml-org/llama.cpp/archive/refs/tags/$LLAMA_BUILD.tar.gz"
fi
echo "$LLAMA_SOURCE_SHA256  $archive" | sha256sum -c -
if [[ ! -d "$src" ]]; then
    rm -rf "$src"
    mkdir -p "$src"
    tar -xzf "$archive" -C "$src" --strip-components 1
fi

# 共有ライブラリは作らず、llama-server 1 本に静的に結ぶ (ネイティブライブラリとして APK の lib/ に入れるため。 .so の sidecar は要らない)。
# OpenMP・OpenSSL は使わない (ローカルの llama-server に要らず、配布物の依存が増える)。Web UI はビルド中にネットから取るので作らない。
# GGML_BACKEND_DL は切る (CPU の計算部分を .so で分けると、入れるものが増える)。
# 16 KiB のページで動くよう、リンク時の最大ページサイズを明示する (NDK 28 の既定も 16 KiB だが、CI の check-apk-16k.ts が APK で確かめる)。
CPUS="$(nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo 4)"
for spec in "arm64-v8a:arm64-v8a" "x86_64:x86_64"; do
  IFS=: read -r ABI ANDROID_ABI <<< "$spec"
  echo "Building llama-server for $ABI ..."
  out_build="$build-$ABI"
  rm -rf "$out_build"
  cmake -S "$src" -B "$out_build" -DCMAKE_BUILD_TYPE=Release \
      -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
      -DANDROID_ABI="$ANDROID_ABI" -DANDROID_PLATFORM=android-28 \
      -DCMAKE_EXE_LINKER_FLAGS="-Wl,-z,max-page-size=16384" \
      -DBUILD_SHARED_LIBS=OFF -DGGML_BACKEND_DL=OFF -DGGML_CPU_KLEIDIAI=ON -DGGML_NATIVE=OFF -DGGML_OPENMP=OFF -DGGML_LLAMAFILE=OFF \
      -DLLAMA_OPENSSL=OFF -DLLAMA_BUILD_UI=OFF -DLLAMA_USE_PREBUILT_UI=OFF \
      -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF
  cmake --build "$out_build" --target llama-server --parallel "$CPUS"
  # 実行ファイルのままではシステムが展開しないので、lib*.so の名前にして jniLibs に置く (中身は llama-server の実行ファイルのまま)。
  dest="$ROOT/android/app/src/main/jniLibs/$ABI"
  mkdir -p "$dest"
  cp "$out_build/bin/llama-server" "$dest/libllama-server.so"
  chmod 755 "$dest/libllama-server.so"
  echo "Wrote $dest/libllama-server.so"
done

licenses="$ROOT/android/app/prebuilt/licenses"
mkdir -p "$licenses"
cp "$src/LICENSE" "$licenses/LICENSE-llama.cpp.txt"
# zenz のモデルは同梱しないが、取り込むモデルと同じ Apache License 2.0 の全文を入れておく (デスクトップと同じ)。
curl -fsSL --retry 3 -o "$licenses/LICENSE-zenz.txt" https://www.apache.org/licenses/LICENSE-2.0.txt
echo "ライセンスを $licenses に置きました"
ls -la "$ROOT/android/app/src/main/jniLibs/arm64-v8a/libllama-server.so" \
  "$ROOT/android/app/src/main/jniLibs/x86_64/libllama-server.so" \
  "$licenses/LICENSE-llama.cpp.txt" "$licenses/LICENSE-zenz.txt"
