// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using Avalonia.Controls;
using Avalonia.Platform.Storage;
using Meltype.Config;

namespace Meltype.SettingsApp;

/// <summary>版・ライセンスと、データフォルダー (設定・辞書・学習データの置き場所) を開くボタン。</summary>
internal static class AboutPage
{
    public static Control Build(Window owner)
    {
        var message = Pages.Message();
        var folder = new SelectableTextBlock { Text = AppPaths.DataDirectory, FontFamily = "monospace" };
        var open = SettingEditors.Button("データフォルダーを開く", async () =>
        {
            Directory.CreateDirectory(AppPaths.DataDirectory);
            if (!await owner.Launcher.LaunchDirectoryInfoAsync(new DirectoryInfo(AppPaths.DataDirectory)))
                Pages.Show(message, "フォルダーを開けませんでした。上のパスをファイルマネージャーで開いてください。", error: true);
        });
        const string repository = "https://github.com/pengin012/PenType";
        var source = SettingEditors.Button("PenType のソースコード", async () =>
            await owner.Launcher.LaunchUriAsync(new Uri(repository)));
        var notices = SettingEditors.Button("出典とライセンス", async () =>
        {
            var bundleResources = OperatingSystem.IsMacOS() ? Path.Combine("..", "Resources") : ".";
            var local = new FileInfo(Path.GetFullPath(Path.Combine(AppContext.BaseDirectory, bundleResources, "NOTICES.md")));
            if (local.Exists && await owner.Launcher.LaunchFileInfoAsync(local)) return;
            await owner.Launcher.LaunchUriAsync(new Uri(repository + "/blob/main/NOTICES.md"));
        });
        return Pages.Layout("PenType について", "",
            Pages.Card(
                Pages.Heading($"PenType {ProjectInfo.WithCommit(ProjectInfo.CoreVersion)}"),
                new SelectableTextBlock
                {
                    Text = "PenType は日本語と英語を入力するオープンソース IME です。\n" +
                        "ライセンスは GPL-3.0-or-later です。\n\n" +
                        "ソースの基盤は Meltype です。Copyright (C) 2026 雪代 / Yukishiro " +
                        "(@yksr_melt / @yksr-melt) および Meltype Contributors。\n" +
                        "数字表記の扱いは Mozkey の設計を参考にしています。",
                    TextWrapping = Avalonia.Media.TextWrapping.Wrap,
                },
                Pages.Row(source, notices)),
            Pages.Card(
                Pages.Heading("データフォルダー"),
                Pages.Hint("設定 (config.json)・ユーザー辞書・学習データ・定型文・ログの置き場所です。"),
                folder,
                Pages.Row(open),
                message));
    }
}
