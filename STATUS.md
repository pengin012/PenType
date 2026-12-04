# 開発状況 — Alpha v3.0

macOS と Android 向けの初期テスト版です。実際の入力欄での動作、macOS の入力ソース登録、既存 Meltype との共存は環境により異なるため、テスト結果と未確認項目を区別してください。旧 Meltype 用のインストール・更新・パッケージ用スクリプトは停止したままです。

## 必要なもの

- macOS 14 以降、Swift 6.1 以降を含む Xcode または Command Line Tools
- .NET 11 SDK
- 対応アーキテクチャの Mozc ヘルパー `meltype_mozc_helper` と `MOZC-LICENSE.txt`、`MOZC-CREDITS.html` を `upstream/meltype/native/mozc/bin/mac/` に配置

ヘルパーは Meltype の [macOS ビルド手順](upstream/meltype/mac/README.md#ビルドする) に従い、対応する新しい main の Actions 成果物から用意するか、固定された Mozc ソースからビルドしてください。Meltype 1.7.1 以前のヘルパーは現在の辞書プロトコルに対応していません。成果物のライセンスファイルも必ず同じ成果物から取得してください。

## ビルドとインストール前の検査

リポジトリのルートから実行します。

```sh
python3 -m unittest discover -s tests -v
cd upstream/meltype
dotnet run --project src/Meltype.Core.Tests
swift test --package-path mac
bash mac/build.sh --no-install
mac/build/PenType.app/Contents/MacOS/Meltype --self-test
mac/build/PenType.app/Contents/MacOS/Meltype --check-inputs mac/Resources/InputChecks.tsv
```

ビルド済みの 2 つのアプリは `upstream/meltype/mac/build/` に作られます。既定では Zenzai をダウンロードしません。必要なら `PENTYPE_WITH_ZENZAI=1 bash mac/build.sh --no-install` としてください。Zenzai のモデルと実行ファイルはハッシュを検証します。

## 初回テスト用インストール

上記の検査が成功した後、`upstream/meltype` から次を実行します。

```sh
bash mac/install-pentype-test.sh
```

`~/Library/Input Methods/PenType.app` と `~/Applications/PenType Settings.app` に配置します。どちらかが既に存在する場合は上書きせず停止します。システム設定 → キーボード → 入力ソース → 編集 → 追加 → 日本語から PenType を選んでください。表示されない場合はログアウト後に再ログインします。入力ソースの切り替えは手動です。登録が保留と表示された場合、登録 API の成功だけでは追加画面への表示は保証されません。ログアウト・再ログイン後も表示されなければ調査が必要です。

削除するときは別の入力ソースを選び、システム設定で PenType を入力ソースから外してから上記の 2 つのアプリを削除してください。設定・学習データは別途、`~/Library/Application Support/PenType` に残ります。設定アプリの「情報」で実際の保存先を確認できます。

## 確認中の問題

- 一部の macOS では、入力メソッドが API 上で検出・有効と表示されても、入力ソースの追加画面に現れず、選択がエラーになることがあります。表示と選択が実際に成功するまで、利用可能と判断しません。

## Android の開発

Android 版は元の QWERTY 試作を基にしています。アプリ ID は `io.github.pengin012.pentype`（デバッグ版は `.debug` 付き）です。表示名とアイコンを PenType に変更し、入力ソースとバックアップ設定をテストしています。ネットワーク権限の有無は APK のビルド後にも検証します。

Linux x86_64 上で Android SDK、NDK 28.2.13676358、JDK 17、.NET 11 と Python を用意し、`upstream/meltype` で次を実行します。Mozc のビルドは依存物をネットワークから取得します。

```sh
bash android/tools/build-mozc.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash android/tools/build-meltype-native.sh
(cd android && bash ./gradlew :app:testDebugUnitTest :app:assembleDebug)
```

GitHub Actions の Android alpha build は、デバッグ APK の生成・テスト・識別子・権限を検証し、成功時に一時的な成果物を保存します。デバッグ APK は配布用ではありません。フリック入力と背景画像は実機で基本動作を確認した段階です。フリック入力でも英語候補が混ざる場合があり、端末ごとの動作とリリース署名は引き続き検証が必要です。

## Windows の開発

Windows 版は準備中です。元の Meltype 用のインストール・更新・IME 登録・配布のスクリプト（`Install-Meltype.ps1`、`Build-Package.ps1`、`packaging/` の `install.ps1`・`update.ps1`・`setup-ime.ps1`・`meltype-ime.ps1`・`Meltype.iss`、`native/tip/Register-Tip.ps1`）は、Meltype と識別子を分けるまで、実行しても何も変更せずに止まります。`tests/test_windows_legacy.py` で確認します。

## 未完了

- 各 macOS バージョンや実アプリでの入力・共存確認、更新・アンインストールの自動化、署名・公証、配布物の作成。
- 全ネットワーク経路の監査、設定画面の旧名称・説明の整理。
- Mozkey 機能の移植、プライベートモードやテーマの改善。
- 成果物に含まれる依存物・辞書・モデルの再配布条件の個別確認。
