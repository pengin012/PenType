# PenType — Alpha v3.0

PenType は、Meltype を基盤に、プライバシーを重視する日本語入力を目指す開発プロジェクトです。Alpha v3.0 は macOS 14 以降と Android 向けの開発版です。日常利用や配布向けの完成版ではありません。Windows・Linux はこの版の検証対象外です。

交流・フィードバック: [PenType Discord サーバー](https://discord.gg/GZjswwV8kG)

macOS では入力ソース ID、アプリ名、データ保存先を Meltype と分離しています。初回テスト用インストーラーは既存のアプリを上書きせず、入力ソースを自動で切り替えません。既存の Meltype と同時に使う場合の全動作はまだ確認できていません。

## ビルドとテスト

[開発状況と手順](STATUS.md) を参照してください。Xcode（Swift 6.1 以降）、.NET 11 SDK と対応する Mozc ヘルパーが必要です。テスト用インストールには `mac/install-pentype-test.sh` を使います。インストール前に内蔵の自己テストを実行できます。

既定のビルドは Mozc のみです。Zenzai を試す場合は `PENTYPE_WITH_ZENZAI=1` を付けてビルドします。通常入力での GitHub 照会、Discord 連携、旧更新経路、入力文字のログ記録は無効化しています。全通信経路の監査は完了していません。

## Android

Android 版は Meltype の試作を基に、PenType 専用のアプリ ID・名称・アイコンへ分離した初期開発版です。実機での基本的な入力を検証しています。縦画面のキーボードは高さを抑えた表示です。設定の「言語」でフリック入力を選ぶと、日本語と英字の両方がフリック配列になります。かなキーを長押しするかフリックすると入力方向の案内が表示されます。背景画像は「設定」から選択・解除できます。フリック入力中も日英自動判定が働くため、英語候補が混ざることがあります。ビルドには Linux x86_64、Android SDK/NDK、JDK 17、.NET 11 が必要です。手順は [開発状況](STATUS.md) を参照してください。

## 出典とライセンス

ソースの基盤は [Meltype](https://github.com/yksr-melt/Meltype) の `ba489320e28518cbcc79dabd41b3f46dcddafeb7`（GPL-3.0-or-later）です。著作権表示とライセンス文は保持しています。辞書などの条件は [第三者通知](upstream/meltype/THIRD-PARTY-NOTICES.md) を参照してください。

[Mozkey](https://github.com/koyasi777/mozkey) の数字表記を守る方針を参考に、入力した数字が Zenzai の補正で変わる場合は Mozc の候補を使います。加えて、明示した技術記号を Zenzai が変更する場合も Mozc の候補を使います。Mozkey 自体を組み込んだものではなく、その他の機能の統合は未完了です。
