// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.layout

object Layouts {
    private class Spec(val action: KeyAction, val label: String, val name: String, val width: Float)

    /** 文字を書くキー。[name] を省くと、書いてある文字が名前になる。 */
    private fun key(action: KeyAction, label: String, name: String = label, width: Float = 1f) = Spec(action, label, name, width)

    /** 絵で出すキー。書く文字はない。 */
    private fun picture(action: KeyAction, name: String, width: Float = 1f) = Spec(action, "", name, width)

    private fun texts(chars: String) = chars.map { key(KeyAction.Text(it.toString()), it.toString()) }

    /** 行ごとのキーを左から並べて Key にする。Pair の first は、その行の左端の列。 */
    private fun build(rows: List<Pair<Float, List<Spec>>>): List<Key> =
        rows.flatMapIndexed { r, (start, row) ->
            var col = start
            row.map { s -> Key(s.action, s.label, s.name, col, r, s.width).also { col += s.width } }
        }

    private fun delete(width: Float = 1f) = picture(KeyAction.Delete, "削除", width)
    private fun space(width: Float = 1f) = picture(KeyAction.Space, "空白", width)
    private fun enter(width: Float = 1f) = picture(KeyAction.Enter, "確定", width)
    private fun emoji(width: Float = 1f) = picture(KeyAction.Emoji, "絵文字", width)
    private fun symbols(width: Float) = key(KeyAction.Switch(LayoutId.SYMBOLS), "?123", "記号", width)
    private fun language(width: Float = 1f) = key(KeyAction.Language, "あa", "かな・英字切り替え", width)
    private fun comma() = key(KeyAction.Text(","), ",")
    private fun period() = key(KeyAction.Text("."), ".")
    private fun punct(label: String, width: Float = 1f) = key(KeyAction.Text(label), label, width = width)
    private fun moreSymbols() = key(KeyAction.Switch(LayoutId.SYMBOLS2), "#+=", "記号2ページ", 1.5f)
    private fun firstSymbols() = key(KeyAction.Switch(LayoutId.SYMBOLS), "123", "記号1ページ", 1.5f)

    val qwerty: KeyboardLayout by lazy {
        KeyboardLayout(LayoutId.QWERTY, 10f, 4, build(listOf(
            0f to texts("qwertyuiop"),
            0.5f to texts("asdfghjkl"),
            0f to listOf(picture(KeyAction.Shift, "シフト", 1.5f)) + texts("zxcvbnm") + delete(1.5f),
            0f to listOf(symbols(1.65f), comma(), space(4.45f), period(), enter(1.9f)),
        )))
    }

    /** QWERTY でローマ字を打つ配列。英字配列と同じ大きさのキーで、2行目の右の端に長音のキーがある。 */
    val romaji: KeyboardLayout by lazy {
        fun letters(chars: String) = chars.map { key(KeyAction.Romaji(it), it.toString()) }
        fun mark(char: Char, label: String) = key(KeyAction.Romaji(char), label)
        KeyboardLayout(LayoutId.ROMAJI, 10f, 4, build(listOf(
            0f to letters("qwertyuiop"),
            0f to letters("asdfghjkl") + mark('-', "ー"),
            0f to listOf(picture(KeyAction.Shift, "シフト", 1.5f)) + letters("zxcvbnm") + delete(1.5f),
            0f to listOf(symbols(1.65f), punct("、"), space(4.45f), punct("。"), enter(1.9f)),
        )))
    }

