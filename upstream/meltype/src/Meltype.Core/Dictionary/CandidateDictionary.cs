// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

namespace Meltype.Dictionary;

/// <summary>
/// 変換候補の補助辞書 (読み → 候補)。変換エンジンの候補に無い同音異義語 (はし → 橋/箸/端、とうてん → 当店/読点) を足す。
/// 形式は 1 行に「読み 候補 候補 …」。# 以降はコメント。
/// 組み込みの dictionaries/candidates.txt と %LOCALAPPDATA%\Meltype\dictionaries\candidates.txt を読む。
/// </summary>
[System.Diagnostics.CodeAnalysis.SuppressMessage("Naming", "CA1711:Identifiers should not have incorrect suffix", Justification = "日本語入力の辞書を表す既存の公開名。コレクション型を表すものではない。")]
internal sealed class CandidateDictionary
{
    private readonly Dictionary<string, string[]> _entries = new(StringComparer.Ordinal);

    // 絵文字・顔文字 (emoji.txt・emoji-cldr.txt)。変換の候補では最後にまとめて出すので、ほかの候補と分けて持つ。
    private readonly Dictionary<string, string[]> _emoji = new(StringComparer.Ordinal);

    // 分野の辞書 (dictionaries/domain-*.txt。医療・駅名・人名など)。ふだん使わない人には誤った候補になりうるので、
    // ほかの候補と分けて持ち、ひらがな・カタカナの後ろに並べる (#1650)。
    private readonly Dictionary<string, string[]> _domain = new(StringComparer.Ordinal);

    // 英単語のカタカナ表記 (dictionaries/katakana-spellings.txt。export → エクスポート)。英単語で引くので、読みで引くほかの候補と分けて持つ。
    private readonly Dictionary<string, string[]> _katakana = new(StringComparer.Ordinal);

    // 組み込みの domain-*.txt (数万語) と katakana-spellings.txt は変換時にしか使わないため、起動時には読まずに裏で読み込み、プロセス内で共有する。
    // 入力のスレッドは読み込みを待たない。読み終わる前の検索では、組み込みの分野の候補・カタカナ表記を出さない (WarmUpEmbedded)。
    private static readonly Lazy<Dictionary<string, string[]>> EmbeddedDomain = new(LoadEmbeddedDomain);
    private static readonly Lazy<Dictionary<string, string[]>> EmbeddedKatakana = new(LoadEmbeddedKatakana);
    private readonly bool _useEmbeddedDeferred;

    public CandidateDictionary() : this(useEmbeddedDeferred: false)
    {
    }

    private CandidateDictionary(bool useEmbeddedDeferred) => _useEmbeddedDeferred = useEmbeddedDeferred;

    public int Count => _entries.Count + _emoji.Keys.Count(k => !_entries.ContainsKey(k));

    public static CandidateDictionary Load(string? userDirectory)
    {
        var dictionary = new CandidateDictionary(useEmbeddedDeferred: true);
        dictionary.AddText(Libraries.Lexicon.DictionarySource.ReadEmbedded("candidates.txt"));
        dictionary.AddTabText(Libraries.Lexicon.DictionarySource.ReadEmbedded("emoji.txt"));
        // Unicode CLDR の日本語の名前・キーワードから作った絵文字 (手で書いた emoji.txt の後に並ぶ)
        dictionary.AddTabText(Libraries.Lexicon.DictionarySource.ReadEmbedded("emoji-cldr.txt"));
        // 英字で書く語 (リナックス → Linux)。JMdict から作ったもの
        dictionary.AddText(Libraries.Lexicon.DictionarySource.ReadEmbedded("loanwords.txt"));
        // JMdict に無い社名・サービス名 (しゃおみ → Xiaomi)。手で書いたもの
        dictionary.AddText(Libraries.Lexicon.DictionarySource.ReadEmbedded("brands.txt"));
        Config.DataFile.LoadUserText(userDirectory, "emoji.txt", "ユーザーの絵文字辞書", dictionary.AddTabText);
        Config.DataFile.LoadUserText(userDirectory, "candidates.txt", "ユーザーの候補辞書", dictionary.AddText);
        WarmUpEmbedded();
        return dictionary;
    }

    private static Task? _warmUp;

    /// <summary>組み込みの分野の辞書とカタカナ表記を裏で読み込む (何度呼んでも 1 回だけ)。終わるまで待つときは戻り値を待つ。</summary>
    internal static Task WarmUpEmbedded()
    {
        if (Volatile.Read(ref _warmUp) is { } running) return running;
        var task = new Task(() =>
        {
            _ = EmbeddedDomain.Value;
            _ = EmbeddedKatakana.Value;
        }, TaskCreationOptions.LongRunning);
        if (Interlocked.CompareExchange(ref _warmUp, task, null) is { } other) return other;
        task.Start();
        return task;
    }

