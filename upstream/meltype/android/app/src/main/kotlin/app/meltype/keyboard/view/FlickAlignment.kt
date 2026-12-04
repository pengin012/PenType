// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

enum class FlickAlignment(val label: String) {
    Full("全幅"), Left("左手"), Right("右手");

    data class KeyArea(val left: Float, val right: Float) {
        val width: Float get() = right - left
        fun contains(x: Float): Boolean = x >= left && x < right
    }

    internal fun area(width: Float, inset: Float, gap: Float, columns: Float, density: Float): KeyArea {
        val full = KeyArea(inset, width - inset)
        if (this == Full) return full

        // Five columns remain wide enough to touch even on a narrow screen.
        val minimum = columns * (44f * density + gap)
        val compact = (full.width * .78f).coerceAtMost(360f * density)
            .coerceAtLeast(minimum).coerceAtMost(full.width)
        return if (this == Left) KeyArea(full.left, full.left + compact)
               else KeyArea(full.right - compact, full.right)
    }
}
