// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import app.meltype.keyboard.input.Direction

internal data class FlickGuideGeometry(val x: Float, val y: Float, val cell: Float) {
    fun center(direction: Direction): Pair<Float, Float> = when (direction) {
        Direction.TAP -> x to y
        Direction.LEFT -> (x - cell) to y
        Direction.UP -> x to (y - cell)
        Direction.RIGHT -> (x + cell) to y
        Direction.DOWN -> x to (y + cell)
    }

    companion object {
        /** Stay centered on the pressed key. Make the cross smaller near the edges instead of moving it. */
        fun atKey(x: Float, y: Float, preferredCell: Float, width: Int, height: Int): FlickGuideGeometry? {
            val cell = minOf(preferredCell, minOf(x, y, width - x, height - y) / 1.5f)
            return if (cell > 0f) FlickGuideGeometry(x, y, cell) else null
        }
    }
}
