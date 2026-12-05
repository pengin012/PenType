// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors

using System.Diagnostics;
using System.Runtime.InteropServices;
using Meltype.Config;

namespace Meltype.UI;

/// <summary>タスクトレイ (設計書 §28)。Ctrl+Alt+F12 で Meltype の一時停止/再開。</summary>
internal sealed class TrayApplicationContext : ApplicationContext
{
    private readonly MeltypeEngine _engine;
    private readonly AppState _state;
    private readonly NotifyIcon _tray;
    private readonly ToolStripMenuItem _statusItem;
    // Zenzai の状態 (「Zenzai を使う」が ON のときだけ出す。issue #1152)
    private readonly ToolStripMenuItem _zenzaiItem = new() { Enabled = false, Visible = false };
    private readonly ToolStripMenuItem _enabledItem;
    private readonly HotkeyWindow _hotkey;
    private readonly HotkeyWindow _registerHotkey;
    private readonly Control _invoker = new();
    private readonly ToolStripMenuItem _keyboardModeItem;
    private readonly ToolStripMenuItem _autoDetectionItem;
    private readonly ToolStripMenuItem _profileItem;
    private readonly Composition.CompositionService _composition;
    private readonly Tip.TipServer _tipServer;
    // 更新前の Meltype IME が残っているアプリ (TipServer.ClientOutdated)
    private readonly HashSet<string> _outdatedApps = new(StringComparer.OrdinalIgnoreCase);
    private readonly Keyboard.KeyboardFront _keyboard;
    private readonly ToolStripMenuItem _tsfModeItem;
    private LogForm? _logForm;
    private KeyCountForm? _keyCountForm;
    private WelcomeForm? _welcomeForm;
    private readonly Updater _updater;
    private readonly ToolStripMenuItem _updateItem;
    private readonly ToolStripMenuItem _autoUpdateItem;
    private int _exclusionNotificationScheduled;
    private volatile bool _exiting;

