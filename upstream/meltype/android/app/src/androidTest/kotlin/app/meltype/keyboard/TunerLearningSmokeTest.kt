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
import java.nio.file.Files
import java.time.Instant

class TunerLearningSmokeTest {
    @Test fun listsAndDeletesOnlyConversionLearning() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "tuner-test-").toFile()
        try {
            val predictions = File(directory, "phrases.txt")
            predictions.writeText("unrelated fixture\n")
            File(directory, "conversions.json").writeText(
                JSONObject()
                    .put("はし", JSONObject().put("Text", "箸").put("Used", Instant.now().toString()).put("Count", 1))
                    .put("かわ", JSONObject().put("Text", "川").put("Used", Instant.now().toString()).put("Count", 2))
                    .toString(),
            )
            fun send(op: String, reading: String? = null): JSONObject {
                val payload = JSONObject().put("op", op).put("reading", reading)
                val result = checkNotNull(NativeApi.learning(
                    directory.absolutePath.encodeToByteArray(), payload.toString().encodeToByteArray(),
                ))
                return JSONObject(result.decodeToString()).also { assertTrue(it.toString(), it.isNull("error")) }
            }
            val entries = send("list").getJSONArray("entries")
            val active = (0 until entries.length()).associate { index ->
                entries.getJSONObject(index).let { it.getString("reading") to it.getBoolean("active") }
            }
            assertEquals(mapOf("はし" to false, "かわ" to true), active)
            assertEquals("かわ", send("forget", "はし").getJSONArray("entries").getJSONObject(0).getString("reading"))
            assertEquals(0, send("clear").getJSONArray("entries").length())
            assertEquals(0, send("list").getJSONArray("entries").length())
            assertEquals("unrelated fixture\n", predictions.readText())
        } finally {
            directory.deleteRecursively()
        }
    }
}
