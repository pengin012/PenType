// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.core

import android.content.Context
import java.io.File

/**
 * Zenzai の llama-server の場所。ネイティブライブラリとして APK の lib/<ABI>/ に入れた
 * `libllama-server.so` を、システムがインストール時に `nativeLibraryDir` へ実行権限付きで展開する。
 * Android 10 以降は書き込み可能なアプリ領域の実行ファイルを実行できない (W^X) ので、
 * アセットからアプリ内ストレージへ展開して実行する方式は使えない。
 * 展開はシステムが行うので、ここではコピーも実行権限の付与もしない。場所の解決と、Zenzai の既定 (OFF) を
 * config.json に書くことだけを行う。
 *
 * キーを処理するスレッドでは I/O をしない決まりだが、ここは Core が設定を読む前に 1 回だけ行う起動時の処理で、
 * 2 回目以降は場所が変わっていなければ config.json を書き直さない (KeyboardService の coreHost() から呼ぶ)。
 */
object LlamaServerLocation {
    /**
     * 同梱の llama-server のファイル名。システムが展開するのは `lib*.so` の名前のものだけなので、
     * 実行ファイルのままこの名前にして jniLibs に置く (中身は llama-server の実行ファイル)。
     */
    private const val SERVER_FILE = "libllama-server.so"

    /** 同梱の llama-server (システムが展開したもの)。 */
    fun serverFile(context: Context): File = File(context.applicationInfo.nativeLibraryDir, SERVER_FILE)

    /** llama-server が展開してあり、実行できるか。 */
    fun isInstalled(context: Context): Boolean {
        val file = serverFile(context)
        return file.isFile && file.canExecute()
    }

    /**
     * llama-server の場所を config.json に書き、Zenzai の既定 (OFF) を書く。サーバーが無ければ false を返し、Zenzai は使えないままになる。
     */
    @Synchronized
    fun ensure(context: Context): Boolean {
        val dataDirectory = coreDataDirectory(context)
        val core = CoreConfig(dataDirectory)
        val server = serverFile(context)
        if (!isInstalled(context)) return false
        // ZenzaiServerPath を書いておく: MigrateToV9 が、UseZenzai=false で場所が空の config.json を
        // ON に戻すため (場所が入っていれば戻さない)。実行ファイルの解決は同梱の場所 (nativeLibraryDir) で行い、
        // この設定は AllowExternalModelRunner が ON のときにしか使わない。
        if (core.string(CoreConfig.ZENZAI_SERVER_PATH) != server.absolutePath) {
            core.set(CoreConfig.ZENZAI_SERVER_PATH, server.absolutePath)
        }
        // Android は Zenzai を既定 OFF にする (Core の既定は ON)。利用者が選んだ値は書き換えない。
        if (core.boolean(CoreConfig.USE_ZENZAI) == null) core.set(CoreConfig.USE_ZENZAI, false)
        return true
    }
}
