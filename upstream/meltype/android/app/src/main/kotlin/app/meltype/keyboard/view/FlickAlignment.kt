// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

enum class FlickAlignment(val label: String) {
    Full("全幅"), Left("左手"), Right("右手");

    data class KeyArea(val left: Float, val right: Float) {
        val width: Float get() = right - left
        fun contains(x: Float): Boolean = x >= left && x < right
    }

    internal fun area(width: Float, inset: Float, gap: Float, columns: Float, density: Float, widthPercent: Int = 100): KeyArea {
        val full = KeyArea(inset, width - inset)

        // フリックは大きなタップ領域を優先し、列が多い QWERTY は幅を縮められるようにする。
        val minimum = columns * (minOf(44f, 260f / columns) * density + gap)
        val requested = full.width * widthPercent / 100f
        val compact = if (this == Full || widthPercent != 100) requested
            else (requested * .78f).coerceAtMost(360f * density)
        val actual = compact.coerceAtLeast(minimum).coerceAtMost(full.width)
        val left = when (this) {
            Left -> full.left
            Right -> full.right - actual
            Full -> (width - actual) / 2f
        }
        return KeyArea(left, left + actual)
    }
}
