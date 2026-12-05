// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Diagnostics;

namespace Meltype.UI;

/// <summary>
/// 不具合の報告・提案 (トレイの「不具合の報告・提案...」)。フォームに入れる実行環境と、貼り付けてもらう最近のログを見せる。
/// ログは中身を確かめて (見られて困る部分は消して) からコピーしてもらう。公開する情報は利用者が選ぶ。
/// </summary>
internal sealed class ReportDialog : Form
{
    private readonly TextBox _log;
    private readonly string _environment;

    public ReportDialog(Config.Settings settings)
    {
        Text = "PenType の不具合報告";
        StartPosition = FormStartPosition.CenterScreen;
        Font = new Font("Yu Gothic UI", 9.5F);
        var area = Screen.FromPoint(Cursor.Position).WorkingArea;
        Size = new Size(Math.Min(720, area.Width - 40), Math.Min(620, area.Height - 60));
        MinimumSize = new Size(480, 420);
        _environment = Diagnostics.ReportInfo.Environment(settings);

        var intro = new Label
        {
            Dock = DockStyle.Top,
            AutoSize = true,
            Padding = new Padding(10, 10, 10, 6),
            MaximumSize = new Size(Width - 40, 0),
            Text = "「GitHub で不具合を報告」で PenType の投稿画面を開きます。再現手順と、共有できる実行環境を記入してください。\n"
                + "ログが必要な場合は、この画面で内容を確認・編集してからコピーできます。",
        };

        var environment = new TextBox { Dock = DockStyle.Fill, Multiline = true, ReadOnly = true, ScrollBars = ScrollBars.Vertical, Text = _environment.Replace("\n", "\r\n") };
        var environmentBox = new GroupBox { Dock = DockStyle.Top, Height = 150, Text = "実行環境", Padding = new Padding(8) };
        environmentBox.Controls.Add(environment);

        _log = new TextBox
        {
            Dock = DockStyle.Fill,
            Multiline = true,
            ScrollBars = ScrollBars.Both,
            WordWrap = false,
            Font = new Font("Consolas", 9F),
            Text = Diagnostics.ReportInfo.RecentLog().Replace("\n", "\r\n"),
        };
        var logBox = new GroupBox { Dock = DockStyle.Fill, Text = "最近のログ (編集できます)", Padding = new Padding(8) };
        logBox.Controls.Add(_log);

        var reportBox = new GroupBox { Dock = DockStyle.Bottom, Height = 150, Text = "報告する", Padding = new Padding(8) };

        var copy = new Button { Text = "ログをコピー", AutoSize = true };
        var open = new Button { Text = "GitHub で不具合を報告", AutoSize = true };
        var close = new Button { Text = "閉じる", AutoSize = true, DialogResult = DialogResult.Cancel };
        var copied = new Label { AutoSize = true, ForeColor = SystemColors.GrayText, Padding = new Padding(0, 8, 0, 0) };
        copy.Click += (_, _) =>
        {
            try
            {
                if (_log.TextLength == 0) return;
                Clipboard.SetText(_log.Text);
                copied.Text = "コピーしました";
            }
            catch (Exception ex)
            {
                copied.Text = "コピーできませんでした";
                Diagnostics.Log.Warn($"ログをコピーできませんでした: {ex.Message}");
            }
        };
        open.Click += (_, _) =>
        {
            try
            {
                Process.Start(new ProcessStartInfo(AppInfo.IssuesUrl) { UseShellExecute = true });
            }
            catch (Exception ex)
            {
                Diagnostics.Log.Warn($"報告の画面を開けませんでした: {ex.Message}");
            }
        };

        var buttons = new FlowLayoutPanel { Dock = DockStyle.Bottom, FlowDirection = FlowDirection.RightToLeft, AutoSize = true, Padding = new Padding(6), Margin = new Padding(0, 4, 0, 0) };
        buttons.Controls.AddRange(close, open, copy, copied);
        reportBox.Controls.Add(buttons);

        Controls.Add(logBox);
        Controls.Add(environmentBox);
        Controls.Add(intro);
        Controls.Add(reportBox);
        CancelButton = close;
    }
}
