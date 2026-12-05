// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Zenzai の llama-server が、APK の lib/ から nativeLibraryDir へ展開され、実行できることを確かめる。
 * Android 10 以降は書き込み可能なアプリ領域の実行ファイルを実行できないので、実行ファイルは
 * `libllama-server.so` として jniLibs に入れ、システムが展開したものを使う。
 * `--version` はモデルを読み込まないので、GGUF が無くても実行の確認だけできる。
 * GGUF を使った変換そのものは、このテストでは確かめない (実機での確認が必要)。
 */
class LlamaServerSmokeTest {
    @Test fun serverBinaryRunsFromNativeLibraryDir() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val server = File(context.applicationInfo.nativeLibraryDir, "libllama-server.so")
        assertTrue("llama-server is missing from nativeLibraryDir: ${server.absolutePath}", server.isFile)
        assertTrue("llama-server in nativeLibraryDir is not executable", server.canExecute())
        val process = ProcessBuilder(server.absolutePath, "--version").start()
        try {
            assertTrue("llama-server --version did not finish", process.waitFor(30, TimeUnit.SECONDS))
            val output = process.inputStream.bufferedReader().readText() +
                process.errorStream.bufferedReader().readText()
            assertTrue("llama-server --version did not exit cleanly: $output", process.exitValue() == 0)
            assertTrue("llama-server --version printed nothing", output.isNotBlank())
        } finally {
            process.destroy()
        }
    }
}
