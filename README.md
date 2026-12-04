# PenType — Alpha v0.2

Meltype と Mozkey の長所を活かし、プライバシーを重視する日本語 IME の開発プロジェクトです。

**開発初期：インストール・日常使用・配布には適しません。** macOS の入力ソース ID と保存先は分離を進めていますが、インストーラーや一部の名称などに Meltype 由来の設定が残っており、既存の Meltype と衝突する可能性があります。Windows、macOS、Android 向けの完成した PenType やアップデーターはまだありません。

## Alpha v0.2 の検証

macOS の旧インストール・更新・配布経路を直接実行した場合も停止するようにし、既存の Meltype に触れないための自動テストを追加しました。Swift のサービス名の不一致を修正し、GitHub Actions でコア・macOS・安全性のテストを実行します。実機へのインストールには未対応です。

ローカルでの検証方法は [開発状況](STATUS.md) を参照してください。

## 現在の作業

`upstream/meltype` に Meltype のソースを固定して取り込み、通常の入力処理での GitHub 照会と Discord 連携、Windows の旧更新経路を無効化しました。旧設定で有効になっていても、入力文字をログに記録しないようにしています。Zenzai は端末内のループバック HTTP で動作し、入力をプロキシやリダイレクト先へ送らないようにしています。

これは通信が完全に存在しないことを保証する監査済みの成果物ではありません。残存する設定画面や説明は upstream のままです。Mozkey の数字表記を守る方針を参考に、明示的に入力された数字が Zenzai の補正で変わる場合は Mozc の候補を使います。Mozkey のその他の機能の統合は継続中です。

## 出典とライセンス

ソースの基盤は [Meltype](https://github.com/yksr-melt/Meltype) の `ba489320e28518cbcc79dabd41b3f46dcddafeb7`（GPL-3.0-or-later）です。著作権表示とライセンス文は保持しています。辞書などには別のライセンスが適用されます。詳細は [第三者通知](upstream/meltype/THIRD-PARTY-NOTICES.md) を参照してください。

統合候補の [Mozkey](https://github.com/koyasi777/mozkey) は `ba398762010647a2f564801d574d3fdffa395470` を調査しました。Mozc 由来の BSD 条項のほか、辞書やモデルにそれぞれ条件があります。採用時には部品ごとに出典と条件を確認し、必要な表示を同梱します。
