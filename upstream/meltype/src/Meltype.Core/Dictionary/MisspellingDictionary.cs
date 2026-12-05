// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Buffers;
using System.Globalization;
using System.Text;
using Meltype.Libraries.Chars;
using Meltype.Libraries.Lexicon;

namespace Meltype.Dictionary;

/// <summary>読みの中に見つけた書き間違い。Start と Length は読み (カタカナ) の中の位置。</summary>
internal readonly record struct Misspelling(int Start, int Length, string Wrong, string Right);

/// <summary>
/// よくある書き間違い (ブレスレッド → ブレスレット、シュミレーション → シミュレーション) の辞書。「もしかして」に使う。
/// misspellings.txt の 1 行は「誤り[Tab]正しい形」か、「正しい形」だけ。どちらも読み (カタカナ・ひらがな) で書く。
/// 正しい形だけの行 (と、誤りの行の正しい形) は、濁点・半濁点・促音 (ッ)・長音 (ー)・小書き文字だけが違う
/// 綴り (ブレスレッド、ブレースレット) を見つけるのにも使う。偶然の一致を避けるため 5 文字以上の語だけ。
/// </summary>
[System.Diagnostics.CodeAnalysis.SuppressMessage("Naming", "CA1711:Identifiers should not have incorrect suffix", Justification = "日本語入力の辞書を表す既存の公開名。コレクション型を表すものではない。")]
internal sealed class MisspellingDictionary
{
    private const int FuzzyMinimumLength = 5;
    private const int FuzzyMaximumLength = 20;
    private readonly Dictionary<string, string> _wrong = new(StringComparer.Ordinal);
    private readonly HashSet<string> _right = new(StringComparer.Ordinal);
    private readonly Dictionary<string, List<string>> _rightByShape = new(StringComparer.Ordinal);
    private SearchValues<string>? _wrongSearch;
    private bool _wrongSearchDirty = true;
    private int _minShapeLength = int.MaxValue;
    private int _maxShapeLength;

    public int Count => _wrong.Count + _right.Count;

    public static MisspellingDictionary Load(string? userDirectory)
    {
        var dictionary = new MisspellingDictionary();
        dictionary.AddText(Libraries.Lexicon.DictionarySource.ReadEmbedded("misspellings.txt"));
        Config.DataFile.LoadUserText(userDirectory, "misspellings.txt", "ユーザーの書き間違い辞書", dictionary.AddText);
        return dictionary;
    }

