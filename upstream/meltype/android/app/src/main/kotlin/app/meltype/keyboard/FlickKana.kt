// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

/** フリックのかなを Core が受け取るローマ字キーに変換する。 */
internal object FlickKana {
    private val rows = listOf(
        "あいうえお" to listOf("a", "i", "u", "e", "o"),
        "かきくけこ" to listOf("ka", "ki", "ku", "ke", "ko"),
        "さしすせそ" to listOf("sa", "shi", "su", "se", "so"),
        "たちつてと" to listOf("ta", "chi", "tsu", "te", "to"),
        "なにぬねの" to listOf("na", "ni", "nu", "ne", "no"),
        "はひふへほ" to listOf("ha", "hi", "fu", "he", "ho"),
        "まみむめも" to listOf("ma", "mi", "mu", "me", "mo"),
        "やゆよ" to listOf("ya", "yu", "yo"),
        "らりるれろ" to listOf("ra", "ri", "ru", "re", "ro"),
        "がぎぐげご" to listOf("ga", "gi", "gu", "ge", "go"),
        "ざじずぜぞ" to listOf("za", "ji", "zu", "ze", "zo"),
        "だぢづでど" to listOf("da", "di", "du", "de", "do"),
        "ばびぶべぼ" to listOf("ba", "bi", "bu", "be", "bo"),
        "ぱぴぷぺぽ" to listOf("pa", "pi", "pu", "pe", "po"),
        "ぁぃぅぇぉ" to listOf("xa", "xi", "xu", "xe", "xo"),
        "ゃゅょっ" to listOf("xya", "xyu", "xyo", "xtsu"),
        "わをんーゔ" to listOf("wa", "wo", "nn", "-", "vu"),
    )
    private val roman = rows.flatMap { (kana, values) -> kana.mapIndexed { i, c -> c.toString() to values[i] } }.toMap()
    private val cycles = listOf("あぁ", "いぃ", "うぅゔ", "えぇ", "おぉ", "やゃ", "ゆゅ", "よょ", "つっづ", "かが", "きぎ", "くぐ", "けげ", "こご", "さざ", "しじ", "すず", "せぜ", "そぞ", "ただ", "ちぢ", "てで", "とど", "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ")
    fun roman(kana: String): String? = roman[kana] ?: kana.takeIf { it in listOf("、", "。", "？", "！", "・", "〜") }
    fun modified(kana: String): String? = cycles.firstOrNull { it.contains(kana) }?.let { cycle ->
        cycle[(cycle.indexOf(kana) + 1) % cycle.length].toString()
    }
}
