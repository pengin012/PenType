// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.input

/** Key press event type for Android soft-key touch dispatch. */
enum class Direction { TAP, LEFT, UP, RIGHT, DOWN;
    companion object {
        fun fromDelta(dx: Float, dy: Float, threshold: Float): Direction {
            if (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) < threshold) return TAP
            return if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) { if (dx < 0) LEFT else RIGHT }
                else { if (dy < 0) UP else DOWN }
        }
    }
}

enum class FlickSensitivity(val label: String, val distance: Float) {
    Sensitive("高め", 0.18f), Standard("標準", 0.25f), Steady("低め", 0.34f),
}
