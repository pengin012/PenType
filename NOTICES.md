# PenType の出典と同梱ライセンス

PenType は日本語と英語を入力するオープンソース IME です。
[対応ソース、変更履歴、ビルド手順](https://github.com/pengin012/PenType)

- **ソフトウェア本体**は GPL-3.0-or-later です。ライセンス全文は同梱の `LICENSE` にあります。
- **Meltype** のソースを基盤にしています。基準コミットは `ba489320e28518cbcc79dabd41b3f46dcddafeb7` です。Copyright (C) 2026 雪代 / Yukishiro (@yksr_melt / @yksr-melt) および Meltype Contributors。[Meltype](https://github.com/yksr-melt/Meltype)
- **Mozkey** から数字表記を維持する設計を参考にしています。現行のビルドは変換エンジンとして Mozc を使用します。[Mozkey](https://github.com/koyasi777/mozkey)
- **Mozc** のエンジンは BSD-3-Clause です。辞書と組み込み依存関係の通知も配布ファイルにあります。Android では `MOZC_NOTICES.txt`、macOS と Windows では Mozc フォルダーの `MOZC-LICENSE.txt` と `MOZC-CREDITS.html` を参照してください。[Mozc](https://github.com/google/mozc)
- **共通コアの辞書・配列表**には個別の条件があります。JMdict 由来の辞書と日本語ウィクショナリー由来の語義には CC BY-SA 4.0 が適用されます。引き継いだ通知は Android では `CORE-THIRD-PARTY-NOTICES.md`、デスクトップでは `THIRD-PARTY-NOTICES.md` です。
- **benizara** 由来のかな配列と AZIK の表には MIT License が適用されます。Copyright (c) 2018 綾木健一郎。Android と macOS の配布物に `benizara-MIT.txt` を収録しています。
- **追加のモデル**は配布元ごとにライセンスが異なります。llama.cpp を同梱した macOS ビルドでは `zenzai/LICENSE-llama.cpp.txt` を参照してください。

同梱内容は OS とビルド構成で異なります。[Android 固有の通知](https://github.com/pengin012/PenType/blob/main/upstream/meltype/android/THIRD-PARTY-NOTICES.md)

## 改変について

PenType は Meltype のソース（基準コミット `ba489320e28518cbcc79dabd41b3f46dcddafeb7`、2026-12-04 時点）を改変したものです。
主な改変：アプリ名・入力ソース ID・アプリ ID の PenType への変更、Android フリッククライアントの追加・改善、プライバシーモードとローカルモデル管理の追加、性能改善。改変の全体像は Git の履歴にも残っています。
なお `upstream/meltype/THIRD-PARTY-NOTICES.md` の Meltype という名称とパスは、PenType の配布物では PenType に読み替えてください（例：Meltype.app → PenType.app）。