    private static Dictionary<string, string[]> LoadEmbeddedKatakana()
    {
        var katakana = new Dictionary<string, string[]>(StringComparer.Ordinal);
        foreach (var line in Libraries.Lexicon.DictionarySource.LinesWithoutComments(Libraries.Lexicon.DictionarySource.ReadEmbedded("katakana-spellings.txt")))
        {
            var parts = line.Split(' ', StringSplitOptions.RemoveEmptyEntries);
            if (parts.Length >= 2) AddParts(katakana, parts[0], parts, 1);
        }
        return katakana;
    }

    private static Dictionary<string, string[]> LoadEmbeddedDomain()
    {
        var domain = new Dictionary<string, string[]>(StringComparer.Ordinal);
        foreach (var name in Libraries.Lexicon.DictionarySource.EmbeddedNames("domain-"))
            AddDomainTextTo(domain, Libraries.Lexicon.DictionarySource.ReadEmbedded(name));
        return domain;
    }

    public void AddText(string text)
    {
        foreach (var line in Libraries.Lexicon.DictionarySource.LinesWithoutComments(text))
        {
            var parts = line.Split([' ', '\t', '\r', '　'], StringSplitOptions.RemoveEmptyEntries);
            if (parts.Length < 2) continue;
            AddParts(_entries, parts[0], parts, 1);
        }
    }