    /** 左右に操作キー、中央に 12 個のかなキーを置く。 */
    val flick: KeyboardLayout by lazy {
        fun kana(row: Int, col: Int, vararg chars: String) =
            Key(KeyAction.Flick(chars.toList()), chars[0], chars[0], col.toFloat(), row)
        fun control(row: Int, col: Int, action: KeyAction, label: String, name: String, rows: Int = 1) =
            Key(action, label, name, col.toFloat(), row, rowSpan = rows)
        KeyboardLayout(LayoutId.FLICK, 5f, 4, listOf(
            control(0, 0, KeyAction.Undo, "↶", "元に戻す"),
            kana(0, 1, "あ", "い", "う", "え", "お"), kana(0, 2, "か", "き", "く", "け", "こ"),
            kana(0, 3, "さ", "し", "す", "せ", "そ"), control(0, 4, KeyAction.Delete, "", "削除"),
            control(1, 0, KeyAction.Cursor(-1), "◀", "左に移動"),
            kana(1, 1, "た", "ち", "つ", "て", "と"), kana(1, 2, "な", "に", "ぬ", "ね", "の"),
            kana(1, 3, "は", "ひ", "ふ", "へ", "ほ"), control(1, 4, KeyAction.Cursor(1), "▶", "右に移動"),
            control(2, 0, KeyAction.Switch(LayoutId.NUMPAD), "123", "数字と記号"),
            kana(2, 1, "ま", "み", "む", "め", "も"), kana(2, 2, "や", "", "ゆ", "", "よ"),
            kana(2, 3, "ら", "り", "る", "れ", "ろ"), control(2, 4, KeyAction.Space, "", "空白"),
            control(3, 0, KeyAction.Language, "ABC", "英字フリックに切り替え"),
            control(3, 1, KeyAction.FlickModify, "゛小", "濁点・小文字"),
            kana(3, 2, "わ", "を", "ん", "ー", "〜"), kana(3, 3, "、", "。", "？", "！", "・"),
            control(3, 4, KeyAction.Enter, "", "確定"),
        ))
    }

    /** 2〜9 の英字を電話のテンキーと同じ位置に置く。各グループの下方向から数字を入力する。 */
    val englishFlick: KeyboardLayout by lazy {
        fun group(row: Int, col: Int, label: String, vararg chars: String) =
            Key(KeyAction.Flick(chars.toList()), label, label, col.toFloat(), row)
        fun control(row: Int, col: Int, action: KeyAction, label: String, name: String) =
            Key(action, label, name, col.toFloat(), row)
        KeyboardLayout(LayoutId.ENGLISH_FLICK, 5f, 4, listOf(
            control(0, 0, KeyAction.Undo, "↶", "元に戻す"),
            group(0, 1, "@ / :", "@", "/", ":", "_", "1"),
            group(0, 2, "abc", "a", "b", "c", "", "2"),
            group(0, 3, "def", "d", "e", "f", "", "3"), control(0, 4, KeyAction.Delete, "", "削除"),
            control(1, 0, KeyAction.Cursor(-1), "◀", "左に移動"),
            group(1, 1, "ghi", "g", "h", "i", "", "4"), group(1, 2, "jkl", "j", "k", "l", "", "5"),
            group(1, 3, "mno", "m", "n", "o", "", "6"), control(1, 4, KeyAction.Cursor(1), "▶", "右に移動"),
            control(2, 0, KeyAction.Switch(LayoutId.NUMPAD), "123", "数字と記号"),
            group(2, 1, "pqrs", "p", "q", "r", "s", "7"), group(2, 2, "tuv", "t", "u", "v", "", "8"),
            group(2, 3, "wxyz", "w", "x", "y", "z", "9"), control(2, 4, KeyAction.Space, "", "空白"),
            control(3, 0, KeyAction.Language, "かな", "かなフリックに切り替え"),
            control(3, 1, KeyAction.Shift, "", "シフト"),
            group(3, 2, "0", "0", "-", "+", "'", ""),
            group(3, 3, ". , ?", ".", ",", "?", "!", "#"), control(3, 4, KeyAction.Enter, "", "確定"),
        ))
    }

    /**
     * フリックの記号配列。かな・英字のフリックと同じ 5 列の形で、記号をフリックで出す
     * (QWERTY 型の記号配列は 10 列のタップ式で、フリックの途中では打ち方が変わってしまう)。
     * 並びは記号のページ (symbols・symbols2) の文字を種類でまとめたもの。数字はテンキーにあるので入れない。
     */
    val flickSymbols: KeyboardLayout by lazy {
        fun group(row: Int, col: Int, vararg chars: String) =
            Key(KeyAction.Flick(chars.toList()), chars[0], chars[0], col.toFloat(), row)
        fun control(row: Int, col: Int, action: KeyAction, label: String, name: String) =
            Key(action, label, name, col.toFloat(), row)
        KeyboardLayout(LayoutId.FLICK_SYMBOLS, 5f, 4, listOf(
            control(0, 0, KeyAction.Undo, "↶", "元に戻す"),
            group(0, 1, "(", "[", "{", "「", "『"), group(0, 2, ")", "]", "}", "」", "』"),
            group(0, 3, "、", "。", "・", ",", "."), control(0, 4, KeyAction.Delete, "", "削除"),
            control(1, 0, KeyAction.Cursor(-1), "◀", "左に移動"),
            group(1, 1, "？", "！", "?", "!", "…"), group(1, 2, "¥", "$", "€", "", ""),
            group(1, 3, "+", "-", "*", "/", "="), control(1, 4, KeyAction.Cursor(1), "▶", "右に移動"),
            control(2, 0, KeyAction.Switch(LayoutId.NUMPAD), "123", "数字と記号"),
            group(2, 1, "%", "#", "&", "@", "^"), group(2, 2, "\"", "'", "`", "", ""),
            group(2, 3, ";", ":", "|", "\\", "_"), control(2, 4, KeyAction.Space, "", "空白"),
            control(3, 0, KeyAction.Back, "あa", "文字の配列に戻る"),
            group(3, 1, "•", "‥", "", "", ""), group(3, 2, "<", ">", "", "", ""),
            group(3, 3, "〜", "~", "", "", ""), control(3, 4, KeyAction.Enter, "", "確定"),
        ))
    }

