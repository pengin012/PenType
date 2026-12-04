// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import app.meltype.keyboard.input.Direction
import app.meltype.keyboard.view.FlickGuideGeometry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class FlickGuideGeometryTest {
    @Test fun guideStaysCenteredWithEveryDirectionVisibleAtTheEdges() {
        val width = 320
        val height = 184
        for ((x, y) in listOf(30f to 25f, 290f to 25f, 30f to 159f, 290f to 159f, 160f to 92f)) {
            val guide = assertNotNull(FlickGuideGeometry.atKey(x, y, 29f, width, height))
            assertEquals(x to y, guide.center(Direction.TAP))
            assertTrue(guide.center(Direction.LEFT).first < x)
            assertTrue(guide.center(Direction.RIGHT).first > x)
            assertTrue(guide.center(Direction.UP).second < y)
            assertTrue(guide.center(Direction.DOWN).second > y)
            val half = guide.cell / 2
            for (direction in Direction.entries) {
                val (cx, cy) = guide.center(direction)
                assertTrue(cx - half >= -0.001f && cx + half <= width + 0.001f)
                assertTrue(cy - half >= -0.001f && cy + half <= height + 0.001f)
            }
        }
    }
}
