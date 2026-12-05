// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using Meltype.Input;

namespace Meltype.Composition;

internal static class FlickKanaVariant
{
    // 各段は元のかな、濁点、半濁点、小書きの順。該当しない面は空白にする。
    private static readonly string[] Rows =
    [
        "あ  ぁ", "い  ぃ", "うゔ ぅ", "え  ぇ", "お  ぉ", "や  ゃ", "ゆ  ゅ", "よ  ょ", "わ  ゎ",
        "かが", "きぎ", "くぐ", "けげ", "こご", "さざ", "しじ", "すず", "せぜ", "そぞ",
        "ただ", "ちぢ", "つづ っ", "てで", "とど", "はばぱ", "ひびぴ", "ふぶぷ", "へべぺ", "ほぼぽ",
    ];

    internal static char? Of(char kana, KanaKeyAction action)
    {
        var row = Array.Find(Rows, row => row.Contains(kana));
        if (row is null) return null;
        int index = action switch
        {
            KanaKeyAction.Voiced => 1,
            KanaKeyAction.SemiVoiced => 2,
            KanaKeyAction.Small => 3,
            _ => 0,
        };
        if (action != KanaKeyAction.Cycle)
            return index < row.Length && row[index] != ' ' ? row[index] : null;
        // 小書きの「っ」を1タップで出す。明示的な濁点フリックは表の濁点列を使う。
        if (row[0] == 'つ')
            return kana switch { 'つ' => 'っ', 'っ' => 'づ', _ => 'つ' };
        index = row.IndexOf(kana);
        do { index = (index + 1) % row.Length; } while (row[index] == ' ');
        return row[index];
    }
}