    val numpad: KeyboardLayout by lazy {
        KeyboardLayout(LayoutId.NUMPAD, 5f, 4, build(listOf(
            0f to listOf(punct("+")) + texts("123") + delete(),
            0f to listOf(punct("-")) + texts("456") + punct("/"),
            0f to listOf(key(KeyAction.Switch(LayoutId.SYMBOLS2), "記号")) + texts("789") + space(),
            0f to listOf(key(KeyAction.Back, "あa", "文字の配列に戻る"), punct(","), punct("0"), punct("."), enter()),
        )))
    }

    val symbols: KeyboardLayout by lazy {
        KeyboardLayout(LayoutId.SYMBOLS, 10f, 4, build(listOf(
            0f to texts("1234567890"),
            0f to texts("-/:@()「」¥&"),
            0f to listOf(moreSymbols(), punct("。", 1.3f), punct("、", 1.3f),
                punct("?", 1.3f), punct("!", 1.3f), punct("^^", 1.5f), delete(1.8f)),
            0f to listOf(key(KeyAction.Back, "あいう", "前の配列に戻る", 2.2f),
                space(5.5f), enter(2.3f)),
        )))
    }

    val symbols2: KeyboardLayout by lazy {
        KeyboardLayout(LayoutId.SYMBOLS2, 10f, 4, build(listOf(
            0f to texts("[]{}#%^*+="),
            0f to texts("_\\;|<>\"'$€"),
            0f to listOf(firstSymbols(), punct(".", 1.3f), punct(",", 1.3f),
                punct("?", 1.3f), punct("!", 1.3f), punct("•", 1.5f), delete(1.8f)),
            0f to listOf(key(KeyAction.Back, "あいう", "前の配列に戻る", 2.2f),
                space(5.5f), enter(2.3f)),
        )))
    }

    /** 数字・記号の配列の戻るキーに書く文字。行き先（日本語の配列 または 英語の配列）を示す。 */
    fun backLabel(target: LayoutId): String = if (target.isEnglish) "abc" else "あa"

    /**
     * 絵文字の画面の、いちばん下の操作キーの行。[origin] は絵文字の画面を開く前の配列で、左端のキーでそこへ戻る。
     * 空白・削除・確定は、[origin] の配列にあるときと同じ動作をする。
     */
    fun emojiBar(origin: LayoutId): KeyboardLayout = emojiBars.getValue(origin)

    private val emojiBars: Map<LayoutId, KeyboardLayout> by lazy {
        LayoutId.entries.associateWith { origin ->
            val label = when (origin) {
                LayoutId.NUMPAD -> "123"
                LayoutId.SYMBOLS, LayoutId.SYMBOLS2 -> "?123"
                LayoutId.FLICK_SYMBOLS -> "記号"
                else -> backLabel(origin)
            }
            KeyboardLayout(origin, 10f, 1, build(listOf(
                0f to listOf(key(KeyAction.Switch(origin), label, "キーボードに戻る", 1.5f), space(5.5f), delete(1.5f), enter(1.5f)),
            )))
        }
    }

    fun of(id: LayoutId): KeyboardLayout = when (id) {
        LayoutId.ROMAJI -> romaji
        LayoutId.FLICK -> flick
        LayoutId.ENGLISH_FLICK -> englishFlick
        LayoutId.NUMPAD -> numpad
        LayoutId.QWERTY -> qwerty
        LayoutId.SYMBOLS -> symbols
        LayoutId.SYMBOLS2 -> symbols2
        LayoutId.FLICK_SYMBOLS -> flickSymbols
    }
}
