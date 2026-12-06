// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import app.meltype.keyboard.Settings

data class Palette(
    val background: Int,
    val key: Int,
    val functionKey: Int,
    val keyPressed: Int,
    val functionKeyPressed: Int,
    /** 確定キーの色と、その上に描く文字や絵の色。 */
    val pill: Int,
    val pillPressed: Int,
    val onPill: Int,
    /** フリックの案内の中の色と、ふちの線の色。キーと見分けがつく色にする。 */
    val popup: Int,
    val popupOutline: Int,
    val text: Int,
    val subText: Int,
    val accent: Int,
    /** [accent] で塗った上に書く文字の色。 */
    val onAccent: Int,
) {
    companion object {
        // 記号とかなを同じ色で読み取れるよう、すべてのキーに共通の文字色を使う。
        private fun create(dark: Boolean): Palette = Palette(
            background = if (dark) 0xE51F232C.toInt() else 0xB8F4F4F4.toInt(),
            key = if (dark) 0xFF333A46.toInt() else 0xFFFFFFFF.toInt(),
            functionKey = if (dark) 0xFF424C5C.toInt() else 0xFFE1E7F0.toInt(),
            keyPressed = if (dark) 0xFF535F72.toInt() else 0xFFD2DCEC.toInt(),
            functionKeyPressed = if (dark) 0xFF586677.toInt() else 0xFFBECBDD.toInt(),
            pill = if (dark) 0xFF8EDBCC.toInt() else 0xFF176353.toInt(),
            pillPressed = if (dark) 0xFF63C4B1.toInt() else 0xFF104B3F.toInt(),
            onPill = if (dark) 0xFF102D28.toInt() else 0xFFFFFFFF.toInt(),
            popup = if (dark) 0xFF185345.toInt() else 0xFF89C8AD.toInt(),
            popupOutline = if (dark) 0xFF9CC9BE.toInt() else 0xFF326C60.toInt(),
            text = if (dark) 0xFFF2F6FB.toInt() else 0xFF1B2633.toInt(),
            subText = if (dark) 0xFFBAC7D6.toInt() else 0xFF4F5D6D.toInt(),
            accent = if (dark) 0xFF8EDBCC.toInt() else 0xFF176353.toInt(),
            onAccent = if (dark) 0xFF102D28.toInt() else 0xFFFFFFFF.toInt(),
        )
        internal val light by lazy { create(false) }
        internal val dark by lazy { create(true) }

        private fun contrast(a: Int, b: Int): Double {
            val x = Color.luminance(a).toDouble()
            val y = Color.luminance(b).toDouble()
            return (maxOf(x, y) + .05) / (minOf(x, y) + .05)
        }

        fun of(context: Context): Palette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            val settings = Settings(context)
            val original = when (settings.keyboardColorMode) {
                "light" -> light
                "dark" -> dark
                else -> if (night == Configuration.UI_MODE_NIGHT_YES) dark else light
            }
            val background = settings.color("background") ?: original.background
            val key = settings.color("key") ?: original.key
            val function = settings.color("function") ?: original.functionKey
            val accent = settings.color("accent") ?: original.accent
            val ink = settings.color("text")
            fun readable(base: Int, preferred: Int): Int =
                if (contrast(base, preferred) >= 4.5) preferred
                else if (contrast(base, Color.BLACK) >= contrast(base, Color.WHITE)) Color.BLACK else Color.WHITE
            val text = ink ?: original.text
            val onAccent = readable(accent, text)
            return original.copy(
                background = background, key = key, functionKey = function,
                accent = accent, pill = accent, onAccent = onAccent, onPill = onAccent,
                pillPressed = if (accent == original.accent) original.pillPressed else blend(accent, onAccent, .12f),
                keyPressed = if (key == original.key) original.keyPressed else blend(key, readable(key, text), .15f),
                functionKeyPressed = if (function == original.functionKey) original.functionKeyPressed else blend(function, readable(function, text), .15f),
                text = text, subText = ink ?: original.subText,
            )
        }
    }
}
