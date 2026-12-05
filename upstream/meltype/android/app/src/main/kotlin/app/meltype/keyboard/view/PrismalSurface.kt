// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build

/** PrismalAGSL の屈折を、キーボード内で生成した背景に適用する。入力先の画面は参照しない。 */
internal class PrismalSurface(private val context: Context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var cached = Triple(0, 0, 0)
    private var fallback: Shader? = null
    private var refracted: Shader? = null

    private var source: String? = null

    fun prepare() {
        if (Build.VERSION.SDK_INT >= 33 && source == null) {
            source = context.assets.open("prismal-gradient-glass.agsl").bufferedReader().use { it.readText() }
        }
    }

    fun draw(canvas: Canvas, width: Int, height: Int, accent: Int) {
        if (width <= 0 || height <= 0) return
        if (cached.first != width || cached.second != height || cached.third != accent) {
            cached = Triple(width, height, accent)
            val gradient = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(accent, Color.rgb(45, 57, 85), Color.rgb(30, 35, 48)),
                floatArrayOf(0f, .37f, 1f), Shader.TileMode.CLAMP,
            )
            fallback = gradient
            refracted = if (Build.VERSION.SDK_INT >= 33) source?.let {
                runCatching { refract(it, gradient, width, height, accent) }.getOrNull()
            } else null
        }
        paint.shader = if (canvas.isHardwareAccelerated) refracted ?: fallback else fallback
        paint.alpha = 220
        val radius = 18f * context.resources.displayMetrics.density
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
    }

    @TargetApi(33)
    internal fun refract(source: String, gradient: Shader, width: Int, height: Int, accent: Int): Shader {
        val density = context.resources.displayMetrics.density
        return RuntimeShader(source).apply {
            setInputShader("content", gradient)
            setFloatUniform("size", width.toFloat(), height.toFloat())
            setFloatUniform("refractionHeight", 25f * density)
            setFloatUniform("refractionAmount", 23f * density)
            setFloatUniform("topWeight", 1f)
            setFloatUniform("middleWeight", .45f)
            setFloatUniform("bottomWeight", .8f)
            // 背景はキーの全面に必要なので、元のシェーダーの縦フェードを表示範囲の外に置く。
            setFloatUniform("blurFadeStart", -2f)
            setFloatUniform("blurFadeEnd", -.1f)
            setColorUniform("tint", accent)
            setFloatUniform("tintIntensity", .18f)
        }
    }
}
