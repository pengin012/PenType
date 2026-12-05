// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using Meltype.Libraries.Chars;
using Meltype.Libraries.Lexicon;

namespace Meltype.Dictionary;

/// <summary>
/// 候補の日本語の意味 (dictionaries/meanings.txt。ウィクショナリー日本語版から作った表、CC BY-SA 4.0)。
/// 変換中に候補で止まったとき、その意味を出す (箸 → 食物を…二本一組で用いられる棒)。
/// </summary>
[System.Diagnostics.CodeAnalysis.SuppressMessage("Naming", "CA1711:Identifiers should not have incorrect suffix", Justification = "日本語入力の辞書を表す既存の公開名。コレクション型を表すものではない。")]
internal sealed class MeaningDictionary
{
    private readonly record struct Index(Libraries.Lexicon.PackedLines Lines, Libraries.Lexicon.HashIndex<int> Stems);

    // 組み込みの meanings.txt は候補の意味を表示する初回まで遅延ロードし、プロセス内で共有する。
    private static readonly Lazy<Index> EmbeddedIndex = new(() => BuildIndex(Libraries.Lexicon.PackedLines.FromText(Libraries.Lexicon.DictionarySource.ReadEmbedded("meanings.txt"))));

    // 書き方 [TAB] 読みの印 [TAB] 意味 と、活用する語の語幹索引 (持つ → 持、美しい → 美し)
    private readonly Lazy<Index> _index;

    /// <summary>一度に出す意味の数。</summary>
    private const int MaxSenses = 2;

    private MeaningDictionary(Lazy<Index> index) => _index = index;

    private static Index BuildIndex(Libraries.Lexicon.PackedLines lines)
    {
        var words = new List<int>();
        for (var k = 0; k < lines.LineCount; k += lines.GroupAt(k).Count)
        {
            // 動詞 (う段で終わる)・い形容詞 (い で終わる) は語幹でも引けるようにする。語幹に漢字が入るものだけ。
            var word = lines.Key(k);
            if (word.Length >= 2 && "うくぐすつぬぶむるい".Contains(word[^1]) && HasKanji(word[..^1])) words.Add(k);
        }
        // 本文で先に書いてある語から入れ、同じ語幹の語は後から入れない
        words.Sort((a, b) => lines.Position(a).CompareTo(lines.Position(b)));
        var stems = new Libraries.Lexicon.HashIndex<int>(words.Count);
        foreach (var k in words)
        {
            var stem = Stem(lines, k);
            if (FindStem(lines, stems, stem).Count == 0) stems.Add(Libraries.Lexicon.HashIndex.Of(stem), k + 1);
        }
        return new(lines, stems);
    }

    private static bool HasKanji(ReadOnlySpan<char> text)
    {
        foreach (var c in text) if (KanaChars.IsKanji(c)) return true;
        return false;
    }

    private static ReadOnlySpan<char> Stem(Libraries.Lexicon.PackedLines lines, int line) => lines.Key(line)[..^1];

    public int Count => _index.Value.Lines.Count;

    public static MeaningDictionary Load() => new(EmbeddedIndex);

    public static MeaningDictionary Parse(string text) => new(new Lazy<Index>(BuildIndex(Libraries.Lexicon.PackedLines.FromText(text))));

    /// <summary>語幹が stem の語の行の範囲。無ければ数が 0。</summary>
    private static (int First, int Count) FindStem(Libraries.Lexicon.PackedLines lines, Libraries.Lexicon.HashIndex<int> stems, ReadOnlySpan<char> stem)
    {
        foreach (var k in stems.Candidates(Libraries.Lexicon.HashIndex.Of(stem)))
        {
            if (Stem(lines, k - 1).SequenceEqual(stem)) return lines.GroupAt(k - 1);
        }
        return default;
    }

    /// <summary>
    /// 候補 (text) の意味。reading はその文節の読み (橋 を はし と読んだのか きょう と読んだのかで意味を選ぶ)。
    /// 候補の先頭から一番長く一致する語を引き、残りはひらがな (助詞・送り仮名) だけのときに返す。無ければ null。
    /// </summary>
    public string? Lookup(string text, string? reading)
    {
        var minLength = text.Length;
        while (minLength > 0 && !KanaChars.IsKanjiOrKatakana(text[minLength - 1])) minLength--;
        if (minLength == 0) return null;
        var (lines, stems) = _index.Value;
        for (var length = Math.Min(lines.MaxKeyLength, text.Length); length >= minLength; length--)
        {
            var head = text.AsSpan(0, length);
            var (first, count) = lines.Find(head);
            if (count == 0)
            {
                // 辞書の語の形でなければ、活用する語の語幹として引く (持って の 持 → 持つ)
                (first, count) = FindStem(lines, stems, head);
            }
            if (count == 0) continue;
            Span<int> senses = stackalloc int[MaxSenses];
            return Format(lines, senses[..Choose(lines, first, count, reading, senses)]);
        }
        return null;
    }

    /// <summary>
    /// 読みが合う印付きの意味、印なしの意味の順に、senses が埋まるまで行を選ぶ。どちらも無ければ本文の順に選ぶ。選んだ数を返す。
    /// </summary>
    private static int Choose(Libraries.Lexicon.PackedLines lines, int first, int count, string? reading, Span<int> senses)
    {
        var n = 0;
        if (reading is not null)
        {
            for (var k = first; k < first + count && n < senses.Length; k++)
            {
                var mark = lines.Field(k, 1);
                if (!mark.IsEmpty && reading.AsSpan().StartsWith(mark, StringComparison.Ordinal)) senses[n++] = k;
            }
        }
        for (var k = first; k < first + count && n < senses.Length; k++)
        {
            if (lines.Field(k, 1).IsEmpty) senses[n++] = k;
        }
        if (n == 0)
        {
            for (var k = first; k < first + count && n < senses.Length; k++) senses[n++] = k;
        }
        return n;
    }

    private static string Format(Libraries.Lexicon.PackedLines lines, ReadOnlySpan<int> senses)
    {
        if (senses.Length == 1) return lines.Field(senses[0], 2).ToString();
        var text = new System.Text.StringBuilder();
        for (var i = 0; i < senses.Length; i++)
        {
            if (i > 0) text.Append('\n');
            text.Append((char)('①' + i)).Append(' ').Append(lines.Field(senses[i], 2));
        }
        return text.ToString();
    }
}
