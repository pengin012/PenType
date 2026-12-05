#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Meltype Contributors
set -euo pipefail

# The linux-bionic NativeAOT pack probes OpenSSL by SONAME. Use an app-specific
# suffix ending in .so so Android packages the libraries and the .NET shim can find them.
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ndk="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
[[ -d "$ndk/build/cmake" ]] || { echo 'Set ANDROID_NDK_HOME' >&2; exit 1; }
export ANDROID_NDK_ROOT="$ndk"
case "$(uname -s)" in
  Darwin) toolchain="$ndk/toolchains/llvm/prebuilt/darwin-x86_64/bin" ;;
  Linux) toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin" ;;
  *) exit 1 ;;
esac
export PATH="$toolchain:$PATH"

version=3.5.10
sha256=809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03
work="$(mktemp -d)"
trap 'rm -rf -- "$work"' EXIT
archive="$work/openssl.tar.gz"
curl -fsSL --retry 3 -o "$archive" "https://github.com/openssl/openssl/releases/download/openssl-$version/openssl-$version.tar.gz"
printf '%s  %s\n' "$sha256" "$archive" | sha256sum -c -
tar -xzf "$archive" -C "$work"
source="$work/openssl-$version"
perl -pi -e 's/shared_extension => "\.so",/shared_extension => ".so.pentype.so",/' "$source/Configurations/15-android.conf"
cpus="$(nproc 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo 4)"
for spec in arm64-v8a:arm64 x86_64:x86_64; do
    IFS=: read -r abi arch <<< "$spec"
    destination="$root/android/app/src/main/jniLibs/$abi"
    mkdir -p "$work/$abi" "$destination"
    (
        cd "$work/$abi"
        perl "$source/Configure" "android-$arch" -D__ANDROID_API__=26 -Wl,-z,max-page-size=16384 \
            shared no-apps no-tests no-module
        make -j "$cpus" build_generated
        make -j "$cpus" libcrypto.so.pentype.so
        # The generated SSL link uses -lcrypto. Point it to the private shared
        # library so dlsym on libssl also sees the exports of libcrypto.
        ln -sf libcrypto.so.pentype.so libcrypto.so
        make -j "$cpus" libssl.so.pentype.so
        "$toolchain/llvm-readelf" -d libssl.so.pentype.so | grep -F 'Shared library: [libcrypto.so.pentype.so]'
        for name in libcrypto.so.pentype.so libssl.so.pentype.so; do
            "$toolchain/llvm-strip" --strip-unneeded "$name" -o "$destination/$name"
        done
    )
done
licenses="$root/android/app/prebuilt/licenses"
mkdir -p "$licenses"
cp "$source/LICENSE.txt" "$licenses/LICENSE-openssl.txt"