    public TrayApplicationContext(MeltypeEngine engine, AppState state)
    {
        _engine = engine;
        _state = state;
        _invoker.CreateControl();
        // 入力・表示は、動かしている設定 (Meltype IME を使えなければ Meltype キーボード) を読む
        _composition = new Composition.CompositionService(_invoker, _engine.Runtime, () => _engine.Running);
        _keyboard = new Keyboard.KeyboardFront(_invoker, _composition, environment => _composition.CreateHost(environment, () => _engine.Running), () => _engine.OtherTipVersion);
        _keyboard.ModeChanged += OnKeyboardModeChanged;
        _engine.Keyboard = _keyboard;
        _engine.Focus = _composition.Focus;
        _composition.Focus.TextInputEntered += _engine.OnTextInputEntered;
        _tipServer = new Tip.TipServer(_invoker, _composition, environment => _composition.CreateHost(environment, () => _engine.Running));
        _engine.ImeServer = _tipServer;
        _tipServer.ClientOutdated += process =>
        {
            // DLL は動作モードが Meltype キーボードのときも接続してくる
            if (_engine.Running.Mode != InputMode.Tsf) return;
            // 通知は見逃すことがあるので、そのアプリで打っている間 (同じ接続から別ビルドの要求が届くたび、3 秒おき) は、打っている所にも出す。
            // 古い DLL が残っているかは届いた要求で分かるので、アプリを再起動して直れば、覚えておく状態なしに出なくなる。
            // エクスプローラーのように単体では再起動しにくいアプリもあるので、アプリではなく PC の再起動を求める (#1919)
            _composition.ShowNotice($"PC を再起動してください (「{process}」に前の版の Meltype IME が残っていて、入力できません)", 3000);
            // ログはアプリごとに 1 回
            if (!_outdatedApps.Add(process)) return;
            Diagnostics.Log.Warn($"Meltype IME: {process} に、更新前の Meltype IME が残っています。{process} を再起動するまで、Meltype IME で入力できません。");
            // 更新前から開いているアプリはすべて同じなので、アプリごとではなく、PC の再起動を 1 回だけ求める
            // (設定「通知を表示」にかかわらず。入力を止めないように、ダイアログではなく通知にする)
            if (_outdatedApps.Count == 1)
                ShowBalloonTip(10000, "Meltype IME", $"更新前から開いているアプリ (「{process}」など) は、PC を再起動するまで Meltype IME で入力できません。PC を再起動してください。");
        };
        _tipServer.Start();
        _engine.SettingsChanged += OnEngineSettingsChanged;

        var menu = new ContextMenuStrip();
        _statusItem = new ToolStripMenuItem { Enabled = false };
        _enabledItem = new ToolStripMenuItem("PenType を有効にする", null, (_, _) => ToggleEnabled()) { CheckOnClick = false };
        _keyboardModeItem = new ToolStripMenuItem("PenType キーボード (変換ボックスで入力)", null, (_, _) => SetMode(InputMode.Keyboard));
        _tsfModeItem = new ToolStripMenuItem("PenType IME (入力欄に直接入力)", null, (_, _) => SelectTsf());
        menu.Items.Add(_statusItem);
        menu.Items.Add(_zenzaiItem);
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add(_enabledItem);
        if (Tip.TipBuild.Shipped.IsComplete) menu.Items.Add(_tsfModeItem);
        menu.Items.Add(_keyboardModeItem);
        // 英語 / 日本語の自動判定 (OFF なら提案だけ出し、Tab で英字にする)
        _autoDetectionItem = new ToolStripMenuItem("英語 / 日本語を自動で判定する", null, (_, _) => ToggleAutoDetection());
        menu.Items.Add(_autoDetectionItem);
        // プロファイル (仕事用・趣味用・SNS 用など)。一覧は開くたびに作る (設定画面で足したもの・名前を変えたものを出す)
        _profileItem = new ToolStripMenuItem("プロファイル");
        _profileItem.DropDownItems.Add("(読み込み中)");
        _profileItem.DropDownOpening += (_, _) => FillProfiles();
        menu.Items.Add(_profileItem);
        ToolStripMenuItem? startup = null;
        if (!AppPaths.IsPortable)
        {
            startup = new ToolStripMenuItem("Windows の起動時に起動", null, (_, _) => ToggleStartup());
            startup.ToolTipText = "サインインしたらすぐ起動するよう、タスク スケジューラに「Meltype」というタスクを登録します (OFF にすると消します)。";
            menu.Items.Add(startup);
        }
        menu.Items.Add("使い方...", null, (_, _) => ShowWelcome());
        // 設定・ユーザー辞書・定型文・学習データ・バックアップは、設定アプリ (MeltypeSettings.exe) で扱う
        menu.Items.Add("設定・辞書・学習データ...", null, (_, _) => SettingsApp.Open());
        menu.Items.Add("ログ / 判定理由...", null, (_, _) => ShowLog());
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("データフォルダを開く", null, (_, _) => OpenDataFolder());
        menu.Items.Add("不具合の報告・提案...", null, (_, _) =>
            Process.Start(new ProcessStartInfo(AppInfo.SourceUrl + "/issues/new") { UseShellExecute = true }));
        menu.Items.Add("PenType について...", null, (_, _) => MessageBox.Show(AppInfo.AboutText, "PenType について", MessageBoxButtons.OK, MessageBoxIcon.Information));
        menu.Items.Add("打鍵数...", null, (_, _) => ShowKeyCount());
        if (!AppPaths.IsPortable) menu.Items.Add("アンインストール...", null, (_, _) => Uninstall());
        // 更新: 自動更新の ON/OFF、今すぐ確認、ダウンロード済みなら更新して再起動
        var updates = new ToolStripMenuItem("更新");
        _autoUpdateItem = new ToolStripMenuItem("自動で更新する", null, (_, _) => ToggleAutoUpdate());
        updates.DropDownItems.Add(_autoUpdateItem);
        updates.DropDownItems.Add("今すぐ更新を確認", null, (_, _) => CheckForUpdate());
        updates.DropDownItems.Add("リリースノート...", null, (_, _) => ReleaseNotesDialog.ShowFor(AppInfo.Version, updated: false, _engine));
        _updateItem = new ToolStripMenuItem("", null, (_, _) => ApplyUpdate()) { Visible = false };
        updates.DropDownItems.Add(_updateItem);
        updates.DropDownOpening += (_, _) =>
        {
            _autoUpdateItem.Checked = _engine.Settings.AutoUpdate;
            // プレリリース版の更新を OFF にしたら、ダウンロード済みのプレリリース版の「更新して再起動」は出さない
            ShowUpdateItem();
        };
        // 元の更新機能は公開しない。更新は独立アプリで扱う。
        menu.Items.Add(new ToolStripSeparator());
        menu.Items.Add("終了", null, (_, _) => ExitThread());
        if (startup is not null) menu.Opening += (_, _) => startup.Checked = Startup.IsEnabled;
        menu.Opening += (_, _) => UpdateStatus();

        // 入力モードは Windows の入力インジケーターと ModeIndicatorWindow が表示するので、トレイは Meltype のアイコンだけにする
        using (var icon = typeof(TrayApplicationContext).Assembly.GetManifestResourceStream("PenType.icon.ico")!)
            _tray = new NotifyIcon { Icon = new Icon(icon, SystemInformation.SmallIconSize), ContextMenuStrip = menu, Visible = true };
        _tray.DoubleClick += (_, _) => ToggleEnabled();
        _hotkey = new HotkeyWindow(ToggleEnabled, HotkeyWindow.WithCustom(_engine.Settings.PauseHotkey, HotkeyWindow.ToggleKeys));
        _registerHotkey = new HotkeyWindow(RegisterSelectedWord, HotkeyWindow.RegisterWordKeys, "単語の登録");
        _engine.ToggleRequested += OnToggleRequested;
        _enabledItem.Text = _hotkey.Name is { } hotkey ? $"PenType を有効にする (Ctrl+半角/全角, {hotkey})" : "PenType を有効にする (Ctrl+半角/全角)";
        _updater = new Updater(() => false, () => Prerelease);
        _updater.Ready += OnUpdateReady;
        ShowUpdateItem();
        UpdateStatus();
        // 前回の更新に失敗していたら知らせる (設定「通知を表示」にかかわらず。入力を止めないように、ダイアログではなく通知にする)
        if (Updater.FailedVersion is { } failed)
            _invoker.BeginInvoke(() => _tray.ShowBalloonTip(10000, "Meltype - 更新失敗", UpdateFailedMessage(failed, _engine.Settings.AutoUpdate), ToolTipIcon.Warning));
        // 初めて起動したら使い方を見せる (見せたことは state.json に残す)
        var firstRun = !_state.WelcomeShown;
        if (firstRun)
        {
            _state.WelcomeShown = true;
            _state.Save();
            _invoker.BeginInvoke(ShowWelcome);
        }
        // 更新したあとの初めての起動なら、その版のリリースノートを一度だけ見せる (issue #1207)。
        // 設定で自動表示を OFF にしていれば見せない
        if (TakeReleaseNotes(_state, AppInfo.Version, firstRun, _engine.Settings.ShowReleaseNotesAfterUpdate))
            _invoker.BeginInvoke(() => ReleaseNotesDialog.ShowFor(AppInfo.Version, updated: true, _engine));
        // 起動時の設定反映が終わってから、読み込み中に蓄積した除外をまとめて通知する。
        Diagnostics.ShortcutExclusions.Added += OnShortcutExcluded;
        OnShortcutExcluded();
    }

