// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Diagnostics;
using Avalonia;
using Avalonia.Controls;
using Avalonia.Controls.ApplicationLifetimes;
using Avalonia.Controls.Primitives;
using Avalonia.Layout;
using Avalonia.Markup.Xaml.MarkupExtensions;
using Avalonia.Media;
using Avalonia.Styling;
using FluentAvalonia.Styling;
using Meltype.Config;
using Meltype.Diagnostics;

namespace Meltype.SettingsApp;

internal static class Program
{
    [STAThread]
    public static int Main(string[] args)
    {
        // OS の設定 (GNOME の入力ソースなど) から開くと、標準エラー出力はどこにも残らない
        AppDomain.CurrentDomain.UnhandledException += (_, e) =>
            CrashLog.Write($"PenType の設定 {ProjectInfo.WithCommit(ProjectInfo.CoreVersion)}", e.ExceptionObject);
        FamilylessFonts.Exclude();
        return AppBuilder.Configure<App>().UsePlatformDetect()
            .With(new FontManagerOptions { DefaultFamilyName = JapaneseFont() })
            .StartWithClassicDesktopLifetime(args);
    }

    /// <summary>
    /// 画面の既定のフォント。日本語のフォントにする: OS の既定のフォントに漢字が無いと、Avalonia は代わりに中国語の字形のフォントで漢字を描くことがある。
    /// Linux は入っているフォントが PC ごとに違うので、fontconfig に日本語のゴシックを聞く。
    /// </summary>
    private static string JapaneseFont()
    {
        if (OperatingSystem.IsWindows()) return "Yu Gothic UI";
        if (OperatingSystem.IsMacOS()) return "Hiragino Sans";
        try
        {
            using var match = Process.Start(new ProcessStartInfo("fc-match", ["--format=%{family[0]}", "sans-serif:lang=ja"]) { RedirectStandardOutput = true })!;
            var family = match.StandardOutput.ReadToEnd().Trim();
            match.WaitForExit();
            if (family.Length > 0) return family;
        }
        catch (System.ComponentModel.Win32Exception)
        {
            // fc-match が無い (fontconfig の道具が入っていない)
        }
        return "Noto Sans CJK JP";
    }
}

/// <summary>OS のライト・ダーク設定に合わせた PenType の設定画面。</summary>
internal sealed class App : Application
{
    public override void Initialize()
    {
        Name = "PenType";
        // OS のライト・ダーク切り替えは、Avalonia の既定のテーマ解決に任せる。
        Styles.Add(new FluentAvaloniaTheme
        {
            UseSystemFontOnWindows = false,
            CustomAccentColor = Color.Parse("#086B62"),
        });
        Resources.ThemeDictionaries[ThemeVariant.Light] = new ResourceDictionary
        {
            ["PenTypeBackground"] = Brush.Parse("#F0F7F4"),
            ["PenTypeSidebar"] = Brush.Parse("#E2F0EA"),
            ["PenTypeCard"] = Brush.Parse("#FBFDFC"),
            ["PenTypeEdge"] = Brush.Parse("#C2DAD4"),
        };
        Resources.ThemeDictionaries[ThemeVariant.Dark] = new ResourceDictionary
        {
            ["PenTypeBackground"] = Brush.Parse("#142329"),
            ["PenTypeSidebar"] = Brush.Parse("#182D31"),
            ["PenTypeCard"] = Brush.Parse("#1D3035"),
            ["PenTypeEdge"] = Brush.Parse("#36534F"),
        };
        Styles.Add(new Style(x => x.OfType<Window>())
        {
            Setters = { new Setter(TemplatedControl.BackgroundProperty, new DynamicResourceExtension("PenTypeBackground")) },
        });
        Styles.Add(new Style(x => x.OfType<Border>().Class("card"))
        {
            Setters =
            {
                new Setter(Border.PaddingProperty, new Thickness(20, 16)),
                new Setter(Border.CornerRadiusProperty, new CornerRadius(14)),
                new Setter(Border.BorderThicknessProperty, new Thickness(1)),
                new Setter(Border.BackgroundProperty, new DynamicResourceExtension("PenTypeCard")),
                new Setter(Border.BorderBrushProperty, new DynamicResourceExtension("PenTypeEdge")),
            },
        });
        // ページの中身: 広い窓でも 1 行が長くなりすぎないように、幅に上限を付けて左に寄せる
        Styles.Add(new Style(x => x.OfType<StackPanel>().Class("page"))
        {
            Setters =
            {
                new Setter(Layoutable.MarginProperty, new Thickness(32, 24)),
                new Setter(Layoutable.MaxWidthProperty, 880.0),
                new Setter(Layoutable.HorizontalAlignmentProperty, HorizontalAlignment.Left),
            },
        });
        // 上のページがスクロールしても境目が分かるように、背景をカードの色にして線で区切る (ダークでは、線の色と窓の背景がほぼ同じ)。左右の余白は page にそろえる
        Styles.Add(new Style(x => x.OfType<Border>().Class("preview"))
        {
            Setters =
            {
                new Setter(Border.PaddingProperty, new Thickness(32, 12)),
                new Setter(Border.BorderThicknessProperty, new Thickness(0, 1, 0, 0)),
                new Setter(Border.BackgroundProperty, new DynamicResourceExtension("PenTypeCard")),
                new Setter(Border.BorderBrushProperty, new DynamicResourceExtension("PenTypeEdge")),
            },
        });
        Styles.Add(new Style(x => x.OfType<Border>().Class("sidebar").Descendant().OfType<ListBox>())
        {
            Setters = { new Setter(ListBox.BackgroundProperty, Brushes.Transparent) },
        });
        Styles.Add(new Style(x => x.OfType<Border>().Class("sidebar"))
        {
            Setters =
            {
                new Setter(Border.BackgroundProperty, new DynamicResourceExtension("PenTypeSidebar")),
                new Setter(Border.BorderBrushProperty, new DynamicResourceExtension("PenTypeEdge")),
                new Setter(Border.BorderThicknessProperty, new Thickness(0, 0, 1, 0)),
            },
        });
        Styles.Add(new Style(x => x.OfType<Border>().Class("sidebar").Descendant().OfType<ListBoxItem>())
        {
            Setters = { new Setter(Layoutable.MinHeightProperty, 36.0) },
        });
        Styles.Add(new Style(x => x.OfType<TextBlock>().Class("pageHeader"))
        {
            Setters =
            {
                new Setter(TextBlock.FontSizeProperty, 24.0),
                new Setter(TextBlock.FontWeightProperty, FontWeight.SemiBold),
                new Setter(Layoutable.MarginProperty, new Thickness(0, 0, 0, 8)),
            },
        });
    }

    public override void OnFrameworkInitializationCompleted()
    {
        if (ApplicationLifetime is IClassicDesktopStyleApplicationLifetime desktop) desktop.MainWindow = new MainWindow(desktop.Args ?? []);
        base.OnFrameworkInitializationCompleted();
    }
}
