このプロジェクトはMeltypeとMozkeyの基盤や設計思想を取り入れて開発された独立したオープンソースIMEです。両プロジェクトの開発者様およびコントリビューターの皆様に感謝します。

Meltype https://github.com/yksr-melt/Meltype

Mozkey https://github.com/koyasi777/mozkey

# PenType — Alpha v6.0 開発版

PenType は、プライバシーを重視する日本語入力を目指す開発プロジェクトです。Alpha v6.0 は Beta 前の開発版です。macOS と Android の試用ビルドを GitHub Releases で配布します。

## ダウンロード

**Alpha v6.0（`6.0.0-alpha.1`）はBeta前の試用版です。** DMG・APK・SHA-256は同じリリースページにあります。 [Alpha v6.0の配布ページ](https://github.com/pengin012/PenType/releases/tag/v6.0.0-alpha.1)

| OS | 配布内容 | 手順 |
| --- | --- | --- |
| macOS 14以降 | Apple Silicon向けDMG。アドホック署名でAppleの公証は未実施 | [インストールと更新](upstream/meltype/mac/README.md) |
| Android 8以降 | arm64・x86_64向けデバッグ署名APK | [初回設定と更新](upstream/meltype/android/README.md) |
| Windows x64 | 別リリースのコミュニティ試用版（v4） | [Windows版の配布ページ](https://github.com/pengin012/PenType/releases/tag/v4.0.0-alpha.3.community.1) |

## Alpha v6.0でできること

- **macOS** — 「PenType Settings → 外観」で、候補窓と設定アプリのガラス・透明度・配色を調整できます。候補の文字サイズ、行の角丸や余白も変更できます。macOS 26以降の候補窓はLiquid Glass、macOS 14・15では半透明の素材で表示します。
- **Android** — 「設定 → 外観と入力」で、背景とキー・候補ボタンのガラスを個別に調整できます。配色、角丸、文字サイズ、キー間隔はプレビューに反映されます。フリックはかな・英字の選択を保持し、「゛小」を下にフリックすると「っ」を入力できます。Tunerで学習した変換を検索・絞り込み・削除できます。
- **変換** — 既定は端末内のMozcです。対応するGGUFを取り込むと、端末内でZenzaiも試せます。プライバシーモードでは学習と周辺文脈の利用を止め、Mozcで変換します。 [モデルの設定](STATUS.md#デスクトップのモデル設定)

## 開発とフィードバック

ビルドと検証、macOSの初回登録に関する確認事項は開発状況を参照してください。Alpha v6.0のソースは配布タグから確認できます。 [開発状況と手順](STATUS.md) · [配布タグのソース](https://github.com/pengin012/PenType/tree/v6.0.0-alpha.1)

[不具合報告（GitHub Issues）](https://github.com/pengin012/PenType/issues) · [PenType Discordサーバー](https://discord.gg/GZjswwV8kG)

## 出典とライセンス

ソフトウェア本体は GPL-3.0-or-later です。利用しているプロジェクトと、同梱する変換エンジン、辞書、各 OS の依存関係の出典をまとめています。 [出典とライセンス](NOTICES.md) · [GPL 全文](LICENSE)