    private void SelectTsf()
    {
        if (Tip.TipServer.IsUsable)
        {
            SetMode(InputMode.Tsf);
            UpdateStatus();
            return;
        }
        MessageBox.Show(
            "対応する PenType IME のセットアップを実行し、Windows の「言語と地域」で日本語のキーボードに PenType を追加してください。",
            "PenType IME", MessageBoxButtons.OK, MessageBoxIcon.Information);
    }

    private void ShowWelcome()
    {
        if (_welcomeForm is { IsDisposed: false })
        {
            _welcomeForm.Activate();
            return;
        }
        _welcomeForm = new WelcomeForm();
        _welcomeForm.Show();
    }

    /// <summary>新しい版をダウンロードし終えた: メニューに「更新して再起動」を出し、通知する (クリックで今すぐ更新)。</summary>
    private void OnUpdateReady(string version)
    {
        if (!_invoker.IsHandleCreated || _invoker.IsDisposed) return;
        _invoker.BeginInvoke(() =>
        {
            ShowUpdateItem();
            if (!_engine.Settings.ShowNotifications) return;
            _tray.BalloonTipClicked -= OnUpdateBalloonClicked;
            _tray.BalloonTipClicked += OnUpdateBalloonClicked;
            _tray.ShowBalloonTip(5000, "Meltype の更新", UpdateReadyMessage(version, _engine.Settings.AutoUpdate), ToolTipIcon.Info);
        });
    }

