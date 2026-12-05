// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using Meltype.Libraries.Chars;
using System.Text;

namespace Meltype.Engine;

/// <summary>
/// Mozc と Zenzai を組み合わせた、全 OS で使う変換エンジン (#1740)。
/// Zenzai が使えればその答えを Mozc の文節に当てはめ、使えなければ Mozc で変換する。Mozc が使えなければ変換しない (かなのまま)。
/// 組み立ては Ime の MeltypeRuntime.CreateConverter。
/// </summary>
internal sealed class HybridConverter(MozcConverter mozc, Func<(ZenzaiConverter? Primary, ZenzaiConverter? Secondary)>? models = null)
    : IKanjiConverter
{
    internal HybridConverter(MozcConverter mozc, Func<ZenzaiConverter?>? primary)
        : this(mozc, () => (primary?.Invoke(), null)) { }

    private ZenzaiConverter? _subscribedZenzai;
    private ZenzaiConverter? _subscribedSecondary;
    private Action? _zenzaiReady;

    /// <summary>Mozc のヘルパーがあるか (起動できるかは使ってみるまで分からない)。</summary>
    public bool MozcInstalled => mozc.IsInstalled;

    public event Action? ResultReady
    {
        add
        {
            mozc.ResultReady += value;
            _zenzaiReady += value;
        }
        remove
        {
            mozc.ResultReady -= value;
            _zenzaiReady -= value;
        }
    }

    /// <summary>Mozc のヘルパーを裏で起動しておく (最初の変換を待たせない)。</summary>
    public void WarmUp()
    {
        if (mozc.IsInstalled) mozc.WarmUp();
    }

    // ZenzaiHolder が Zenzai を作り直すので、今の Zenzai にだけつなぐ
    private void Subscribe(ref ZenzaiConverter? current, ZenzaiConverter? next)
    {
        if (ReferenceEquals(next, current)) return;
        if (current is not null) current.ResultReady -= OnZenzaiReady;
        current = next;
        if (next is not null) next.ResultReady += OnZenzaiReady;
    }

    private void OnZenzaiReady() => _zenzaiReady?.Invoke();

    /// <summary>
    /// Zenzai の答えが、まだ打っていない読みまで補っていれば (にゅうりょ → 入力、せっていをへんこ → 設定を変更)、最後の漢字の並びを打った読みのかなに戻す (issue #1511)。
    /// 漢字は読みの何文字にも当たるので、IsPlausible では分からない。
    /// Mozc の候補で作れる答えは、逆変換の読みが打った読みより長くても正しい (ぶんぴ → 分泌 の逆変換は ぶんぴつ)。
    /// ヘルパーが答えるまで待つので、Zenzai のワーカーから呼ぶ (MeltypeRuntime が ZenzaiConverter の refine に渡す)。
    /// </summary>
    internal static string DropUntypedReading(MozcConverter mozc, string hiragana, string answer)
    {
        // かなが読みと合わない答えは、Choose が使わずに Mozc に任せる
        if (!ZenzaiConverter.IsPlausible(hiragana, answer) || IsBuiltFromMozcCandidatesNow(mozc, hiragana, answer) != false || Reading(mozc, answer) is not { } reading
            || reading.Length <= hiragana.Length || !reading.StartsWith(hiragana, StringComparison.Ordinal)) return answer;
        var head = answer[..(answer.AsSpan().LastIndexOfAnyInRange('ぁ', 'ヿ') + 1)];
        return Reading(mozc, head) is { } typed && hiragana.StartsWith(typed, StringComparison.Ordinal) ? head + hiragana[typed.Length..] : hiragana;
    }

    /// <summary>
    /// 設定で Zenzai が使えるとき、その変換結果 (読み全体で 1 つの文節)。使えない・変換できなければ null (Mozc で変換する)。
    /// Zenzai の失敗 (作れない・答えない・壊れた答え) は例外にならない。続けて失敗した Zenzai は自分で諦め (GaveUp)、持ち主 (ZenzaiHolder) が止めて作り直す。
    /// </summary>
    private static List<ConversionClause>? NeuralAnswer(ZenzaiConverter? model, ConversionRequest request) =>
        model is { IsAvailable: true } ? model.Convert(request)?.Select(c => c with { Zenzai = true }).ToList() : null;

    /// <summary>
    /// Zenzai の答え (answer) を、Mozc の文節ごとの候補を 1 つずつ選んでつなげて作れるか (前の文脈なし)。Mozc が答えなかったら null。
    /// ヘルパーが答えるまで待つので、入力スレッドでは呼ばない (Ime の MeltypeRuntime.ForgetZenzaiHallucinations が裏のスレッドで呼ぶ)。
    /// </summary>
    public bool? IsBuiltFromMozcCandidatesNow(string hiragana, string answer) => IsBuiltFromMozcCandidatesNow(mozc, hiragana, answer);

    private static bool? IsBuiltFromMozcCandidatesNow(MozcConverter mozc, string hiragana, string answer) =>
        mozc.ConvertWithCandidatesNow(hiragana) is { } fromMozc ? Align(fromMozc, answer) is not null : null;

    /// <summary>
    /// Zenzai が使えれば Zenzai の結果。Mozc の結果と同じ文字列なら、そちらの文節の区切りを使う
    /// (Zenzai の結果は読み全体で 1 つの文節で、区切りを動かせないため)。
    /// 違う文字列でも、Mozc の文節ごとの候補を 1 つずつ選んでつなげると作れるなら、Mozc の文節の区切りで返す (Align)。
    /// 1 つの文節のままだと、文節ごとに候補を選び直せず、前に選び直して覚えた変換 (文節の読みごと) も効かない。
    /// Mozc の候補で作れない答えは、かなと記号が読みと合うときだけ使う (<see cref="ZenzaiConverter.IsPlausible"/>・<see cref="ZenzaiConverter.KeepsSymbols"/>)。
    /// 壊れた答え (はーどうぇ → ハードウェアウェア) は使わず、表記が読みと違う語 (きずく → 気づく、あんはさうぇい → アン・ハサウェイ) は Mozc の候補にあれば使う。
    /// Mozc がユーザー辞書の語を含む候補にした文節 (しのが → 紫乃が、とった → 撮った) は、Zenzai の答えで置き換えない (Mozc のコストで選んだ登録語を優先する)。
    /// その文節を Mozc の答えのままにして Zenzai の答えを作れなければ、Mozc の結果を使う。
    /// request.Zenzai が false なら Mozc だけで変換する。
    /// </summary>
    public IReadOnlyList<ConversionClause>? Convert(ConversionRequest request)
    {
        var (primary, secondary) = request.Zenzai && models is not null ? models() : (null, null);
        if (request.Zenzai)
        {
            Subscribe(ref _subscribedZenzai, primary);
            Subscribe(ref _subscribedSecondary, secondary);
        }
        var noWait = request with { Deadline = 0 };
        // ２つのモデルに先に依頼し、追加モデルの回答で入力を遅らせない。
        if (secondary is not null)
        {
            _ = NeuralAnswer(primary, noWait);
            _ = NeuralAnswer(secondary, noWait);
        }
        var fromMozc = mozc.ConvertWithCandidates(request);
        var first = NeuralAnswer(primary, request);
        var second = NeuralAnswer(secondary, noWait);
        return RankAnswers(request.Hiragana, fromMozc, first, second);
    }

    internal static IReadOnlyList<ConversionClause>? RankAnswers(string hiragana,
        IReadOnlyList<(ConversionClause Clause, IReadOnlyList<string> Candidates)>? fromMozc,
        IReadOnlyList<ConversionClause>? primary, IReadOnlyList<ConversionClause>? secondary)
    {
        // 先着順ではなく、Mozc が同じ読みで出した候補から文全体を組み立てられる方を優先する。
        // 根拠が同じなら主モデルを維持する。追加モデルが未着でも待たない。
        var first = Choose(hiragana, fromMozc, primary, out var primaryAligned);
        if (secondary is not { Count: > 0 }) return first;
        var second = Choose(hiragana, fromMozc, secondary, out var secondaryAligned);
        // かなを打ったまま返しただけの答えは、Mozc にもあっても変換した答えを押しのけない。
        var preferSecondary = secondaryAligned && !primaryAligned && secondary[0].Text != hiragana;
        return preferSecondary ? AddAlternative(second, first) : AddAlternative(first, second);
    }

    internal static IReadOnlyList<ConversionClause>? AddAlternative(IReadOnlyList<ConversionClause>? preferred, IReadOnlyList<ConversionClause>? extra)
    {
        if (preferred is null) return extra;
        if (extra is null || !preferred.Select(c => c.Reading).SequenceEqual(extra.Select(c => c.Reading))) return preferred;
        return preferred.Select((clause, index) => extra[index] is { Zenzai: true } added && added.Text != clause.Text && clause.Candidates?.Contains(added.Text) != true
            ? clause with { Candidates = [.. clause.Candidates ?? [], added.Text] }
            : clause).ToArray();
    }

    /// <summary><see cref="Convert"/> の、Zenzai の答え z と Mozc の結果 fromMozc から使う結果を選ぶところ。</summary>
    internal static IReadOnlyList<ConversionClause>? Choose(string hiragana, IReadOnlyList<(ConversionClause Clause, IReadOnlyList<string> Candidates)>? fromMozc,
        IReadOnlyList<ConversionClause> z) => Choose(hiragana, fromMozc, z, out _);

    private static IReadOnlyList<ConversionClause>? Choose(string hiragana,
        IReadOnlyList<(ConversionClause Clause, IReadOnlyList<string> Candidates)>? fromMozc,
        IReadOnlyList<ConversionClause>? z, out bool aligned)
    {
        aligned = false;
        var other = fromMozc?.Select(s => s.Clause with { Candidates = s.Candidates }).ToList();
        if (z is not { Count: > 0 }) return other;
        // 明示的に打った数字を補正で置き換えない。全角数字は同じ数字として扱う。
        // Mozkey の数字表記を守る方針を参考に、読みと結果の数字列を比較する。
        var typedNumbers = Numbers(hiragana);
        if (typedNumbers.Count > 0 && !typedNumbers.SequenceEqual(Numbers(z[0].Text))) return other;
        // Mozkey の表記保護と同様、明示した技術記号は Mozc 候補への整列で消えたり変わったりしても採用しない。
        // 句読点は通常変換で表記が変わるため、ここでは URL・タグ・割合・式に使う記号に限る。
        var typedMarks = TechnicalMarks(hiragana);
        if (typedMarks.Length > 0 && typedMarks != TechnicalMarks(z[0].Text)) return other;
        // Zenzai の答えと同じなら、その文節も Zenzai の答えとして印を付ける
        if (other is not null && string.Concat(other.Select(c => c.Text)) == z[0].Text)
        {
            aligned = true;
            return other.Select(c => c with { Zenzai = true }).ToList();
        }
        // 候補は、この変換で文節と一緒に受け取ったものを使う (ヘルパーには聞き直さない)。
        // 文節の読みは Mozc が返したまま (全角の（ を ( にするなど、読み全体と少し違うことがある。Mozc だけで変換するときと同じ)
        if (fromMozc is not null)
        {
            var hasUserWords = fromMozc.Any(s => s.Clause.UserWord);
            var allowed = hasUserWords
                ? fromMozc.Select(s => s.Clause.UserWord ? (s.Clause, (IReadOnlyList<string>)[s.Clause.Text]) : s).ToList()
                : fromMozc;
            if (Align(allowed, z[0].Text) is { } matches)
            {
                aligned = true;
                // 検査には登録語だけを使った文節でも、手動で選べる候補は Mozc の一覧を返す。
                return matches.Select((c, i) => c with { Zenzai = true, Candidates = fromMozc[i].Candidates }).ToList();
            }
            if (hasUserWords) return other;
        }
        return ZenzaiConverter.KeepsSymbols(hiragana, z[0].Text) && ZenzaiConverter.IsPlausible(hiragana, z[0].Text) ? z : other;
    }

    private static List<string> Numbers(string value)
    {
        var result = new List<string>();
        var number = new StringBuilder();
        foreach (var c in value.Normalize(NormalizationForm.FormKC))
        {
            if (char.IsAsciiDigit(c)) number.Append(c);
            else if (number.Length > 0) { result.Add(number.ToString()); number.Clear(); }
        }
        if (number.Length > 0) result.Add(number.ToString());
        return result;
    }

    private static string TechnicalMarks(string value) =>
        new(value.Normalize(NormalizationForm.FormKC).Where(c => c is '#' or '@' or '%' or '/' or '\\' or '+').ToArray());

    /// <summary>
    /// text を、文節ごとに候補を 1 つずつ選んでつなげて作れるなら、文節の区切りはそのままで、選んだ候補を文字列にした文節の並び。
    /// 作れなければ null。候補は順位の高い方から試す (同じ text を作れる選び方が複数あるとき、変換エンジンの順位に近い方)。
    /// 変換エンジンは読みの中の半角の英数字を全角にする (15にち → １５日) ので、文節の読みに半角の英数字があれば、
    /// 候補と text のその部分を半角にそろえてから比べる (TextChars.NormalizeHalfWidth と同じ。返す文字列も半角)。
    /// 助詞だけの文節 (に・で など) は、かなの候補しか選ばない。CompositionController は助詞だけの文節をかなに戻すので、
    /// ほかの候補で作ると Zenzai の結果と違ってしまう (にもつを|に|かいに の に を 2 にすると、荷物をに階に になる)。
    /// </summary>
    internal static IReadOnlyList<ConversionClause>? Align(IReadOnlyList<(ConversionClause Clause, IReadOnlyList<string> Candidates)> clauses, string text)
    {
        var lists = clauses.Select(c => JapaneseParticles.IsParticle(c.Clause.Reading)
            ? [c.Clause.Reading]
            : (c.Candidates.Contains(c.Clause.Text) ? c.Candidates : [c.Clause.Text, .. c.Candidates])
                .Select(candidate => TextChars.NormalizeHalfWidth(candidate, c.Clause.Reading)).ToList()).ToList();
        var chosen = new string[clauses.Count];
        var dead = new HashSet<(int Clause, int Position)>();
        return Fill(0, 0) ? clauses.Select((c, i) => new ConversionClause(c.Clause.Reading, chosen[i]) { Candidates = c.Candidates }).ToList() : null;

        // clause 番目から後ろの文節で、text の position 文字目から後ろを作れるか (作れなかった組は覚えて、もう試さない)
        bool Fill(int clause, int position)
        {
            if (clause == clauses.Count) return position == text.Length;
            if (dead.Contains((clause, position))) return false;
            foreach (var candidate in lists[clause])
            {
                if (candidate.Length == 0 || position + candidate.Length > text.Length) continue;
                var reading = clauses[clause].Clause.Reading;
                var matches = reading.Any(char.IsAsciiLetterOrDigit)
                    ? TextChars.NormalizeHalfWidth(text.Substring(position, candidate.Length), reading) == candidate
                    : text.AsSpan(position, candidate.Length).SequenceEqual(candidate);
                if (!matches) continue;
                if (!Fill(clause + 1, position + candidate.Length)) continue;
                chosen[clause] = candidate;
                return true;
            }
            dead.Add((clause, position));
            return false;
        }
    }

    /// <summary>Mozc のユーザー辞書を words で入れ替える (<see cref="MozcConverter.SetUserDictionary"/>)。</summary>
    public bool SetUserDictionary(IReadOnlyList<(string Reading, string Word, string Pos)> words) => mozc.SetUserDictionary(words);

    /// <summary>読みの候補の一覧 (Mozc。deadline まで待つ)。</summary>
    public IReadOnlyList<string> Candidates(string reading, long deadline) => mozc.Candidates(reading, deadline);

    /// <summary>文字列 (漢字かな混じり) の読み。かなだけならそのまま (カタカナはひらがなに)。再変換とユーザー辞書の登録で使う。分からなければ null。</summary>
    public string? Reading(string text) => Reading(mozc, text);

    private static string? Reading(MozcConverter mozc, string text) =>
        text.All(c => KanaChars.IsHiraganaOrLongMark(c) || KanaChars.IsKatakana(c)) ? KanaChars.ToHiragana(text) : mozc.Reading(text);
}