    /// <summary>
    /// 絵文字・顔文字の辞書 (emoji.txt)。顔文字には空白や # が入るので、区切りはタブだけ、コメントは行頭の # だけ。
    /// </summary>
    public void AddTabText(string text)
    {
        foreach (var rawLine in text.Split('\n'))
        {
            var line = rawLine.TrimEnd('\r');
            if (line.TrimStart().StartsWith('#')) continue;
            var parts = line.Split('\t', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
            if (parts.Length < 2) continue;
            AddParts(_emoji, parts[0], parts, 1);
        }
    }

    /// <summary>分野の辞書 (domain-*.txt)。形式は「読み<Tab>表記<Tab>表記 …」、行頭が # の行はコメント。</summary>
    public void AddDomainText(string text) => AddDomainTextTo(_domain, text);

    private static void AddDomainTextTo(Dictionary<string, string[]> target, string text)
    {
        var span = text.AsSpan();
        var pos = 0;
        var scratch = new List<string>(4);
        while (pos <= span.Length)
        {
            var nl = span[pos..].IndexOf('\n');
            var line = nl >= 0 ? span.Slice(pos, nl) : span[pos..];
            pos = nl >= 0 ? pos + nl + 1 : span.Length + 1;
            line = line.TrimEnd('\r');
            if (line.IsEmpty || line[0] == '#') continue;

            // タブ区切りの空トークンを飛ばして読み + 候補を取り出す (Split('\t', RemoveEmptyEntries) と同じ)
            scratch.Clear();
            string? reading = null;
            var p = 0;
            while (p < line.Length)
            {
                while (p < line.Length && line[p] == '\t') p++;
                if (p >= line.Length) break;
                var next = line[p..].IndexOf('\t');
                var token = next >= 0 ? line.Slice(p, next) : line[p..];
                p = next >= 0 ? p + next + 1 : line.Length;
                if (reading is null) reading = token.ToString();
                else scratch.Add(token.ToString());
            }
            if (reading is null || scratch.Count == 0) continue;
            AddList(target, reading, scratch);
        }
    }

    private static void AddList(Dictionary<string, string[]> entries, string reading, List<string> words)
    {
        if (!entries.TryGetValue(reading, out var existing))
        {
            if (words.Count == 1)
            {
                entries[reading] = [words[0]];
                return;
            }
            var unique = new List<string>(words.Count);
            for (var i = 0; i < words.Count; i++)
                if (!ContainsOrdinal(unique, words[i])) unique.Add(words[i]);
            entries[reading] = unique.ToArray();
            return;
        }
        var merged = new List<string>(existing.Length + words.Count);
        merged.AddRange(existing);
        var added = false;
        for (var i = 0; i < words.Count; i++)
        {
            if (!ContainsOrdinal(merged, words[i]))
            {
                merged.Add(words[i]);
                added = true;
            }
        }
        if (added) entries[reading] = merged.ToArray();
    }

    /// <summary>
    /// 読みそのものが辞書 (絵文字を含む) にあるか (先頭一致ではなく)。読み全体を 1 つの文節にまとめるのに使う。
    /// 分野の辞書は含めない。読みが多いので、ふだんの文 (えかく → 絵|描く) が駅名 (永覚) に合わさって 1 つの文節になってしまう。
    /// </summary>
    public bool Contains(string reading) => _entries.ContainsKey(reading) || _emoji.ContainsKey(reading);

    public void Add(string reading, IEnumerable<string> words) => Add(_entries, reading, words);

    private static void Add(Dictionary<string, string[]> entries, string reading, IEnumerable<string> words)
    {
        var existing = entries.GetValueOrDefault(reading) ?? [];
        entries[reading] = existing.Concat(words).Distinct(StringComparer.Ordinal).ToArray();
    }

    /// <summary>1 行分の分割済み候補を登録する。新規キーが大半なため LINQ と HashSet の確保を避ける。</summary>
    private static void AddParts(Dictionary<string, string[]> entries, string reading, string[] parts, int start)
    {
        var count = parts.Length - start;
        if (!entries.TryGetValue(reading, out var existing))
        {
            if (count == 1)
            {
                entries[reading] = [parts[start]];
                return;
            }
            var list = new List<string>(count);
            for (var i = start; i < parts.Length; i++)
            {
                if (!ContainsOrdinal(list, parts[i])) list.Add(parts[i]);
            }
            entries[reading] = list.ToArray();
            return;
        }
        var merged = new List<string>(existing.Length + count);
        merged.AddRange(existing);
        var added = false;
        for (var i = start; i < parts.Length; i++)
        {
            if (!ContainsOrdinal(merged, parts[i]))
            {
                merged.Add(parts[i]);
                added = true;
            }
        }
        if (added) entries[reading] = merged.ToArray();
    }

    private static bool ContainsOrdinal(List<string> list, string value)
    {
        for (var i = 0; i < list.Count; i++)
            if (string.Equals(list[i], value, StringComparison.Ordinal)) return true;
        return false;
    }

    /// <summary>
    /// 文節の読みに対する候補。文節は助詞などを含む (はしを) ので、辞書にある最長の先頭部分を置き換え、
    /// 残りはかなのまま付ける (箸を / 端を)。
    /// </summary>
    // 語の後ろに付いていてよい助詞・「だ」など
    private static readonly HashSet<string> Endings =
        ["", "を", "が", "は", "に", "で", "と", "も", "へ", "の", "や", "な", "だ", "です", "から", "まで", "より", "って", "とか", "さ", "ね", "よ"];

    /// <summary>候補 (同音異義語などの後ろに絵文字・顔文字)。</summary>
    public IReadOnlyList<string> Lookup(string reading) =>
        LookupWords(reading).Concat(LookupEmoji(reading)).Distinct().ToList();

    /// <summary>絵文字・顔文字以外の候補 (同音異義語・英字で書く語・社名)。</summary>
    public IReadOnlyList<string> LookupWords(string reading) => Lookup(_entries, reading);

    /// <summary>分野の辞書の候補 (病名・駅名・人名など)。</summary>
    public IReadOnlyList<string> LookupDomain(string reading)
    {
        // 組み込みの分野の辞書を裏で読み込んでいる間は待たずに、ユーザーの分野の辞書だけで返す
        if (!_useEmbeddedDeferred || !EmbeddedDomain.IsValueCreated) return Lookup(_domain, reading);
        if (_domain.Count == 0) return Lookup(EmbeddedDomain.Value, reading);
        var embedded = Lookup(EmbeddedDomain.Value, reading);
        var extra = Lookup(_domain, reading);
        if (embedded.Count == 0) return extra;
        if (extra.Count == 0) return embedded;
        foreach (var word in extra)
            if (!ContainsOrdinal(embedded, word)) embedded.Add(word);
        return embedded;
    }

    /// <summary>英単語 (小文字) のカタカナ表記 (export → エクスポート)。無ければ空。</summary>
    public IReadOnlyList<string> KatakanaSpellings(string word)
    {
        if (_useEmbeddedDeferred && _katakana.Count == 0)
            return EmbeddedKatakana.IsValueCreated ? EmbeddedKatakana.Value.GetValueOrDefault(word) ?? [] : [];
        return _katakana.GetValueOrDefault(word) ?? [];
    }

    /// <summary>絵文字・顔文字の候補 (手で書いた emoji.txt の順 → CLDR の順)。</summary>
    public IReadOnlyList<string> LookupEmoji(string reading) => Lookup(_emoji, reading);

    private static List<string> Lookup(Dictionary<string, string[]> entries, string reading)
    {
        var endingLookup = Endings.GetAlternateLookup<ReadOnlySpan<char>>();
        var entryLookup = entries.GetAlternateLookup<ReadOnlySpan<char>>();
        var span = reading.AsSpan();
        for (var length = reading.Length; length >= 1; length--)
        {
            // 1 文字の読み (い → 位 胃 …) は、その読みだけの文節のときだけ (いきを → 位きを にしない)。
            if (length == 1 && reading.Length > 1) break;
            // 残りが助詞など (はし|を) のときだけ。語の途中 (ふく|ざつな → 服ざつな) では使わない。
            var restSpan = span[length..];
            if (!endingLookup.Contains(restSpan)) continue;
            if (entryLookup.TryGetValue(span[..length], out var words))
            {
                if (restSpan.IsEmpty) return [.. words];
                var rest = reading[length..];
                var result = new List<string>(words.Length);
                foreach (var w in words) result.Add(w + rest);
                return result;
            }
        }
        return [];
    }
}