    /// <summary>自動更新が OFF なら、次のサインインでは更新しない (Updater.ApplyStagedAtStartup)。トレイのメニューから更新できると案内する。</summary>
    internal static string UpdateReadyMessage(string version, bool autoUpdate) => autoUpdate
        ? $"Meltype {version} を準備しました。次に Windows にサインインしたときに更新します。ここをクリックすると今すぐ更新します。"
        : $"Meltype {version} を準備しました。トレイの「更新」→「Meltype {version} に更新して再起動」で更新できます。ここをクリックすると今すぐ更新します。";

    /// <summary>
    /// 自動更新が ON なら、Updater がダウンロードし直し、次のサインインでもう一度更新する。
    /// Meltype IME を更新できなかったとき (UAC を断った) も、インストーラーが本体を入れ替えずに止めるので、この通知になる。
    /// </summary>
    internal static string UpdateFailedMessage(string version, bool autoUpdate) => autoUpdate
        ? $"Meltype {version} に更新できませんでした。今の版のまま動いています。次に Windows にサインインしたときに、もう一度更新します。記録: {Updater.InstallLog}"
        : $"Meltype {version} に更新できませんでした。今の版のまま動いています。トレイの「更新」→「今すぐ更新を確認」から、もう一度更新できます。記録: {Updater.InstallLog}";

    /// <summary>
    /// 更新したあとの初めての起動で、その版のリリースノートを出すか決めて、見せた版を state.json に残す (issue #1207)。
    /// 設定で自動表示を OFF にしていても、初めて起動した人でも、見せたことにしておく (あとで ON に戻しても、その版のは自動では出さない)。
    /// </summary>
    internal static bool TakeReleaseNotes(AppState state, string version, bool firstRun, bool autoShow)
    {
        if (state.ReleaseNotesShown == version) return false;
        var show = ProjectInfo.ShouldShowReleaseNotes(state.ReleaseNotesShown, version, firstRun, autoShow);
        state.ReleaseNotesShown = version;
        state.Save();
        return show;
    }

    private void OnUpdateBalloonClicked(object? sender, EventArgs e)
    {
        _tray.BalloonTipClicked -= OnUpdateBalloonClicked;
        ApplyUpdate();
    }

    /// <summary>
    /// 更新以外の通知を出す。BalloonTipClicked はどの通知のクリックでも起きるので、更新の通知のクリック待ちは外す
    /// (外さないと、この通知をクリックしたときに更新が始まる)。
    /// </summary>
    private void ShowBalloonTip(int timeout, string title, string text)
    {
        _tray.BalloonTipClicked -= OnUpdateBalloonClicked;
        _tray.ShowBalloonTip(timeout, title, text, ToolTipIcon.Info);
    }

