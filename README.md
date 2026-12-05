このプロジェクトはMeltypeとMozkeyの基盤や設計思想を取り入れて開発された独立したオープンソースIMEです。両プロジェクトの開発者様およびコントリビューターの皆様に感謝します。
Meltype https://github.com/yksr-melt/Meltype

Mozkey https://github.com/koyasi777/mozkey

# PenType — Alpha v4.0 開発版

PenType は、プライバシーを重視する日本語入力を目指す開発プロジェクトです。Alpha v4.0 では、macOS 14 以降と Android の試用ビルド、Windows x64 のポータブル版を開発しています。

交流・フィードバック: [PenType Discord サーバー](https://discord.gg/GZjswwV8kG)

連絡先メールアドレス: [penginkunpen@gmail.com](mailto:penginkunpen@gmail.com)

## 試用ビルド

| OS | 入手先 |
| --- | --- |
| Android | [Android の Actions](https://github.com/pengin012/PenType/actions/workflows/android-alpha.yml) の `pentype-android-debug` |
| macOS | [macOS の Actions](https://github.com/pengin012/PenType/actions/workflows/macos-alpha.yml) の `pentype-macos-arm64` または `pentype-macos-x86_64` |
| Windows x64 | [検証済みの Alpha.2 試用ビルド](https://github.com/pengin012/PenType/actions/runs/47338315603) · [Alpha.3 の統合ドラフト](https://github.com/pengin012/PenType/pull/8) |

Actions の実行ページ下部にある「Artifacts」から取得できます。インストールと更新は [開発状況と手順](STATUS.md) を参照してください。

macOS では入力ソース ID、アプリ名、データ保存先を Meltype と分離しています。専用インストーラーで新規インストールと既存の PenType の更新ができます。入力ソースの切り替えは手動です。

## ビルドとテスト

[開発状況と手順](STATUS.md) を参照してください。Xcode（Swift 6.1 以降）、.NET 11 SDK と対応する Mozc ヘルパーが必要です。v4.0 開発ビルドは、Finder で開ける専用のインストーラーも作成できます。インストール前に内蔵の自己テストを実行できます。

既定のビルドは Mozc のみです。macOS では `PENTYPE_WITH_LLAMA_RUNNER=1` で、取り込んだ GGUF を動かす llama-server を同梱できます。通常入力での GitHub 照会、Discord 連携、入力文字のログ記録は無効化しています。

デスクトップの設定アプリでは、変換モデルの選択とローカル GGUF の取り込みを行えます。プライバシーモードでは、学習と周辺文脈を止めて Mozc で変換します。モデルの試し方は [開発状況と手順](STATUS.md#デスクトップのモデル設定) を参照してください。

## Android

Alpha v4.0 の開発ビルドでは、フリックのかなを変換エンジンに直接渡します。「゛小」キーは左で濁点、右で半濁点、上で小文字を選べます。「つ」を入力して「゛小」を上にフリックすると「っ」になります。設定の「プライバシー」から学習と周辺テキストの利用を制限できます。

Android の「言語」でフリックを選ぶと、「ABC」と「かな」で切り替えられます。英字は電話のテンキーの位置に並びます。英字キーを下にフリックすると数字が入り、「123」を押すとテンキーが開きます。方向ガイドはキーを長押しすると表示されます。「設定」では方向ガイドのオン・オフ、キーボードの高さ、フリック感度、背景画像とその濃さを調整できます。「言語」と「設定」に試し打ち欄があります。設定の「Tuner」では、学習した変換の一覧と削除、ユーザー学習のオン・オフができます。選び直した変換は、同じものを 2 回選んで初めて最初の候補になります。ビルド手順は [開発状況](STATUS.md) を参照してください。

## 出典とライセンス

ソフトウェア本体は GPL-3.0-or-later です。利用しているプロジェクトと、同梱する変換エンジン、辞書、各 OS の依存関係の出典をまとめています。 [出典とライセンス](NOTICES.md) · [GPL 全文](LICENSE)
