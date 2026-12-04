// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import app.meltype.keyboard.input.Direction
import app.meltype.keyboard.layout.Layouts
import app.meltype.keyboard.layout.KeyAction
import kotlin.test.Test
import kotlin.test.assertEquals

class FlickKanaTest {
    @Test fun directionsFollowSwipeAndIgnoreSmallDrift() {
        assertEquals(Direction.TAP, Direction.fromDelta(2f, 3f, 10f))
        assertEquals(Direction.LEFT, Direction.fromDelta(-20f, 4f, 10f))
        assertEquals(Direction.UP, Direction.fromDelta(4f, -20f, 10f))
        assertEquals(Direction.RIGHT, Direction.fromDelta(20f, 4f, 10f))
        assertEquals(Direction.DOWN, Direction.fromDelta(4f, 20f, 10f))
    }
    @Test fun englishFlickProvidesEveryLetterOnce() {
        val chars = Layouts.englishFlick.keys.mapNotNull { it.action as? KeyAction.Flick }
            .flatMap { it.choices }.filter { it.length == 1 && it[0] in 'a'..'z' }.sorted()
        assertEquals(('a'..'z').map { it.toString() }, chars)
    }
}
