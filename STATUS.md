# 開発状況 — Alpha v5.0

macOS・Android・Windows x64 の試用ビルドを開発しています。ビルドの入口は [README の試用ビルド](README.md#試用ビルド) にあります。

## Alpha v5.0 の変更

`5.0.0-alpha.3` は Beta 前の開発版です。デスクトップで2つのモデルを使うときの候補選択を更新しました。

- `5.0.0-alpha.2` では、macOS の入力メニュー、Windows の入力方式と通知領域、Linux の入力方式・設定ランチャーに PenType のマークを使います。デスクトップ共通設定、macOS・Windows の候補窓、Android の設定とキーボードは青緑を使ったライト・ダーク配色になりました。
- Android のかな・英字・記号をフリックで入力できます。選択中の変換候補を強調し、一覧の更新中に押していた位置で別の候補が確定しないようにしました。
- 共通の入力判定で「げつ」「あつ」の途中を英単語として切り出さないようにし、英字の `onvif` を維持します。Mozc には「三千円」「圧」を追加しました。Mozc での比較では、期待がある1,826例のうち正解が1,803件から1,808件に増え、従来の正解例に悪化はありませんでした。
- 日常利用の判定には、Android の実機、macOS の入力ソースの登録と選択、Windows の実アプリでの対話入力を確認する必要があります。下記の Alpha v4.0 のビルドは従来の試用版です。

## 必要なもの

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

Alpha v5.0 の開発版では、macOS 向けの専用 DMG も作れます。ビルド済みのアプリがある状態で `upstream/meltype` から `bash mac/package-pentype-test.sh` を実行すると、`mac/build/` に保存されます。DMG を開いて「Install PenType」を起動し、「インストール」を選びます。その後、画面の案内に従ってキーボード設定で PenType を追加してください。現在の入力ソースは維持されます。この開発パッケージはアドホック署名で、Apple の公証はありません。

上記の検査が成功した後、`upstream/meltype` から次を実行します。

```sh
bash mac/install-pentype-test.sh
```

`~/Library/Input Methods/PenType.app` と `~/Applications/PenType Settings.app` に配置します。どちらかが既に存在する場合は上書きせず停止します。システム設定 → キーボード → 入力ソース → 編集 → 追加 → 日本語から PenType を選んでください。表示されない場合はログアウト後に再ログインします。入力ソースの切り替えは手動です。登録が保留と表示された場合、登録 API の成功だけでは追加画面への表示は保証されません。ログアウト・再ログイン後も表示されなければ調査が必要です。

既に PenType を利用している場合は、DMG の「更新…」を選ぶか、コマンドに `--upgrade` を追加します。PenType のバンドルを確認して入れ替え、登録に失敗した場合は旧版に戻します。新版を入力メニューに反映するにはログアウトして再ログインします。 旧アイコンが表示される場合も、更新後にログアウトして再ログインしてください。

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

GitHub Actions の [Android alpha build](https://github.com/pengin012/PenType/actions/workflows/android-alpha.yml) は、デバッグ APK の生成・テスト・識別子・権限を検証して成果物に保存します。[Alpha.8 の検証](https://github.com/pengin012/PenType/actions/runs/47427418377) では Android 15 の仮想端末で「っがぱb29」が入力欄に届くこと、右手側への配置、長押しガイドの表示条件を確認しました。パスワード欄とプライバシーモードの通常欄でも、入力できることと、アプリに前後のテキストや選択範囲を要求しないことを確認しました。リリース用の署名と実機での動作は別途確認が必要です。

## Windows x64 の試用

1. [Alpha.3 の Actions 実行](https://github.com/pengin012/PenType/actions/runs/47423661038) から `pentype-windows-portable` を取得します。中の ZIP をフォルダーごと展開し、`PenType.exe` を起動します。インストーラーを使う場合は `pentype-windows-setup` を取得します。
2. 通知領域の PenType から設定を開くか、入力を有効にして変換ボックスで試します。初回起動時は一時停止になっています。
3. Windows の入力方式として使う場合は、**本体と同じ Actions 実行**の `pentype-windows-ime` を取得し、追加セットアップを実行します。Windows の「時刻と言語」→「言語と地域」で日本語に PenType を追加し、通知領域で「PenType IME」を選んでから Win + Space で切り替えます。

Alpha.3 は、CI でインストール・アンインストール、辞書の保持、IME の登録・解除を確認しました。ポータブル版と追加 IME の DLL のハッシュも一致しています。実際の Windows アプリへの対話的な入力は確認中です。[Alpha.3 の統合ドラフト](https://github.com/pengin012/PenType/pull/8)

## デスクトップのモデル設定

設定アプリの「モデル」では Mozc のみ、同梱の Zenzai、取り込んだ GGUF を選べます。「セキュリティ」でローカルモデルを許可すると、GGUF を複数登録できます。任意の `llama-server` を実行する許可は別のスイッチです。試験設定の「追加モデル」では、主モデルと追加モデルに同じ読みと文脈を並行して渡します。追加モデルの答えだけが Mozc の候補で全文を作れるときは、それを優先します。追加モデルが読みをそのまま返した場合は順位を上げません。根拠が同じときは主モデルの順序を維持し、文節が合う別の答えは候補に加えます。追加モデルの返答のために入力を待たせません。GGUF の取り込みはファイル形式の目印を検査し、SHA-256 を表示します。対応しているモデルかどうかは実行時に決まります。

配布元が SHA-256 を公開している場合は、「モデル」に入力するとファイル全体の一致を確認してから取り込めます。「セキュリティ」で、新規の取り込みすべてに SHA-256 を必須にできます。
「選んだモデルの SHA-256 を再確認する」では、主モデルと追加モデルのファイルを、取り込み時に保存した値と照合できます。

同梱されていないランナーを使う場合は、信頼できる `llama-server` を用意して「変換」でパスを選びます。旧版のモデルパスを使っていた場合は、「モデル」から改めて取り込んでください。Android はこの段階では端末内の Mozc を使います。

「セキュリティ」のプライバシーモードを有効にすると、学習と入力欄ごとのモード記憶を止め、周辺テキストを使わず Mozc で変換します。有効中に始めた未確定入力は、確定前に設定を戻しても同じ扱いです。

Apple Silicon 上で `llama.cpp b11719` と `zenz-v3.2-small`、`zenz-v3.2-xsmall` の Q5_K_M を使い、両方を起動した状態で 5 件の読みを試しました。初回の変換要求は 0〜1 ms で戻り、両モデルの応答は 68〜88 ms でそろいました。この測定はモデルが起動済みで、テスト用 Mozc を併用した場合の値です。

## 未完了

- 各 macOS バージョンや実アプリでの入力・共存確認、アンインストールの自動化、配布用署名・公証。
- 全ネットワーク経路の監査、設定画面の旧名称・説明の整理。
- Mozkey 機能の移植、プライベートモードやテーマの改善。
- 成果物に含まれる依存物・辞書・モデルの再配布条件の個別確認。
