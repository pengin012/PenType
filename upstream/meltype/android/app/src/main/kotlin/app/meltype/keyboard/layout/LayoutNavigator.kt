// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.layout

/**
 * 文字、テンキー、記号のページと絵文字画面の状態を持つ（spec 04「配列の切り替え」）。
 * 文字のページが日本語の配列か英語の配列かは、Core の言語モード（[japanese]）で決まる。画面にも入力欄にも触らない。
 */
class LayoutNavigator {
    /** Core の言語モードが日本語か（応答の state.languageMode）。 */
    var japanese: Boolean = true
    var flick: Boolean = false

    /** テンキーまたは記号のページ。文字のページなら null。 */
    private var page: LayoutId? = null

    /** 文字のページの配列。数字・記号のページの戻るキーの行き先でもある。 */
    val letters: LayoutId get() = if (japanese) { if (flick) LayoutId.FLICK else LayoutId.ROMAJI } else { if (flick) LayoutId.ENGLISH_FLICK else LayoutId.QWERTY }

    /** いま出している配列。絵文字の画面が開いているあいだは、開く前の配列。 */
    val current: LayoutId get() = page ?: letters

    var emojiOpen: Boolean = false
        private set

    /** 入力欄に入ったとき。[symbols] なら数字・記号のページで始める。 */
    fun start(symbols: Boolean) {
        emojiOpen = false
        page = if (symbols) (if (flick) LayoutId.NUMPAD else LayoutId.SYMBOLS) else null
    }

    /** ?123・#+=・123（[target] は数字・記号のページ）。絵文字の画面の戻るキーも、開く前の配列を [target] にしてここへ来る。 */
    fun switchTo(target: LayoutId) {
        if (emojiOpen) {
            emojiOpen = false
            return
        }
        when (target) {
            LayoutId.SYMBOLS -> page = if (flick) LayoutId.NUMPAD else target
            // フリックでは、記号の 2 ページ目は QWERTY 型のタップ配列でなくフリックの記号配列にする。
            LayoutId.SYMBOLS2 -> page = if (flick) LayoutId.FLICK_SYMBOLS else target
            LayoutId.NUMPAD, LayoutId.FLICK_SYMBOLS -> page = target
            else -> Unit
        }
    }

    /** 数字・記号のページの戻るキー。 */
    fun back() {
        if (!emojiOpen) page = null
    }

    fun openEmoji() { emojiOpen = true }

    fun closeEmoji() { emojiOpen = false }
}
