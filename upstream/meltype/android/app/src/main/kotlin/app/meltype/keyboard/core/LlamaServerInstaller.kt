// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.core

import android.content.Context
import android.os.Build
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * Zenzai の llama-server を、APK のアセットからアプリ内ストレージへ展開する。
 * 実行ファイルは APK のアセットのままでは実行できない (アセットは読み取り専用) ので、初回に写して実行権限を付ける。
 * 展開先はデータフォルダーの `zenzai/llama-server` で、Core の ZenzaiBundle が同梱の場所にするのと同じ場所。
 * 写すのは今の端末の ABI のもの (`assets/llama-server/<ABI>/llama-server`)。
 *
 * キーを処理するスレッドでは I/O をしない決まりだが、ここは Core が設定を読む前に 1 回だけ行う起動時の処理で、
 * 2 回目以降はファイルがあるかどうかの確認だけになる (KeyboardService の coreHost() から呼ぶ)。
 */
object LlamaServerInstaller {
    /** 同梱のフォルダーの名前 (データフォルダーの中。Core の ZenzaiBundle.FolderName と同じ)。 */
    private const val SERVER_DIR = "zenzai"

    /** 同梱の llama-server のファイル名 (Core の ZenzaiBundle.ServerFileName と同じ)。 */
    private const val SERVER_FILE = "llama-server"

    /** 展開先の llama-server。 */
    fun serverFile(dataDirectory: File): File = File(File(dataDirectory, SERVER_DIR), SERVER_FILE)

    /** llama-server が展開してあり、実行できるか。 */
    fun isInstalled(dataDirectory: File): Boolean {
        val file = serverFile(dataDirectory)
        return file.isFile && file.canExecute()
    }

    /**
     * llama-server を展開し、Zenzai の既定 (OFF) を config.json に書く。展開済みなら何もしない。
     * 展開できなかったとき (この ABI のものが APK に無いなど) は false を返し、Zenzai は使えないままになる。
     */
    @Synchronized
    fun ensure(context: Context): Boolean {
        val dataDirectory = coreDataDirectory(context)
        val core = CoreConfig(dataDirectory)
        val server = serverFile(dataDirectory)
        if (!isInstalled(dataDirectory) && !extract(context, server)) return false
        // ZenzaiServerPath を書いておく: MigrateToV9 が、UseZenzai=false で場所が空の config.json を
        // ON に戻すため (場所が入っていれば戻さない)。実行ファイルの解決は同梱の場所 (appDirectory/zenzai/) で行い、
        // この設定は AllowExternalModelRunner が ON のときにしか使わない。
        if (core.string(CoreConfig.ZENZAI_SERVER_PATH) != server.absolutePath) {
            core.set(CoreConfig.ZENZAI_SERVER_PATH, server.absolutePath)
        }
        // Android は Zenzai を既定 OFF にする (Core の既定は ON)。利用者が選んだ値は書き換えない。
        if (core.boolean(CoreConfig.USE_ZENZAI) == null) core.set(CoreConfig.USE_ZENZAI, false)
        return isInstalled(dataDirectory)
    }

    private fun extract(context: Context, server: File): Boolean {
        val directory = server.parentFile ?: return false
        if (!directory.isDirectory && !directory.mkdirs()) return false
        // ある ABI のものを 1 つだけ使う (この端末の ABI の順)。
        val abi = Build.SUPPORTED_ABIS.firstOrNull { abi ->
            try {
                context.assets.open("$SERVER_DIR/$abi/$SERVER_FILE").close()
                true
            } catch (_: IOException) {
                false
            }
        } ?: return false
        val temp = File(directory, "$SERVER_FILE.tmp")
        return try {
            context.assets.open("$SERVER_DIR/$abi/$SERVER_FILE").use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            }
            // 書きかけの実行ファイルを Core が掴まないよう、写してから置き換える。
            if (!temp.renameTo(server)) return false
            server.setExecutable(true, true)
        } catch (_: IOException) {
            temp.delete()
            false
        }
    }
}
