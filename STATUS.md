# 開発状況 — Alpha v0.2

## Alpha v0.2 の変更

- macOS の旧インストール・更新・起動補助・配布スクリプトの直接実行を停止。CLI の `--install`・`--all` も準備処理より先に拒否。
- macOS のサービス表示名を PenType に統一し、Swift テストの不一致を修正。
- 隔離した HOME で旧経路が既存ファイルを変更せず停止することを確認するテストと GitHub Actions を追加。

### ローカルで検証する

macOS と .NET 11 SDK、Swift が必要です。IME をインストールしないテストです。

```sh
python3 -m unittest discover -s tests -v
cd upstream/meltype
dotnet run --project src/Meltype.Core.Tests
swift test --package-path mac
```

## 実装済みの初期変更

- Meltype のソースを固定して取り込み、元のライセンス・通知を保持。
- 通常入力での GitHub 照会、Discord 連携、Windows 内蔵更新、自動起動時の旧更新適用を無効化。
- 端末内のループバック HTTP による Zenzai 補正を復元。プロキシと HTTP リダイレクトを無効化。
- Mozkey の方針を参考に、入力した数字が変わる Zenzai 補正を採用せず Mozc へ戻す。
- 入力文字のログ記録を旧設定にかかわらず無効化。
- macOS の入力ソース・設定アプリ・サービスの ID、データ保存先、Zenzai のプロセス記録先を分離。旧 AutoIME データを自動移動しない。
- 旧 macOS インストーラーの入口 `mac/install.sh` を停止し、`mac/build.sh` はインストールしない。個別のインストール・更新用スクリプトも停止。

## 未完了

- macOS のアプリ名、インストール先、インストーラー、署名の分離と実機での共存確認。Windows・Android の登録識別子と保存先の分離。
- 全経路のネットワーク監査と、Android のマニフェストを含む配布物の検証。
- 独立した署名検証付き更新アプリ、Mozkey 機能の移植、プライベートモードの検証・改善、テーマ機能。
- Android のフリック入力、各 OS の実機試験。
- ビルド成果物ごとの依存物・辞書・モデルのライセンス台帳と再配布確認。

upstream の説明や設定項目は現時点の動作と一致しないものがあります。実機へのインストールは識別子と保存先の分離、および安全性の検証後に行ってください。
