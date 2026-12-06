# PenType for Android

Android 8.0 以降で動作する日本語入力です。試用 APK は [PenType の Android ビルド](https://github.com/pengin012/PenType/actions/workflows/android-alpha.yml) の成功した実行にある `pentype-android-debug` から取得できます。

## 初回設定

PenType を起動し、「PenTypeを有効にする」で Android の入力方法一覧に追加します。「PenTypeを選択する」を押して入力方法を切り替えます。「言語」で QWERTY またはフリックを選び、下の試し打ち欄で入力を確認します。

- かなの「゛小」は、左で濁点、右で半濁点、上で小文字になります。「っ」は「つ」の直後に「゛小」を上へフリックします。
- `ABC` で英字フリックに切り替わります。電話式の各英字キーを下にフリックするか、`123` でテンキーを開いて数字を入力します。
- 「設定 → キーボードの外観」で、高さ・幅・間隔・文字サイズをプレビューしながら調整できます。「設定 → テーマ」で、リキッドガラスを背景とボタンに別々に適用できます。背景とボタンで透明度・縁の光・屈折の強さを個別に調整できます。外観は、配色（カスタム色は #RRGGBB）、キーの角丸、候補の文字サイズ、キーの補助ラベルも変更できます。「゛小」を下にフリックすると「っ」を1動作で入力でき、「つ」の直後は「゛小」を1回タップしても小さくできます。Android 13 以降では PrismalAGSL のシェーダーを使い、それ以前の端末ではグラデーションを表示します。
- 「ユーザー辞書」では、たとえば「ぺんたいぷ」の読みで「PenType」を候補に追加できます。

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
