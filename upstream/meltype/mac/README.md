# PenType for macOS

PenType の入力ソースはキーボード設定で選べます。ユーザー辞書、変換モデル、プライバシーは「PenType Settings」で管理します。

## Alpha v6.0を試す

公開DMGはApple Silicon向けです。macOS 14以降に対応し、アドホック署名でAppleの公証は未実施です。 [DMGとSHA-256](https://github.com/pengin012/PenType/releases/tag/v6.0.0-alpha.1)

1. DMGを開いて「Install PenType」を起動します。「検証」を実行し、初めて使う場合は「インストール」、既に使っている場合は「更新」を選びます。
2. 「システム設定 → キーボード → 入力ソース → 編集 → 追加 → 日本語」でPenTypeを追加し、メニューバーの入力メニューで切り替えます。追加画面に出なければログアウトして再ログインし、もう一度確認します。
3. インストールが終わったら、Finderでインストーラーディスクを取り出せます。

クリーンな環境での初回入力ソース登録は確認中です。 [登録と更新の詳細](../../../STATUS.md#インストールと更新)

## 外観を変える

「PenType Settings → 外観」で、ガラスの背景・ボタン、各透明度、縁の光、ガラス効果、背景・候補・選択色・文字色、候補行の角丸・余白・最大幅を調整できます。文字サイズは「表示」にあります。入力プレビューで変換を試せます。

macOS 26以降の候補窓はLiquid Glassを使い、macOS 14・15では半透明の素材を使います。入力設定と辞書は `~/Library/Application Support/PenType` に保存されます。実際の保存先は設定アプリの「PenType について」で確認できます。

## ビルドと動作確認

macOS 14 以降、Xcode、.NET 11 SDK が必要です。Mozc ヘルパーと通知ファイルの用意、ディスクイメージの作り方は [PenType のビルド手順](../../../STATUS.md) にあります。

このディレクトリで `swift test` を実行すると、キーの対応、候補表示、ユーザー辞書の取り込みなどを確認できます。ビルド済みパッケージと同じ構成を検査するときは `bash install-pentype-test.sh --verify` を実行します。

## ソースと出典

入力処理の共通部分は `../src/Meltype.Core`、macOS の入力画面は `Sources/MeltypeIME`、設定アプリは `../src/Meltype.Settings` にあります。元の実装やヘルパー取得の履歴は [Meltype の開発資料](https://github.com/yksr-melt/Meltype/tree/ba489320e28518cbcc79dabd41b3f46dcddafeb7/mac) を参照してください。[PenType のライセンスと出典](../../../NOTICES.md)
