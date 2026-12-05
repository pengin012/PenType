// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import app.meltype.keyboard.input.Direction
import app.meltype.keyboard.layout.*
import kotlin.test.*

class LayoutsTest {
    private val layouts = LayoutId.entries.map(Layouts::of)
    private fun names(layout: KeyboardLayout, row: Int) =
        layout.keys.filter { it.row == row }.sortedBy { it.col }.map { it.name }

    @Test fun availableLayoutsIncludeFlickQwertyAndSymbols() {
        assertEquals(setOf(LayoutId.ROMAJI, LayoutId.FLICK, LayoutId.QWERTY, LayoutId.ENGLISH_FLICK, LayoutId.NUMPAD, LayoutId.SYMBOLS, LayoutId.SYMBOLS2, LayoutId.FLICK_SYMBOLS),
            LayoutId.entries.toSet())
        assertEquals(LayoutId.ROMAJI, Layouts.romaji.id)
        assertEquals(LayoutId.QWERTY, Layouts.qwerty.id)
    }
    @Test fun japaneseAndEnglishQwertyRowsAreStable() {
        assertEquals(listOf("q","w","e","r","t","y","u","i","o","p"), names(Layouts.romaji, 0))
        assertEquals(listOf("a","s","d","f","g","h","j","k","l","ー"), names(Layouts.romaji, 1))
        assertEquals(listOf("シフト","z","x","c","v","b","n","m","削除"), names(Layouts.qwerty, 2))
        assertEquals(listOf("記号","、","空白","。","確定"), names(Layouts.romaji, 3))
        assertEquals(listOf("記号",",","空白",".","確定"), names(Layouts.qwerty, 3))
    }
    @Test fun kanaFlickReachesTsuAndTheModifier() {
        assertEquals(listOf("あ", "か", "さ"), (1..3).map { Layouts.flick.keyAt(it + .5f, .5f)!!.label })
        assertEquals(listOf("゛小", "わ", "、"), (1..3).map { Layouts.flick.keyAt(it + .5f, 3.5f)!!.label })
        assertEquals(KeyAction.Delete, Layouts.flick.keyAt(4.5f, .5f)!!.action)
        assertEquals(KeyAction.Space, Layouts.flick.keyAt(4.5f, 2.5f)!!.action)
        assertEquals(KeyAction.Enter, Layouts.flick.keyAt(4.5f, 3.5f)!!.action)
        assertEquals(1, Layouts.flick.keys.count { it.action == KeyAction.Enter })
        val ta = assertIs<KeyAction.Flick>(Layouts.flick.keyAt(1.5f, 1.5f)?.action)
        assertEquals('つ', ta.character(Direction.UP))
        assertEquals(KeyAction.FlickModify, Layouts.flick.keyAt(1.5f, 3.5f)?.action)
    }

    @Test fun englishFlickReachesEveryLetterWithoutMultiTap() {
        val groups = Layouts.englishFlick.keys.mapNotNull { it.action as? KeyAction.Flick }
        val letters = groups.flatMap { key -> Direction.entries.mapNotNull(key::character) }.filter(Char::isLetter)
        assertEquals(('a'..'z').toList(), letters)
        val abc = assertIs<KeyAction.Flick>(Layouts.englishFlick.keyAt(2.5f, .5f)?.action)
        assertEquals('a', abc.character(Direction.TAP))
        assertEquals('b', abc.character(Direction.LEFT))
        assertEquals('c', abc.character(Direction.UP))
        assertEquals('2', abc.character(Direction.DOWN))
        assertNull(abc.character(Direction.RIGHT))
        val digits = (0..2).flatMap { row -> (1..3).map { col ->
            assertIs<KeyAction.Flick>(Layouts.englishFlick.keyAt(col + .5f, row + .5f)?.action).character(Direction.DOWN)
        } }
        assertEquals(('1'..'9').toList(), digits)
        val zero = assertIs<KeyAction.Flick>(Layouts.englishFlick.keyAt(2.5f, 3.5f)?.action)
        assertEquals('0', zero.character(Direction.TAP))
    }

    @Test fun japaneseAndEnglishOpenTheSameNumericPad() {
        for (layout in listOf(Layouts.flick, Layouts.englishFlick)) {
            assertEquals(KeyAction.Switch(LayoutId.NUMPAD), layout.keyAt(.5f, 2.5f)?.action)
        }
        val pad = Layouts.numpad
        for ((row, digits) in listOf("123", "456", "789").withIndex()) {
            assertEquals(digits.map { KeyAction.Text(it.toString()) }, (1..3).map { pad.keyAt(it + .5f, row + .5f)?.action })
        }
        assertEquals(KeyAction.Text("0"), pad.keyAt(2.5f, 3.5f)?.action)
        assertEquals(KeyAction.Back, pad.keyAt(.5f, 3.5f)?.action)
    }
    @Test fun flickSymbolsReachEverySymbolPageCharacter() {
        val groups = Layouts.flickSymbols.keys.mapNotNull { it.action as? KeyAction.Flick }
        val reached = groups.flatMap { key -> Direction.entries.mapNotNull(key::character) }.toSet()
        // 記号のページ (symbols・symbols2) の 1 文字の記号は、すべてフリックでも出せる。
        val pages = (Layouts.symbols.keys + Layouts.symbols2.keys).mapNotNull { (it.action as? KeyAction.Text)?.text }
            .filter { it.length == 1 }.map { it[0] }.toSet() - ('0'..'9').toSet()
        assertEquals(emptySet(), pages - reached, "フリックで出せない記号")
        assertTrue('^' in reached, "^^ の代わりの ^")
        assertEquals(KeyAction.Switch(LayoutId.NUMPAD), Layouts.flickSymbols.keyAt(.5f, 2.5f)?.action)
        assertEquals(KeyAction.Back, Layouts.flickSymbols.keyAt(.5f, 3.5f)?.action)
        assertEquals(KeyAction.Enter, Layouts.flickSymbols.keyAt(4.5f, 3.5f)?.action)
    }
    @Test fun japaneseLettersProduceRomajiEvents() {
        val sent = Layouts.romaji.keys.mapNotNull { (it.action as? KeyAction.Romaji)?.char }.joinToString("")
        assertEquals("qwertyuiopasdfghjkl-zxcvbnm", sent)
    }
    @Test fun supportedLayoutsHaveNonOverlappingKeysAndRepeatOnlyDelete() {
        for (layout in layouts) {
            assertEquals(if (layout.id.isFlick || layout.id == LayoutId.NUMPAD) 5f else 10f, layout.columns)
            assertEquals(4, layout.rows)
            for (row in 0..3) {
                val keys = layout.keys.filter { it.row == row }.sortedBy { it.col }
                for (i in 0 until keys.lastIndex) assertTrue(keys[i].col + keys[i].width <= keys[i+1].col + 0.001f)
            }
            assertEquals(listOf(KeyAction.Delete), layout.keys.map { it.action }.filter { it.repeats })
        }
    }
    @Test fun symbolPagesAndEmojiReturnUseTheirOrigin() {
        assertEquals("abc", Layouts.backLabel(LayoutId.QWERTY))
        assertEquals("あa", Layouts.backLabel(LayoutId.ROMAJI))
        assertEquals("あa", Layouts.emojiBar(LayoutId.ROMAJI).keys.first().label)
        assertEquals("abc", Layouts.emojiBar(LayoutId.QWERTY).keys.first().label)
        assertEquals("?123", Layouts.emojiBar(LayoutId.SYMBOLS).keys.first().label)
    }
}