    /// <summary>除外情報の表示を UI スレッドに予約し、その処理までに追加された複数の登録を一つのトレイ通知にまとめる。</summary>
    private void OnShortcutExcluded()
    {
        if (_exiting || !_invoker.IsHandleCreated || _invoker.IsDisposed ||
            Interlocked.Exchange(ref _exclusionNotificationScheduled, 1) != 0) return;
        try
        {
            _invoker.BeginInvoke(() =>
            {
                Interlocked.Exchange(ref _exclusionNotificationScheduled, 0);
                if (_exiting) return;
                var message = TakeShortcutExclusionMessage(_engine.Settings.ShowNotifications);
                if (message is null) return;
                _tray.BalloonTipClicked -= OnUpdateBalloonClicked;
                _tray.ShowBalloonTip(5000, "入力モード切り替えキーを除外しました", message, ToolTipIcon.Warning);
            });
        }
        catch (InvalidOperationException) when (_exiting)
        {
            // 終了と別スレッドからの除外通知が重なった場合は、破棄済みの UI を呼ばない。
        }
    }

    /// <summary>未通知の除外情報を消費し、通知が有効で対象があるときだけ本文を返す (OFF 中の情報も消費する)。</summary>
    internal static string? TakeShortcutExclusionMessage(bool showNotifications)
    {
        var excluded = Diagnostics.ShortcutExclusions.Drain();
        return showNotifications && excluded.Length > 0 ? ShortcutExclusionMessage(excluded) : null;
    }

    /// <summary>除外した登録の先頭 3 件をキー名で示し、残り件数とログ画面への案内を付けた通知本文を作る。</summary>
    internal static string ShortcutExclusionMessage(IReadOnlyList<Diagnostics.ShortcutExclusion> excluded)
    {
        var names = excluded.Take(3).Select(e => e.Shortcut is { } shortcut ? shortcut.Describe() : "不正な登録 (null)");
        var remaining = excluded.Count > 3 ? $"、ほか {excluded.Count - 3} 件" : "";
        return $"{string.Join("、", names)}{remaining}\n詳細は「ログ / 判定理由」で確認できます。";
    }

    /// <summary>
    /// プレリリース版も更新の対象にするか (設定の「プレリリース版も自動で更新する」)。
    /// ダウンロード (Updater) と更新 (Staged・Apply) のどちらも、そのときのこの値で決める。
    /// </summary>
    private bool Prerelease => _engine.Settings.UpdatePrerelease;

    /// <summary>ダウンロード済みの新しい版があれば「更新して再起動」を出し、無ければ隠す。</summary>
    private void ShowUpdateItem()
    {
        var staged = Updater.Staged(Prerelease);
        _updateItem.Visible = staged is not null;
        if (staged is { } shown) _updateItem.Text = $"Meltype {shown.Version} に更新して再起動";
    }

    private void ApplyUpdate()
    {
        // インストーラーが Meltype を終了させてから入れ替え、新しい版を起動する。
        if (!Updater.Apply(Prerelease)) MessageBox.Show("更新を始められませんでした。ログを確認してください。", "Meltype", MessageBoxButtons.OK, MessageBoxIcon.Warning);
    }

    private async void CheckForUpdate()
    {
        var result = await _updater.CheckNowAsync();
        ShowUpdateItem();
        if (Updater.Staged(Prerelease) is { } staged)
        {
            if (MessageBox.Show($"Meltype {staged.Version} に更新できます。今すぐ更新しますか？ (Meltype が再起動します)", "Meltype の更新", MessageBoxButtons.YesNo, MessageBoxIcon.Question) == DialogResult.Yes) ApplyUpdate();
            return;
        }
        MessageBox.Show(result, "Meltype の更新", MessageBoxButtons.OK, MessageBoxIcon.Information);
    }

    private void OnToggleRequested()
    {
        if (_invoker.IsHandleCreated && !_invoker.IsDisposed) _invoker.BeginInvoke(ToggleEnabled);
    }

