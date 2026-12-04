// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import app.meltype.keyboard.view.FlickAlignment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlickAlignmentTest {
    @Test fun handSettingsShrinkTowardOppositeEdgesWithoutOverlappingTheUnusedMargin() {
        val full = FlickAlignment.Full.area(400f, 10f, 7f, 5f, 1f)
        val left = FlickAlignment.Left.area(400f, 10f, 7f, 5f, 1f)
        val right = FlickAlignment.Right.area(400f, 10f, 7f, 5f, 1f)

        assertTrue(left.width < full.width)
        assertEquals(left.width, right.width, .01f)
        assertEquals(full.left, left.left)
        assertEquals(full.right, right.right)
        assertFalse(right.contains(full.left))
        assertFalse(left.contains(left.right))
        assertTrue(right.contains(right.left))
    }

    @Test fun densityAndAvailableSpacePreserveTheMinimumKeyWidthWhenItFits() {
        val density = 3f
        val gap = 7f * density
        val narrow = FlickAlignment.Left.area(280f * density, 10f * density, gap, 5f, density)
        assertTrue(narrow.width / 5f - gap >= 44f * density)
        val veryNarrow = FlickAlignment.Right.area(225f, 10f, 7f, 5f, 1f)
        assertEquals(FlickAlignment.KeyArea(10f, 215f), veryNarrow)
    }

    @Test fun unfoldedScreensKeepAReachableFlickArea() {
        val right = FlickAlignment.Right.area(850f, 12f, 6f, 5f, 1f)
        assertEquals(360f, right.width)
        assertEquals(838f, right.right)
    }
}
