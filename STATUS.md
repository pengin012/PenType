# 開発状況 — Alpha v6.0

Alpha v6.0（`6.0.0-alpha.1`）はBeta前のプレリリースです。Apple Silicon向けDMGとAndroid向けAPKを公開しています。Windows x64は別リリースのコミュニティ試用版です。 [配布ファイルとSHA-256](https://github.com/pengin012/PenType/releases/tag/v6.0.0-alpha.1)

| 対象 | v6.0で確認した内容 |
| --- | --- |
| 共通コア | テスト1,183件 |
| macOS | Swiftテスト37件、入力チェック44件、Apple Silicon DMGの整合性と同梱アプリの署名 |
| Android | 単体テスト、Android 15エミュレーターでの再実行8件、APKの両ABIと署名、ARM64の16 KiB整合性 |

配布ファイルと同じバージョンをビルドする場合は、リポジトリの `v6.0.0-alpha.1` タグを使用します。

## macOSビルドに必要なもの

- macOS 14 以降、Swift 6.1 以降を含む Xcode または Command Line Tools
- .NET 11 SDK
- 対応アーキテクチャの Mozc ヘルパー `meltype_mozc_helper` と `MOZC-LICENSE.txt`、`MOZC-CREDITS.html` を `upstream/meltype/native/mozc/bin/mac/` に配置

ヘルパーは Meltype の [macOS ビルド手順](https://github.com/yksr-melt/Meltype/blob/ba489320e28518cbcc79dabd41b3f46dcddafeb7/mac/README.md#ビルドする) に従い、対応する新しい main の Actions 成果物から用意するか、固定された Mozc ソースからビルドしてください。Meltype 1.7.1 以前のヘルパーは現在の辞書プロトコルに対応していません。成果物のライセンスファイルも必ず同じ成果物から取得してください。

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

ビルド済みの 2 つのアプリは `upstream/meltype/mac/build/` に作られます。既定では Zenzai をダウンロードしません。ローカルモデルの取り込みを試す DMG は、`PENTYPE_WITH_LLAMA_RUNNER=1 bash mac/build.sh --no-install` で作成できます。SHA-256 を検証した llama-server を同梱し、モデルは利用者が選びます。

## インストールと更新

macOS向けの専用DMGは、配布ページから入手するか、ソースから作成できます。ビルド済みのアプリがある状態で `upstream/meltype` から `bash mac/package-pentype-test.sh` を実行すると、`mac/build/` に保存されます。DMG を開いて「Install PenType」を起動し、「インストール」を選びます。その後、画面の案内に従ってキーボード設定で PenType を追加してください。現在の入力ソースは維持されます。この開発パッケージはアドホック署名で、Apple の公証はありません。

上記の検査が成功した後、`upstream/meltype` から次を実行します。

```sh
bash mac/install-pentype-test.sh
```

`~/Library/Input Methods/PenType.app` と `~/Applications/PenType Settings.app` に配置します。どちらかが既に存在する場合は上書きせず停止します。システム設定 → キーボード → 入力ソース → 編集 → 追加 → 日本語から PenType を選んでください。表示されない場合はログアウト後に再ログインします。入力ソースの切り替えは手動です。登録が保留と表示された場合、登録 API の成功だけでは追加画面への表示は保証されません。ログアウト・再ログイン後も表示されなければ調査が必要です。

既に PenType を利用している場合は、DMG の「更新…」を選ぶか、コマンドに `--upgrade` を追加します。PenType のバンドルを確認して入れ替え、登録に失敗した場合は旧版に戻します。新版を入力メニューに反映するにはログアウトして再ログインします。

削除するときは別の入力ソースを選び、システム設定で PenType を入力ソースから外してから上記の 2 つのアプリを削除してください。設定・学習データは別途、`~/Library/Application Support/PenType` に残ります。設定アプリの「情報」で実際の保存先を確認できます。

## 確認中の問題

- 一部の macOS では、入力メソッドが API 上で検出・有効と表示されても、入力ソースの追加画面に現れず、選択がエラーになることがあります。表示と選択が実際に成功するまで、利用可能と判断しません。

## Android の開発

Android 版は元の QWERTY 試作を基にしています。アプリ ID は `io.github.pengin012.pentype`（デバッグ版は `.debug` 付き）です。表示名とアイコンを PenType に変更し、入力ソースとバックアップ設定をテストしています。ネットワーク権限（Zenzai の 127.0.0.1 通信のための INTERNET）は APK のビルド後にも検証します。

Linux x86_64 上で Android SDK、NDK 28.2.13676358、JDK 17、.NET 11 と Python を用意し、`upstream/meltype` で次を実行します。Mozc のビルドは依存物をネットワークから取得します。

```sh
bash android/tools/build-mozc.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash android/tools/build-meltype-native.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash android/tools/build-llama-server-android.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash android/tools/build-openssl-android.sh
(cd android && bash ./gradlew :app:testDebugUnitTest :app:assembleDebug)
```

公開APKはデバッグ署名です。物理端末での動作と正式配布用署名は確認が残っています。 [Androidの初回設定と更新](upstream/meltype/android/README.md) · [Android CI](https://github.com/pengin012/PenType/actions/workflows/android-alpha.yml)

「Tuner」では、読み・候補の検索、学習待ちの絞り込み、個別削除・一括削除、学習のオン・オフができます。同じ変換を2回選び直すと学習が有効になります。

## Windows x64 の試用

Alpha v6.0の配布にはmacOSとAndroidが含まれます。Windows x64用のセットアップ・IME・ZIPは、外部開発者によるコミュニティ試用版にあります。 [Windows x64コミュニティ試用版](https://github.com/pengin012/PenType/releases/tag/v4.0.0-alpha.3.community.1)

## デスクトップのモデル設定

設定アプリの「モデル」では Mozc のみ、同梱の Zenzai、取り込んだ GGUF を選べます。「セキュリティ」でローカルモデルを許可すると、GGUF を複数登録できます。任意の `llama-server` を実行する許可は別のスイッチです。試験設定の「追加モデル」では、主モデルと別のモデルに同じ読みを依頼し、文節が合う候補を追加します。GGUF の取り込みはファイル形式の目印を検査し、SHA-256 を表示します。対応しているモデルかどうかは実行時に決まります。

配布元が SHA-256 を公開している場合は、「モデル」に入力するとファイル全体の一致を確認してから取り込めます。「セキュリティ」で、新規の取り込みすべてに SHA-256 を必須にできます。
「選んだモデルの SHA-256 を再確認する」では、主モデルと追加モデルのファイルを、取り込み時に保存した値と照合できます。

同梱されていないランナーを使う場合は、信頼できる `llama-server` を用意して「変換」でパスを選びます。旧版のモデルパスを使っていた場合は、「モデル」から改めて取り込んでください。Android でも設定の「モデル」で GGUF を取り込むと Zenzai（端末内の llama-server によるローカル AI 変換）を使えます。既定は Mozc のみで、モデルは同梱しません。llama-server はビルド時に NDK で作り、ネイティブライブラリとして APK の lib/ に入れて nativeLibraryDir から実行します。

「セキュリティ」のプライバシーモードを有効にすると、学習と入力欄ごとのモード記憶を止め、周辺テキストを使わず Mozc で変換します。有効中に始めた未確定入力は、確定前に設定を戻しても同じ扱いです。

Apple Silicon 上で `llama.cpp b11719` と `zenz-v3.2-small`、`zenz-v3.2-xsmall` の Q5_K_M を使い、両方を起動した状態で 5 件の読みを試しました。初回の変換要求は 0〜1 ms で戻り、両モデルの応答は 68〜88 ms でそろいました。この測定はモデルが起動済みで、テスト用 Mozc を併用した場合の値です。

## Windows x64 ポータブル版の検証

展開したフォルダーの `PenType.exe` を起動し、通知領域の PenType メニューから設定と入力の有効化を操作します。初回は一時停止で起動します。この試作では変換ボックスから入力します。Windows の入力ソースとして登録する TSF 版は別の段階です。

ソースから作る場合は Windows 上で `native/mozc/Build-MozcHelper.ps1` を実行し、PowerShell 7 で `packaging/Build-PenTypePortable.ps1 -Output PenType-preview.zip` を実行します。Windows の CI でも同じ自己テストを実行して ZIP を作ります。

## Windows x64 セットアップ

Windows x64 のセットアップは、検証済みの PenType ポータブル ZIP から `upstream/meltype/packaging/Build-PenTypeSetup.ps1` で作成します。現在のユーザーのアプリ領域に配置し、起動はスタートメニューから行います。インストールと削除で入力方式を切り替えません。設定と辞書はアプリの `data` フォルダーに残ります。

## 未完了

- クリーンなmacOSでの初回入力ソース登録、各macOSバージョンや実アプリでの入力、配布用署名と公証。
- Android実機での入力・外観確認、正式配布用APK署名。
- 全ネットワーク経路の監査、設定画面の旧名称・説明の整理。
- Mozkey 機能の移植、プライベートモードやテーマの改善。
- 成果物に含まれる依存物・辞書・モデルの再配布条件の個別確認。