    private void OnKeyboardModeChanged()
    {
        if (_invoker.IsHandleCreated && !_invoker.IsDisposed) _invoker.BeginInvoke(UpdateStatus);
    }

    // MeltypeRuntime のタイマーのスレッドからも呼ばれる
    private void OnEngineSettingsChanged(Settings previous, Settings next)
    {
        try
        {
            _invoker.BeginInvoke(() =>
            {
                _engine.OnSettingsChanged(previous, next);
                UpdateStatus();
            });
        }
        catch (InvalidOperationException)
        {
            // 終了してハンドルを破棄した
        }
    }

    private void ToggleEnabled()
    {
        _engine.Enabled = !_engine.Enabled;
        // 設定で通知を OFF にしていれば出さない (Windows の通知は音も鳴る)。
        if (_engine.Settings.ShowNotifications) ShowBalloonTip(1500, "PenType", _engine.Enabled ? "PenType を有効にしました" : "PenType を一時停止しました");
    }

    /// <summary>
    /// 不具合の報告の画面 (GitHub のアカウントが無くても報告できる)。実行環境とログを見せ、ログはコピーボタンで、フォームはボタンで開く。
    /// ログは URL に入れない (履歴に残る・長さの上限がある)。
    /// </summary>
    private static void ToggleStartup()
    {
        try
        {
            Startup.Set(!Startup.IsEnabled);
        }
        catch (Exception ex)
        {
            MessageBox.Show($"変えられませんでした。\n\n{ex.Message}", "Meltype", MessageBoxButtons.OK, MessageBoxIcon.Warning);
        }
    }

    private void ToggleAutoUpdate()
    {
        _engine.EditSettings(settings => settings.AutoUpdate = !settings.AutoUpdate);
        _autoUpdateItem.Checked = _engine.Settings.AutoUpdate;
    }

    private void FillProfiles()
    {
        _profileItem.DropDownItems.Clear();
        var settings = _engine.Settings;
        foreach (var name in settings.ProfileNames)
        {
            _profileItem.DropDownItems.Add(new ToolStripMenuItem(name, null, (_, _) => SwitchProfile(name)) { Checked = name == settings.ActiveProfile });
        }
        _profileItem.DropDownItems.Add(new ToolStripSeparator());
        _profileItem.DropDownItems.Add("プロファイルを足す・名前を変える (設定)...", null, (_, _) => SettingsApp.Open());
    }

    private void SwitchProfile(string name)
    {
        if (name == _engine.Settings.ActiveProfile) return;
        _engine.ReplaceSettings(settings => settings.SwitchProfile(name));
        UpdateStatus();
        if (ProfileSwitchMessage(_engine.Settings) is { } message) ShowBalloonTip(1500, "Meltype", message);
    }

    /// <summary>除外警告が待機中なら通常の切替通知を省略し、同じ操作でバルーンを連続して表示しない。</summary>
    internal static string? ProfileSwitchMessage(Settings settings) =>
        settings.ShowNotifications && !Diagnostics.ShortcutExclusions.HasPending
            ? $"プロファイルを「{settings.ActiveProfile}」にしました" : null;

    private void ToggleAutoDetection()
    {
        _engine.EditSettings(settings => settings.AutoDetection = !settings.AutoDetection);
        UpdateStatus();
    }

    private void SetMode(InputMode mode)
    {
        _engine.EditSettings(settings =>
        {
            settings.Mode = mode;
            settings.Enabled = true;
        });
    }

