// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import app.meltype.keyboard.view.PrismalSurface
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PrismalSmokeTest {
    @Test fun bundledShaderCompilesOnAndroid() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val agsl = context.assets.open("prismal-gradient-glass.agsl").bufferedReader().use { it.readText() }
        val backdrop = LinearGradient(0f, 0f, 100f, 100f, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP)
        assertTrue(PrismalSurface(context).refract(agsl, backdrop, 100, 100, Color.CYAN) is RuntimeShader)
    }
}
