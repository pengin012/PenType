// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using Avalonia.Controls;
using Avalonia.Platform.Storage;
using Meltype.Config;

namespace Meltype.SettingsApp;

internal static class ModelsPage
{
    public const string Title = "モデル";
    private static readonly string[] BuiltIns = ["Mozc のみ", "同梱の Zenzai（搭載時）"];

    public static Control Build(SettingsStore store, Window owner)
    {
        var library = new ModelLibrary(AppPaths.DataDirectory);
        var message = Pages.Message();
        var settings = store.Current;
        IReadOnlyList<ModelLibrary.Entry> models;
        try { models = library.List(); }
        catch (Exception ex) when (ex is IOException or UnauthorizedAccessException)
        {
            models = [];
            Pages.Show(message, $"取り込んだモデルを一覧表示できませんでした。{ex.Message}", error: true);
        }
        var choices = new ComboBox { MinWidth = 220 };
        var selection = models.ToList().FindIndex(entry => entry.Id == settings.ImportedModelId);
        choices.ItemsSource = BuiltIns.Concat(
            settings.AllowImportedModels ? models.Select(entry => $"{entry.Name} · {entry.Sha256[..8]}") : []);
        choices.SelectedIndex = !settings.UseZenzai ? 0 : settings.AllowImportedModels && selection >= 0 ? selection + 2 : 1;
        if (choices.SelectedIndex >= 2) Pages.Show(message, $"SHA-256 {models[selection].Sha256}");
        choices.SelectionChanged += (_, _) =>
        {
            var index = choices.SelectedIndex;
            if (index < 0) return;
            store.Edit(next =>
            {
                if (index >= 2 && !next.AllowImportedModels) return;
                next.UseZenzai = index != 0;
                next.ImportedModelId = index >= 2 ? models[index - 2].Id : "";
            }, settings.ActiveProfile, showAll: true);
        };

        var import = new Button { Content = "GGUF を取り込む…", IsEnabled = settings.AllowImportedModels };
        var checksum = new TextBox
        {
            PlaceholderText = settings.RequireModelImportChecksum ? "配布元の SHA-256（必須）" : "配布元の SHA-256（任意）",
            IsEnabled = settings.AllowImportedModels,
        };
        import.Click += async (_, _) =>
        {
            import.IsEnabled = false;
            try
            {
                var files = await owner.StorageProvider.OpenFilePickerAsync(new FilePickerOpenOptions
                {
                    Title = "GGUF モデルを選ぶ",
                    FileTypeFilter = [new FilePickerFileType("GGUF モデル") { Patterns = ["*.gguf"] }],
                });
                if (files.Count != 1 || !store.Current.AllowImportedModels) return;
                var expected = checksum.Text;
                if (store.Current.RequireModelImportChecksum && string.IsNullOrWhiteSpace(expected))
                {
                    Pages.Show(message, "配布元で確認した SHA-256 を入力してください。", error: true);
                    return;
                }
                Pages.Show(message, "モデルをコピーしています…");
                await using var stream = await files[0].OpenReadAsync();
                var entry = await library.ImportAsync(stream, files[0].Name, expected);
                store.Edit(next =>
                {
                    if (!next.AllowImportedModels) return;
                    next.UseZenzai = true;
                    next.ImportedModelId = entry.Id;
                }, settings.ActiveProfile, showAll: true);
                Pages.Show(message, $"{entry.Name} を取り込みました。SHA-256 {entry.Sha256}");
            }
            catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException)
            {
                Pages.Show(message, $"モデルを取り込めませんでした。{ex.Message}", error: true);
            }
            finally { import.IsEnabled = store.Current.AllowImportedModels; }
        };
        var alternatives = models.Where(entry => entry.Id != settings.ImportedModelId).ToArray();
        var secondary = new ComboBox { MinWidth = 220, IsEnabled = settings.AllowImportedModels && settings.UseZenzai };
        secondary.ItemsSource = alternatives.Select(entry => $"{entry.Name} · {entry.Sha256[..8]}").Prepend("使わない").ToArray();
        secondary.SelectedIndex = Array.FindIndex(alternatives, entry => entry.Id == settings.SecondaryModelId) + 1;
        secondary.SelectionChanged += (_, _) =>
        {
            var index = secondary.SelectedIndex;
            if (index < 0) return;
            store.Edit(next => next.SecondaryModelId = index == 0 ? "" : alternatives[index - 1].Id,
                settings.ActiveProfile, showAll: true);
        };
        var selectedModels = models.Where(entry => entry.Id == settings.ImportedModelId || entry.Id == settings.SecondaryModelId).ToArray();
        var verify = new Button
        {
            Content = "選んだモデルの SHA-256 を再確認する",
            IsEnabled = settings.UseZenzai && settings.AllowImportedModels && selectedModels.Length > 0,
        };
        var verification = Pages.Message();
        verify.Click += async (_, _) =>
        {
            verify.IsEnabled = false;
            Pages.Show(verification, "取り込んだモデルの内容を確認しています…");
            var results = new List<string>();
            var failed = false;
            try
            {
                foreach (var entry in selectedModels)
                {
                    try
                    {
                        var matches = await library.VerifyAsync(entry);
                        failed |= !matches;
                        results.Add(matches
                            ? $"{entry.Name} · {entry.Sha256[..8]}　保存時と一致"
                            : $"{entry.Name} · {entry.Sha256[..8]}　保存時と不一致");
                    }
                    catch (Exception ex) when (ex is IOException or UnauthorizedAccessException or InvalidDataException)
                    {
                        failed = true;
                        results.Add($"{entry.Name} · {entry.Sha256[..8]}　確認できませんでした。{ex.Message}");
                    }
                }
                Pages.Show(verification, string.Join("\n", results), error: failed);
            }
            finally { verify.IsEnabled = true; }
        };
        return Pages.Layout(Title, "読みを変換するエンジンとモデルを選びます。",
            Pages.Card(Pages.Heading("使用するモデル"), choices,
                Pages.Hint("Zenzai は互換性のある llama-server が必要です。利用できない場合は Mozc で変換します。")),
            Pages.Card(Pages.Heading("追加モデル（試験機能）"), secondary,
                Pages.Hint("２つのモデルを同時に動かします。追加モデルの答えだけが Mozc の候補で全文を作れる場合は、その答えを優先します。メモリ使用量が増えます。")),
            Pages.Card(Pages.Heading("ローカルモデル"), checksum, import,
                Pages.Hint("「セキュリティ」で取り込みを許可し、手元のファイルを選びます。SHA-256 を指定した場合は、一致を確認してから保存します。"), message,
                verify, verification));
    }
}
