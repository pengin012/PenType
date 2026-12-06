// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import app.meltype.keyboard.view.PrismalSurface
import app.meltype.keyboard.view.GlassStyle
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

class PrismalSmokeTest {
    @Test fun backgroundAndButtonsKeepIndependentTransparency() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "appearance-test"
        val context = object : ContextWrapper(target) {
            override fun getSharedPreferences(ignored: String, mode: Int) = target.getSharedPreferences(name, mode)
        }
        try {
            val settings = Settings(context)
            settings.glassStyle = GlassStyle(12, 28, 36)
            settings.buttonGlassStyle = GlassStyle(90, 72, 61)
            val reopened = Settings(context)
            assertEquals(GlassStyle(12, 28, 36), reopened.glassStyle)
            assertEquals(GlassStyle(90, 72, 61), reopened.buttonGlassStyle)
            assertEquals(26, reopened.buttonGlassStyle.surfaceAlpha)
        } finally {
            target.deleteSharedPreferences(name)
        }
    }

    @Test fun bundledShaderCompilesOnAndroid() {
        assumeTrue(Build.VERSION.SDK_INT >= 33)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val agsl = context.assets.open("prismal-gradient-glass.agsl").bufferedReader().use { it.readText() }
        val backdrop = LinearGradient(0f, 0f, 100f, 100f, Color.BLACK, Color.WHITE, Shader.TileMode.CLAMP)
        val surface = PrismalSurface(context)
        assertTrue(surface.refract(agsl, backdrop, 100, 100, Color.CYAN) is RuntimeShader)
        val lens = context.assets.open("pentype-glass-lens.agsl").bufferedReader().use { it.readText() }
        assertTrue(surface.lens(lens, backdrop, 60, 42, 12f, GlassStyle.Default) is RuntimeShader)
    }
}
