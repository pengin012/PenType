// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.core

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant

/**
 * 学習した変換の 1 件。[active] は今有効になっているか (2 回目を待っている語は false)。
 * [usedMillis] は最後に選んだ時刻 (エポックミリ秒。読めなければ 0)。
 */
data class LearnedConversion(val reading: String, val text: String, val usedMillis: Long, val active: Boolean)

/**
 * 頼みの後の学習した変換。[entries] は新しく使ったものから (読めなければ null)、[error] はできなかった理由 (できたら null)。
 * 理由は Core が作る文で、Windows・Mac・Linux の設定アプリと同じ。
 */
data class LearningResult(val entries: List<LearnedConversion>?, val error: String?)

/**
 * Core の学習した変換 (データフォルダの conversions.json) の一覧・忘れる・すべて消す。読み書きと検査は Core
 * (LearningRequests・LearningData) がし、ここは頼みを JSON で渡して答えを読むだけ。
 * ほかのプロセス (キーボード) が書き換えたファイルは、Core が更新時刻を見て読み直す。
 */
object CoreLearning {
    fun list(context: Context) = request(context, JSONObject().put("op", "list"))

    fun forget(context: Context, reading: String) =
        request(context, JSONObject().put("op", "forget").put("reading", reading))

    /** 選び直した変換の学習だけをすべて消す (英字・かなの学習や予測変換の語句は残す)。 */
    fun clear(context: Context) = request(context, JSONObject().put("op", "clear"))

    private fun request(context: Context, request: JSONObject): LearningResult {
        val response = try {
            NativeApi.learning(
                coreDataDirectory(context.applicationContext).absolutePath.encodeToByteArray(),
                request.toString().encodeToByteArray(),
            )?.decodeToString()
        } catch (_: LinkageError) {
            null
        }
        return response?.let(::parse) ?: LearningResult(null, UNAVAILABLE)
    }

    private fun parse(text: String): LearningResult? = try {
        val json = JSONObject(text)
        val entries = json.optJSONArray("entries")?.let { array ->
            (0 until array.length()).map { i ->
                val entry = array.getJSONObject(i)
                LearnedConversion(
                    entry.getString("reading"),
                    entry.getString("text"),
                    entry.optString("used").let { used ->
                        runCatching { Instant.parse(used).toEpochMilli() }.getOrDefault(0L)
                    },
                    entry.optBoolean("active", true),
                )
            }
        }
        LearningResult(entries, if (json.isNull("error")) null else json.getString("error"))
    } catch (_: JSONException) {
        null
    }

    /** Core を呼べなかったときの理由。 */
    const val UNAVAILABLE = "学習データを読み書きできませんでした。"
}