    private void UpdateStatus()
    {
        var settings = _engine.Running;
        var enabled = settings.Enabled;
        var keyboard = settings.Mode == InputMode.Keyboard;
        var tsf = settings.Mode == InputMode.Tsf;
        _enabledItem.Checked = enabled;
        _keyboardModeItem.Checked = keyboard;
        _tsfModeItem.Checked = tsf;
        _autoDetectionItem.Checked = settings.AutoDetection;
        _profileItem.Text = $"プロファイル: {settings.ActiveProfile}";

        var status = !enabled ? "一時停止中"
            : tsf ? "PenType IME (Win + Space で PenType を選んで入力)"
            : _keyboard.Japanese ? "キーボード: 日本語" : "キーボード: 直接入力 (半角/全角 で日本語)";
        _statusItem.Text = status;
        var zenzai = _composition.Runtime.ZenzaiStatus();
        _zenzaiItem.Visible = zenzai is not null;
        if (zenzai is not null) _zenzaiItem.Text = $"Zenzai: {zenzai}";
        var tip = $"PenType — {status}";
        _tray.Text = tip.Length > 63 ? tip[..63] : tip;
    }

    private void ShowKeyCount()
    {
        if (_keyCountForm is { IsDisposed: false })
        {
            _keyCountForm.Activate();
            return;
        }
        _keyCountForm = new KeyCountForm(_engine);
        _keyCountForm.Show();
    }

    /// <summary>
    /// Ctrl+F7: 前面のアプリで選んでいる語を、設定アプリのユーザー辞書の登録欄に入れて開く (読みは変換エンジンで推測)。
    /// 選んでいる語は、Ctrl+C を送ってクリップボードから読む (クリップボードの元の中身は戻す)。
    /// </summary>
    private async void RegisterSelectedWord()
    {
        string? word = null;
        DataObject? saved = null;
        try
        {
            saved = Composition.CompositionService.CopyClipboard();
            Clipboard.Clear();
            Input.KeyInjector.SendShortcut(0x11, 0x43); // Ctrl+C
            for (var i = 0; i < 10 && !Clipboard.ContainsText(); i++) await Task.Delay(30);
            if (Clipboard.ContainsText()) word = Clipboard.GetText().Trim();
        }
        catch (Exception ex)
        {
            Diagnostics.Log.Warn($"選んでいる語を読めませんでした: {ex.Message}");
        }
        finally
        {
            try { if (saved is not null) Clipboard.SetDataObject(saved, copy: true); } catch { }
        }
        // 1 行で短いものだけ (文章を選んでいたら語は入れない)
        if (word is { Length: > 0 and <= 30 } && !word.Contains('\n')) SettingsApp.Open("--add-word", word, _composition.Runtime.GuessReading(word));
        else SettingsApp.Open("--add-word");
    }

    private void ShowLog()
    {
        if (_logForm is { IsDisposed: false })
        {
            _logForm.Activate();
            return;
        }
        _logForm = new LogForm(_engine);
        _logForm.Show();
    }

    private static void OpenDataFolder()
    {
        Directory.CreateDirectory(AppPaths.DataDirectory);
        Process.Start(new ProcessStartInfo("explorer.exe", $"\"{AppPaths.DataDirectory}\"") { UseShellExecute = true });
    }

    /// <summary>インストーラーのアンインストーラーでアンインストールする (確認もアンインストーラーが出す)。</summary>
    private static void Uninstall()
    {
        try
        {
            Process.Start(new ProcessStartInfo(Path.Combine(AppContext.BaseDirectory, "unins000.exe")) { UseShellExecute = true, WorkingDirectory = Path.GetTempPath() });
        }
        catch (Exception ex)
        {
            MessageBox.Show($"アンインストールを始められませんでした: {ex.Message}\nWindows の「設定」→「アプリ」→「インストールされているアプリ」からアンインストールしてください。", "Meltype", MessageBoxButtons.OK, MessageBoxIcon.Warning);
        }
    }

    protected override void ExitThreadCore()
    {
        _exiting = true;
        Diagnostics.ShortcutExclusions.Added -= OnShortcutExcluded;
        _engine.SettingsChanged -= OnEngineSettingsChanged;
        _engine.ToggleRequested -= OnToggleRequested;
        _tipServer.Dispose();
        _engine.Keyboard = null;
        _keyboard.Dispose();
        Config.LearningSaves.FlushAll();
        _composition.Dispose();
        _logForm?.Close();
        _welcomeForm?.Close();
        _updater.Dispose();
        _hotkey.Dispose();
        _registerHotkey.Dispose();
        _tray.Visible = false;
        _tray.Dispose();
        _invoker.Dispose();
        base.ExitThreadCore();
    }

