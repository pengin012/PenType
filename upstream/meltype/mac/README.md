# PenType for macOS

PenType の入力ソースはキーボード設定で選べます。ユーザー辞書、変換モデル、プライバシーは「PenType Settings」で管理します。

[GitHub の macOS 試用ビルド](https://github.com/pengin012/PenType/actions/workflows/macos-alpha.yml) の成功した実行から、Apple Silicon は `pentype-macos-arm64`、Intel は `pentype-macos-x86_64` を取得できます。DMG と SHA-256 が入っています。試用版はアドホック署名です。

## 試用する

1. Mac の CPU に合う DMG を開き、「Install PenType」を起動します。
2. 「検証」でパッケージをチェックし、「インストール」または「更新」を選びます。
3. システム設定の「キーボード」で入力ソースを編集します。「日本語」から PenType を追加し、メニューバーで切り替えます。

入力設定と辞書の保存先は `~/Library/Application Support/PenType` です。「PenType について」の「データフォルダーを開く」から確認できます。

## ビルドと動作確認

macOS 14 以降、Xcode、.NET 11 SDK が必要です。Mozc ヘルパーと通知ファイルの用意、ディスクイメージの作り方は [PenType のビルド手順](../../../STATUS.md) にあります。

このディレクトリで `swift test` を実行すると、キーの対応、候補表示、ユーザー辞書の取り込みなどを確認できます。ビルド済みパッケージと同じ構成を検査するときは `bash install-pentype-test.sh --verify` を実行します。

## ソースと出典

入力処理の共通部分は `../src/Meltype.Core`、macOS の入力画面は `Sources/MeltypeIME`、設定アプリは `../src/Meltype.Settings` にあります。元の実装やヘルパー取得の履歴は [Meltype の開発資料](https://github.com/yksr-melt/Meltype/tree/ba489320e28518cbcc79dabd41b3f46dcddafeb7/mac) を参照してください。[PenType のライセンスと出典](../../../NOTICES.md)
