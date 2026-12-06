// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.annotation.TargetApi
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.util.Log
import android.util.LruCache
import java.io.IOException

internal data class GlassStyle(val transparency: Int, val highlight: Int, val refraction: Int) {
    // キートップには下限を設け、明暗の異なる入力先でも文字の輪郭を保つ。
    val surfaceAlpha: Int get() = 255 - transparency * 255 / 100
    val keyAlpha: Int get() = 250 - transparency * 65 / 100
    val edgeAlpha: Int get() = highlight * 255 / 100

    companion object {
        val Default = GlassStyle(66, 74, 55)
        val Transparency = 0..90
        val Effect = 0..100
    }
}

/** PrismalAGSL の屈折を、PenType 内で生成した背景に適用する。*/
internal class PrismalSurface(private val context: Context, cacheSize: Int = 1) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private data class SurfaceKey(
        val width: Int, val height: Int, val accent: Int, val base: Int, val refraction: Int, val highlight: Int,
        val radius: Float, val lens: Boolean,
    )
    private data class Shaders(val fallback: Shader, val refracted: Shader?, val rim: Shader?)
    // Keycaps share shaders of the same size and color, including while pressing or repeating a key.
    private val shaders = LruCache<SurfaceKey, Shaders>(cacheSize)

    private val source by lazy { shaderSource(context, "prismal-gradient-glass.agsl") }
    private val lensSource by lazy { shaderSource(context, "pentype-glass-lens.agsl") }

    companion object {
        private val shaderText = mutableMapOf<String, String?>()

        @Synchronized private fun shaderSource(context: Context, asset: String): String? =
            shaderText.getOrPut(asset) {
                try {
                    context.assets.open(asset).bufferedReader().use { it.readText() }
                } catch (error: IOException) {
                    Log.w("PenType", "Glass shader asset unavailable", error)
                    null
                }
            }
    }

    fun draw(
        canvas: Canvas, width: Int, height: Int, accent: Int, base: Int, radius: Float, alpha: Int, style: GlassStyle,
        lens: Boolean = false, edge: Boolean = true,
    ) {
        if (width <= 0 || height <= 0) return
        val key = SurfaceKey(width, height, accent, base, style.refraction, style.highlight, radius, lens)
        val surface = shaders.get(key) ?: run {
            val gradient = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                if (lens) intArrayOf(blend(base, Color.WHITE, .55f), blend(base, accent, .12f),
                    blend(base, accent, .32f), blend(base, Color.WHITE, .25f))
                else intArrayOf(blend(base, accent, .19f), blend(base, Color.WHITE, .045f),
                    blend(base, accent, .10f), base),
                floatArrayOf(0f, .36f, .72f, 1f), Shader.TileMode.CLAMP,
            )
            val refracted = if (Build.VERSION.SDK_INT >= 33) runCatching {
                if (lens) lensSource?.let { lens(it, gradient, width, height, radius, style) }
                else if (style.refraction > 0) source?.let { refract(it, gradient, width, height, accent, style.refraction) }
                else null
            }.getOrNull() else null
            val rim = if (lens) LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                intArrayOf(Color.WHITE, 0x0DFFFFFF, 0x55242B43, 0xCCFFFFFF.toInt()),
                floatArrayOf(0f, .42f, .72f, 1f), Shader.TileMode.CLAMP,
            ) else null
            Shaders(gradient, refracted, rim).also { shaders.put(key, it) }
        }
        paint.shader = if (canvas.isHardwareAccelerated) surface.refracted ?: surface.fallback else surface.fallback
        paint.alpha = alpha
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), radius, radius, paint)
        paint.shader = null
        if (edge && style.highlight > 0) {
            val stroke = context.resources.displayMetrics.density * if (lens) 1.65f else 1f
            paint.color = Color.WHITE
            paint.shader = surface.rim
            paint.alpha = style.edgeAlpha
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawRoundRect(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2, radius, radius, paint)
            paint.style = Paint.Style.FILL
            paint.shader = null
        }
    }

    @TargetApi(33)
    internal fun lens(source: String, backdrop: Shader, width: Int, height: Int, radius: Float, style: GlassStyle): Shader =
        RuntimeShader(source).apply {
            setInputShader("content", backdrop)
            setFloatUniform("size", width.toFloat(), height.toFloat())
            setFloatUniform("corner", radius.coerceAtMost(minOf(width, height) / 2f))
            setFloatUniform("strength", minOf(width, height) * .42f * style.refraction / 100f)
            setFloatUniform("glint", style.highlight / 100f)
        }

    @TargetApi(33)
    internal fun refract(
        source: String, gradient: Shader, width: Int, height: Int, accent: Int,
        strength: Int = GlassStyle.Default.refraction,
    ): Shader {
        val density = context.resources.displayMetrics.density
        return RuntimeShader(source).apply {
            setInputShader("content", gradient)
            setFloatUniform("size", width.toFloat(), height.toFloat())
            setFloatUniform("refractionHeight", 25f * density)
            setFloatUniform("refractionAmount", 42f * density * strength / 100f)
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

internal fun blend(base: Int, accent: Int, fraction: Float): Int {
    fun mix(base: Int, accent: Int) = (base + (accent - base) * fraction).toInt()
    return Color.rgb(
        mix(Color.red(base), Color.red(accent)),
        mix(Color.green(base), Color.green(accent)),
        mix(Color.blue(base), Color.blue(accent)),
    )
}

/** 画面・カード・ボタンで同じ屈折と縁を使う。色は各画面の文字とのコントラストを保つ。 */
internal fun glassBackground(
    context: Context, base: Int, radiusDp: Float, style: GlassStyle,
    button: Boolean = false, alpha: Int = style.surfaceAlpha, lens: Boolean = button, edge: Boolean = true,
): Drawable {
    val radius = radiusDp * context.resources.displayMetrics.density
    val surface = object : Drawable() {
        private val glass = PrismalSurface(context)
        private val accent = Palette.of(context).accent
        private var opacity = alpha

        override fun draw(canvas: Canvas) {
            val checkpoint = canvas.save()
            canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
            glass.draw(canvas, bounds.width(), bounds.height(), accent, base, radius, opacity, style, lens, edge)
            canvas.restoreToCount(checkpoint)
        }

        override fun getOutline(outline: Outline) {
            if (!bounds.isEmpty) outline.setRoundRect(bounds, radius)
        }

        override fun setAlpha(alpha: Int) {
            opacity = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) = Unit
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
    return if (!button) surface else RippleDrawable(
        ColorStateList.valueOf(0x33178B78), surface, GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = radius
        },
    )
}

/** カード越しに色の流れが見えるよう、設定画面の背後に淡い2色のグラデーションを置く。 */
internal fun glassBackdrop(context: Context, base: Int): Drawable = object : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tint = Palette.of(context).accent
    private var second: Shader? = null

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val width = bounds.width().toFloat()
        val height = bounds.height().toFloat()
        val radius = maxOf(width, height, 1f)
        paint.shader = RadialGradient(
            bounds.left + width * .08f, bounds.top + height * .11f, radius,
            blend(base, tint, .29f), base, Shader.TileMode.CLAMP,
        )
        second = RadialGradient(
            bounds.left + width * .9f, bounds.top + height * .76f, radius * .53f,
            (blend(base, 0xFF7799DA.toInt(), .34f) and 0x00FFFFFF) or 0xBB000000.toInt(),
            Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
    }

    override fun draw(canvas: Canvas) {
        val first = paint.shader
        canvas.drawRect(bounds, paint)
        paint.shader = second
        canvas.drawRect(bounds, paint)
        paint.shader = first
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
