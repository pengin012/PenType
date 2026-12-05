// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import kotlin.math.roundToInt

enum class KeyboardHeight(val label: String) {
    Compact("コンパクト"), Standard("標準"), Large("大きめ"),
}

/**
 * One source of truth for key and candidate geometry. Inputs are the actual
 * keyboard window width and the available display height in density-independent
 * pixels, not raw physical pixels or an assumed device model.
 */
object KeyboardHeights {
    data class Metrics(
        val rowDp: Int,
        val barDp: Int,
        val gapXDp: Int,
        val gapYDp: Int,
        val sideDp: Int,
        val topDp: Int,
        val bottomDp: Int,
    )

    fun forViewport(widthDp: Float, heightDp: Float, height: KeyboardHeight = KeyboardHeight.Standard,
                    heightPercent: Int = 100): Metrics {
        val w = widthDp.takeIf { it.isFinite() && it > 0f } ?: 400f
        val h = heightDp.takeIf { it.isFinite() && it > 0f } ?: 800f
        // Square and portrait unfolded screens retain full-height touch targets;
        // only truly wide viewports use the compact landscape scale.
        val wide = w > h * 1.12f
        // 縦向きのスマートフォンは画面を広く使えるようにし、キーの高さは 50dp 以上に保つ。
        val compactPhone = !wide && w < 600f
        val row = if (wide) (h * 0.11f).roundToInt().coerceIn(46, 58)
                  else if (compactPhone) (h * 0.06f).roundToInt().coerceIn(50, 56)
                  else (h * 0.074f).roundToInt().coerceIn(54, 66)
        val bar = if (wide) (h * 0.082f).roundToInt().coerceIn(32, 44)
                  else if (compactPhone) 44
                  else (h * 0.055f).roundToInt().coerceIn(48, 52)
        val standard = if (wide) Metrics(row, bar, 6, 6, 12, 7, 7)
                       else if (compactPhone) Metrics(row, bar, 7, 6, 10, 6, 6)
                       else Metrics(row, bar, 7, 9, 10, 11, 10)
        val preset = when (height) {
            KeyboardHeight.Compact -> standard.copy(
                rowDp = (row - 6).coerceAtLeast(if (wide) 46 else 48),
                barDp = (bar - 4).coerceAtLeast(if (wide) 32 else 40),
                gapYDp = 4, topDp = 4, bottomDp = 4,
            )
            KeyboardHeight.Standard -> standard
            KeyboardHeight.Large -> standard.copy(rowDp = row + 8, barDp = bar + 4)
        }
        // 低くしてもキーは指で押せる高さを確保する。横画面では候補バーも小さく保つ。
        return preset.copy(
            rowDp = (preset.rowDp * heightPercent / 100f).roundToInt().coerceAtLeast(44),
            barDp = (preset.barDp * heightPercent / 100f).roundToInt().coerceIn(32, 56),
        )
    }
}
