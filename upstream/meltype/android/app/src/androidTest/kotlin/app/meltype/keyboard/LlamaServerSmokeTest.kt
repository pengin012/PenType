// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import androidx.test.platform.app.InstrumentationRegistry
import app.meltype.keyboard.core.NativeApi
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Zenzai の llama-server が、APK の lib/ から nativeLibraryDir へ展開され、実行できることを確かめる。
 * Android 10 以降は書き込み可能なアプリ領域の実行ファイルを実行できないので、実行ファイルは
 * `libllama-server.so` として jniLibs に入れ、システムが展開したものを使う。
 * `--version` はモデルを読み込まないので、GGUF が無くても実行の確認だけできる。
 * GGUF を使った変換そのものは、このテストでは確かめない (実機での確認が必要)。
 */
class LlamaServerSmokeTest {
    @Test fun nativeCoreImportsAndVerifiesModelChecksum() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "zenzai-test-").toFile()
        try {
            // Header-only fixture exercises the importer and SHA-256 without distributing model weights.
            val bytes = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                .put("GGUF".encodeToByteArray()).putInt(3).putLong(1).putLong(0).array()
            val fixture = File(directory, "fixture.gguf").apply { writeBytes(bytes) }
            val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            fun request(json: JSONObject): JSONObject = JSONObject(checkNotNull(NativeApi.modelLibrary(
                directory.absolutePath.encodeToByteArray(), json.toString().encodeToByteArray(),
            )).decodeToString())
            val imported = request(JSONObject().put("op", "import").put("path", fixture.absolutePath)
                .put("name", "fixture").put("sha256", sha256))
            val model = imported.getJSONObject("imported")
            assertEquals(sha256, model.getString("sha256"))
            val verify = request(JSONObject().put("op", "verify").put("id", model.getString("id")))
            assertTrue(verify.getBoolean("verified"))
        } finally {
            directory.deleteRecursively()
        }
    }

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
