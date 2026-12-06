# PenType for Android

Alpha v6.0の試用APKはAndroid 8以降のarm64・x86_64向けです。Beta前のデバッグ署名版です。 [APKとSHA-256](https://github.com/pengin012/PenType/releases/tag/v6.0.0-alpha.1)

## インストールと更新

1. APKを開いてインストールし、PenTypeの「PenTypeを有効にする」でAndroidの入力方法一覧に追加します。
2. 「PenTypeを選択する」から切り替え、「言語」でQWERTYかフリックを選びます。試し打ち欄で入力を確認できます。

同じアプリIDと署名のAPKは上書き更新できます。別の署名の試用ビルドが入っている場合はAndroidが更新を拒否します。アンインストールすると、そのビルドの端末内設定や学習データが消えます。

## フリックと外観

- 「゛小」を下へフリックすると「っ」を1動作で入力できます。「つ」の直後なら「゛小」を1回タップしても「っ」になります。直前のかなには、左で濁点、右で半濁点、上で小文字を付けます。
- 「ABC」と「かな」で配列を切り替えます。通常の入力欄では最後に選んだかな・英字を引き継ぎます。英字キーは下フリックで数字を入力でき、「123」でテンキーを開けます。
- 「設定 → 外観と入力」で、背景とボタンのガラスを別々に切り替え、透明度・縁の光・屈折を調整できます。配色、キーの角丸、候補の文字サイズ、高さ・幅・間隔、補助ラベルも変更できます。
- Android 13以降ではAGSLのガラス描画を使い、それ以前はグラデーションで表示します。

「Tuner」は学習した変換の検索・絞り込み・削除、「ユーザー辞書」は単語の手動登録に使います。

## 入力データ

「プライバシーモード」をオンにすると、入力を学習せず、カーソル周辺の本文も読み取りません。周辺の本文を使うかどうかは単独でも設定できます。IME にパスワード欄として伝えられた入力は、変換コアを経由せず入力先へ渡します。Android の `INTERNET` 権限は、同梱の llama-server と端末内（`127.0.0.1`）で通信するために使います。入力内容を外部へ送りません。

「PenType について」からソースの出典と、Mozc、辞書、.NET などの同梱通知を読めます。[出典とライセンス](../../../NOTICES.md)

## ビルド

JDK 17、Android SDK 36、NDK 28.2.13676358、.NET 11 SDK、Python 3 が必要です。Android 用の変換ライブラリ、共通コア、端末内の Zenzai に必要な llama-server と OpenSSL を先に組み立てます。

```sh
bash tools/build-mozc.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash tools/build-meltype-native.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash tools/build-llama-server-android.sh
ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358" bash tools/build-openssl-android.sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

APK は `app/build/outputs/apk/debug/app-debug.apk` に生成されます。試用版の ID は `io.github.pengin012.pentype.debug` です。Android の上書き更新には同じ署名鍵が必要です。GitHub Actions のデバッグ署名は実行間で同一とは限りません。

Android 実装の出発点は ninjin0802 さんの試作です。[試作 PR](https://github.com/yksr-melt/Meltype/pull/621) · [Meltype への統合 PR](https://github.com/yksr-melt/Meltype/pull/1149)