    public void AddText(string text)
    {
        foreach (var line in Libraries.Lexicon.DictionarySource.LinesWithoutComments(text))
        {
            var parts = line.Split('\t', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
            if (parts.Length == 1) AddRight(KanaChars.ToKatakana(parts[0]));
            else if (parts.Length >= 2) Add(KanaChars.ToKatakana(parts[0]), KanaChars.ToKatakana(parts[1]));
        }
    }

    public void Add(string wrong, string right)
    {
        if (wrong.Length == 0 || right.Length == 0 || wrong == right) return;
        _wrong[wrong] = right;
        _wrongSearchDirty = true;
        AddRight(right);
    }

    private void AddRight(string right)
    {
        if (right.Length == 0 || !_right.Add(right) || right.Length < FuzzyMinimumLength) return;
        var shape = Shape(right);
        if (!_rightByShape.TryGetValue(shape, out var list))
        {
            _rightByShape[shape] = list = [];
            if (shape.Length < _minShapeLength) _minShapeLength = shape.Length;
            if (shape.Length > _maxShapeLength) _maxShapeLength = shape.Length;
        }
        list.Add(right);
    }

    private SearchValues<string>? GetWrongSearch()
    {
        if (_wrongSearchDirty)
        {
            _wrongSearch = _wrong.Count > 0 ? SearchValues.Create([.. _wrong.Keys], StringComparison.Ordinal) : null;
            _wrongSearchDirty = false;
        }
        return _wrongSearch;
    }

    /// <summary>読み (ひらがな・カタカナ) の中から書き間違いを 1 つ探す。無ければ null。</summary>
    internal Misspelling? Find(string reading)
    {
        var text = KanaChars.ToKatakana(reading);
        var textSpan = text.AsSpan();
        // 1. 辞書に書いてある誤り (長いものを優先)。大半は含まないため SearchValues で一括棄却する。
        if (GetWrongSearch() is { } wrongSearch && textSpan.ContainsAny(wrongSearch))
        {
            Misspelling? best = null;
            foreach (var (wrong, right) in _wrong)
            {
                var index = text.IndexOf(wrong, StringComparison.Ordinal);
                if (index < 0 || best is { } b && b.Length >= wrong.Length) continue;
                // 正しい形の一部として出てきただけ (シミュレーション の中の …) なら誤りではない。
                if (IsInsideRight(text, index, wrong.Length)) continue;
                best = new Misspelling(index, wrong.Length, wrong, right);
            }
            if (best is not null) return best;
        }

        if (_rightByShape.Count == 0 || text.Length < FuzzyMinimumLength - 1) return null;

        // 2. 濁点・促音・長音・小書き文字だけが違う綴り (Span 検索で Substring と Normalize の確保を避ける)
        var rightLookup = _right.GetAlternateLookup<ReadOnlySpan<char>>();
        var shapeLookup = _rightByShape.GetAlternateLookup<ReadOnlySpan<char>>();
        Span<char> shapeBuffer = stackalloc char[FuzzyMaximumLength];
        for (var start = 0; start < text.Length; start++)
        {
            var maxLen = Math.Min(text.Length - start, FuzzyMaximumLength);
            for (var length = maxLen; length >= FuzzyMinimumLength - 1; length--)
            {
                var part = textSpan.Slice(start, length);
                if (rightLookup.Contains(part)) break; // 正しく打てている
                List<string>? candidates;
                if (TryShapeFast(part, shapeBuffer, out var shapeLen))
                {
                    if (shapeLen < _minShapeLength || shapeLen > _maxShapeLength) continue;
                    if (!shapeLookup.TryGetValue(shapeBuffer[..shapeLen], out candidates)) continue;
                }
                else
                {
                    var shaped = Shape(part.ToString());
                    if (!_rightByShape.TryGetValue(shaped, out candidates)) continue;
                }
                var right = candidates[0];
                if (IsInsideRight(text, start, length)) continue;
                return new Misspelling(start, length, text.Substring(start, length), right);
            }
        }
        return null;
    }

    private bool IsInsideRight(string text, int start, int length)
    {
        foreach (var right in _right)
        {
            if (right.Length <= length) continue;
            for (var from = Math.Max(0, start + length - right.Length); from <= start && from + right.Length <= text.Length; from++)
            {
                if (string.CompareOrdinal(text, from, right, 0, right.Length) == 0) return true;
            }
        }
        return false;
    }

    /// <summary>カタカナ・ASCII の範囲に対して Normalize(FormD) なしで <see cref="Shape"/> と同一の形を書き出す。対象外文字があれば false。</summary>
    private static bool TryShapeFast(ReadOnlySpan<char> katakana, Span<char> destination, out int written)
    {
        written = 0;
        for (var i = 0; i < katakana.Length; i++)
        {
            var c = katakana[i];
            if (c is 'ッ' or 'ー' or '\u3099' or '\u309A') continue;
            char mapped;
            if (c is >= '\u30A0' and <= '\u30FF')
            {
                mapped = c switch
                {
                    'ァ' => 'ア',
                    'ィ' => 'イ',
                    'ゥ' => 'ウ',
                    'ェ' => 'エ',
                    'ォ' => 'オ',
                    'ャ' => 'ヤ',
                    'ュ' => 'ユ',
                    'ョ' => 'ヨ',
                    'ヮ' => 'ワ',
                    'ガ' => 'カ',
                    'ギ' => 'キ',
                    'グ' => 'ク',
                    'ゲ' => 'ケ',
                    'ゴ' => 'コ',
                    'ザ' => 'サ',
                    'ジ' => 'シ',
                    'ズ' => 'ス',
                    'ゼ' => 'セ',
                    'ゾ' => 'ソ',
                    'ダ' => 'タ',
                    'ヂ' => 'チ',
                    'ヅ' => 'ツ',
                    'デ' => 'テ',
                    'ド' => 'ト',
                    'バ' or 'パ' => 'ハ',
                    'ビ' or 'ピ' => 'ヒ',
                    'ブ' or 'プ' => 'フ',
                    'ベ' or 'ペ' => 'ヘ',
                    'ボ' or 'ポ' => 'ホ',
                    'ヴ' => 'ウ',
                    'ヷ' => 'ワ',
                    'ヸ' => 'ヰ',
                    'ヹ' => 'ヱ',
                    'ヺ' => 'ヲ',
                    'ヾ' => 'ヽ',
                    _ => c,
                };
            }
            else if (c < 0x80)
            {
                mapped = c;
            }
            else
            {
                return false;
            }
            destination[written++] = mapped;
        }
        return true;
    }

    /// <summary>濁点・半濁点・促音・長音・小書き文字の違いを無視した形 (ブレスレッド と ブレスレット は同じ)。</summary>
    internal static string Shape(string katakana)
    {
        var builder = new StringBuilder(katakana.Length);
        foreach (var c in katakana.Normalize(NormalizationForm.FormD))
        {
            if (c is 'ッ' or 'ー' || CharUnicodeInfo.GetUnicodeCategory(c) == UnicodeCategory.NonSpacingMark) continue;
            builder.Append(c switch
            {
                'ァ' => 'ア',
                'ィ' => 'イ',
                'ゥ' => 'ウ',
                'ェ' => 'エ',
                'ォ' => 'オ',
                'ャ' => 'ヤ',
                'ュ' => 'ユ',
                'ョ' => 'ヨ',
                'ヮ' => 'ワ',
                _ => c,
            });
        }
        return builder.ToString();
    }
}
