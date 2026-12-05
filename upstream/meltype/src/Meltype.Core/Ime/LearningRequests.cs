// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Text.Json;
using Meltype.Config;

namespace Meltype.Ime;

/// <summary>学習データへの 1 つの頼み。Op は list・forget・clear。forget は Reading を使う。clear は選び直した変換だけをすべて消す。</summary>
internal sealed record LearningRequest(string Op, string? Reading = null);

/// <summary>学習した変換の 1 件。Active は今有効になっているか (2 回目を待っている語は false)。</summary>
internal sealed record LearnedConversion(string Reading, string Text, DateTime Used, bool Active);

/// <summary>頼みの後の学習した変換 (新しく使ったものから) と、できなかった理由 (できたら null)。</summary>
internal sealed record LearningResponse(IReadOnlyList<LearnedConversion>? Entries, string? Error);

/// <summary>
/// 画面を別の言語で描く OS (Android の設定画面の Tuner。Core.CApi の meltype_learning) から、学習した変換の
/// 一覧・忘れる・すべて消すを頼む。読み書きは <see cref="LearningData"/> がするので、どの OS でも同じ形式・同じ理由になる。
/// </summary>
public static class LearningRequests
{
    /// <summary>JSON の頼み (<see cref="LearningRequest"/>) を受けて、JSON の答え (<see cref="LearningResponse"/>) を返す。</summary>
    public static string Handle(string dataDirectory, string request) => Handle(new LearningData(dataDirectory), request);

    /// <summary>IME と設定画面が同じプロセスなら、まだ保存されていない履歴も同じデータから読む。</summary>
    public static string Handle(LearningData data, string request)
    {
        string? error;
        try
        {
            error = JsonSerializer.Deserialize(request, LearningRequestsJsonContext.Default.LearningRequest) is not { } r ? "頼みを読めませんでした。" : r.Op switch
            {
                "list" => null,
                "forget" when r.Reading is { Length: > 0 } reading => Forget(data, reading),
                "clear" => Clear(data),
                _ => $"知らない頼みです: {r.Op}",
            };
        }
        catch (JsonException)
        {
            error = "頼みを読めませんでした。";
        }
        // 読めなかったら (Refresh が false) 前の語を出さない。画面は一覧の代わりに理由を出す
        var entries = error is null ? data.Conversions().Select(e => new LearnedConversion(e.Reading, e.Text, e.Used, e.Active)).ToList() : null;
        return JsonSerializer.Serialize(new LearningResponse(entries, error), LearningRequestsJsonContext.Default.LearningResponse);
    }

    private static string? Forget(LearningData data, string reading)
    {
        try
        {
            data.ForgetConversion(reading);
            return null;
        }
        catch (IOException ex)
        {
            return ex.Message;
        }
    }

    private static string? Clear(LearningData data)
    {
        try
        {
            data.ClearConversions();
            return null;
        }
        catch (IOException ex)
        {
            return ex.Message;
        }
    }
}
