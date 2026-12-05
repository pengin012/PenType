// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Reflection;

namespace Meltype;

/// <summary>バージョン・著作権・ライセンスの表示 (トレイの「Meltype について...」)。</summary>
internal static class AppInfo
{
    public const string SourceUrl = "https://github.com/pengin012/PenType";

    /// <summary>公開した版 (1.0.0 以降) か。それまではリポジトリが非公開なので、GitHub で報告する道は出さない。</summary>
    public static bool IsPublicRelease => Config.ProjectInfo.IsPublicRelease(Version);

    public const string IssuesUrl = SourceUrl + "/issues/new";
    public const string UpdateRepository = "pengin012/PenType";

    public static string Version =>
        typeof(AppInfo).Assembly.GetCustomAttribute<AssemblyInformationalVersionAttribute>()?.InformationalVersion.Split('+')[0] ?? "?";

    public static string AboutText => $"""
        PenType {Version}
        日本語と英語の入力を支援するオープンソース IME
        ライセンスは GPL-3.0-or-later です。

        ソースの基盤は Meltype です。Copyright (C) 2026 雪代 / Yukishiro
        (@yksr_melt / @yksr-melt) および Meltype Contributors。
        数字表記の扱いは Mozkey の設計を参考にしています。

        詳細は同梱の NOTICES.md と ThirdParty フォルダーを参照してください。
        {SourceUrl}
        """;
}