    private sealed class HotkeyWindow : NativeWindow, IDisposable
    {
        private const int WM_HOTKEY = 0x0312, Id = 1;
        private const uint MOD_ALT = 0x0001, MOD_CONTROL = 0x0002, MOD_SHIFT = 0x0004, MOD_NOREPEAT = 0x4000, VK_F12 = 0x7B;
        private readonly Action _pressed;

        // 一時停止 / 再開。他のアプリと衝突したら順に次の候補を試す。
        public static readonly (uint Modifiers, uint Key, string Name)[] ToggleKeys =
        [
            (MOD_CONTROL | MOD_ALT, VK_F12, "Ctrl+Alt+F12"),
            (MOD_CONTROL | MOD_ALT, 0x7A, "Ctrl+Alt+F11"),
            (MOD_CONTROL | MOD_ALT | MOD_SHIFT, 0x41, "Ctrl+Shift+Alt+A"),
            (MOD_CONTROL | MOD_ALT, 0x13, "Ctrl+Alt+Pause"),
        ];

        // 選んでいる語をユーザー辞書に登録する (Microsoft IME の単語の登録と同じ Ctrl+F7)
        public static readonly (uint Modifiers, uint Key, string Name)[] RegisterWordKeys =
        [
            (MOD_CONTROL, 0x76, "Ctrl+F7"),
            (MOD_CONTROL | MOD_ALT, 0x76, "Ctrl+Alt+F7"),
        ];

        /// <summary>設定「一時停止 / 再開のホットキー」(Ctrl+Alt+F10 など) を先頭の候補にする。読めなければ組み込みの候補だけ。</summary>
        public static (uint Modifiers, uint Key, string Name)[] WithCustom(string? setting, (uint Modifiers, uint Key, string Name)[] defaults)
        {
            var custom = Meltype.Input.KeyShortcut.ParseList(setting).Take(1)
                .Select(shortcut => (
                    (shortcut.Ctrl ? MOD_CONTROL : 0u) | (shortcut.Alt ? MOD_ALT : 0u) | (shortcut.Shift ? MOD_SHIFT : 0u) | (shortcut.Win ? 0x0008u : 0u),
                    (uint)shortcut.Vk,
                    setting!.Trim()))
                .ToArray();
            return [.. custom, .. defaults];
        }

        public string? Name { get; }

        public HotkeyWindow(Action pressed, (uint Modifiers, uint Key, string Name)[]? candidates = null, string purpose = "一時停止/再開")
        {
            _pressed = pressed;
            CreateHandle(new CreateParams { Caption = "Meltype Hotkey" });
            foreach (var (modifiers, key, name) in candidates ?? ToggleKeys)
            {
                if (!RegisterHotKey(Handle, Id, modifiers | MOD_NOREPEAT, key)) continue;
                Name = name;
                Diagnostics.Log.Info($"{purpose}のホットキー: {name}");
                return;
            }
            Diagnostics.Log.Warn($"{purpose}のホットキーを登録できませんでした (候補がすべて他のアプリで使用中)。");
        }

        protected override void WndProc(ref Message m)
        {
            if (m.Msg == WM_HOTKEY && m.WParam.ToInt32() == Id) _pressed();
            base.WndProc(ref m);
        }

        public void Dispose()
        {
            UnregisterHotKey(Handle, Id);
            DestroyHandle();
        }

        [DllImport("user32.dll", SetLastError = true)] private static extern bool RegisterHotKey(IntPtr hwnd, int id, uint modifiers, uint key);
        [DllImport("user32.dll", SetLastError = true)] private static extern bool UnregisterHotKey(IntPtr hwnd, int id);
    }
}
