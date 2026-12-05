// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Text.Json;

namespace Meltype.Config;

/// <summary>モデルへの 1 つの頼み。Op は list・import・verify。import は Path・Name・Sha256、verify は Id を使う。</summary>
internal sealed record ModelLibraryRequest(string Op, string? Path = null, string? Name = null, string? Sha256 = null, string? Id = null);

/// <summary>頼みの後の取り込んだモデル (一覧の順) と、取り込んだもの (import のとき)・確かめた結果 (verify のとき)・できなかった理由。</summary>
internal sealed record ModelLibraryResponse(IReadOnlyList<ModelLibrary.Entry>? Models, ModelLibrary.Entry? Imported, bool? Verified, string? Error);

/// <summary>
/// 画面を別の言語で描く OS (Android の設定画面。Core.CApi の meltype_model_library) から、取り込んだローカルモデル (GGUF) の
/// 一覧・取り込み・SHA-256 の再確認を頼む。読み書きと検査は <see cref="ModelLibrary"/> がするので、どの OS でも同じ形式・同じ理由になる。
/// 取り込みは、呼び出し側が用意した一時ファイルの場所を渡す (Android はストレージアクセスフレームワークで選んだファイルを写す)。
/// </summary>
public static class ModelLibraryRequests
{
    /// <summary>JSON の頼み (<see cref="ModelLibraryRequest"/>) を受けて、JSON の答え (<see cref="ModelLibraryResponse"/>) を返す。</summary>
    public static string Handle(string dataDirectory, string request)
    {
        var library = new ModelLibrary(dataDirectory);
        ModelLibrary.Entry? imported = null;
        bool? verified = null;
        string? error;
        try
        {
            error = JsonSerializer.Deserialize(request, ModelLibraryJsonContext.Default.ModelLibraryRequest) is not { } parsed ? "頼みを読めませんでした。" : parsed.Op switch
            {
                "list" => null,
                "import" => Import(library, parsed, out imported),
                "verify" when parsed.Id is { Length: > 0 } id => Verify(library, id, out verified),
                _ => $"知らない頼みです: {parsed.Op}",
            };
        }
        catch (JsonException)
        {
            error = "頼みを読めませんでした。";
        }
        // 一覧が読めなければ models は null で、画面は一覧の代わりに理由を出す
        IReadOnlyList<ModelLibrary.Entry>? models;
        try { models = library.List(); }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException) { models = null; error ??= ex.Message; }
        return JsonSerializer.Serialize(new ModelLibraryResponse(models, imported, verified, error), ModelLibraryJsonContext.Default.ModelLibraryResponse);
    }

    private static string? Import(ModelLibrary library, ModelLibraryRequest request, out ModelLibrary.Entry? imported)
    {
        imported = null;
        if (string.IsNullOrWhiteSpace(request.Path)) return "取り込むファイルを選んでください。";
        if (string.IsNullOrWhiteSpace(request.Name)) return "取り込むファイルの名前が分かりません。";
        try
        {
            // ImportAsync は非同期だが、CApi の呼び出しは同期なのでここで待つ。呼び出し側 (Android の設定画面) は別スレッドで呼ぶ
            using var stream = File.OpenRead(request.Path);
            imported = library.ImportAsync(stream, request.Name, request.Sha256).GetAwaiter().GetResult();
            return null;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException)
        {
            return ex.Message;
        }
    }

    private static string? Verify(ModelLibrary library, string id, out bool? verified)
    {
        verified = null;
        var entry = library.List().FirstOrDefault(e => e.Id == id);
        if (entry is null) return "選んだモデルが見つかりません。";
        try
        {
            // 取り込みと同じく、呼び出し側は別スレッドで呼ぶ
            verified = library.VerifyAsync(entry).GetAwaiter().GetResult();
            return null;
        }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException)
        {
            return ex.Message;
        }
    }
}
