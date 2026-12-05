// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.core

import android.content.Context
import org.json.JSONException
import org.json.JSONObject
import java.io.File

/** 取り込んだローカルモデル (GGUF) 1 件。[id] は Core が付けた識別子、[sha256] は取り込み時に測ったもの。 */
data class ImportedModel(val id: String, val name: String, val sha256: String)

/**
 * 頼みの後の取り込んだモデル。[models] は一覧の順 (読めなければ null)、[imported] は取り込んだもの
 * (import のとき)、[verified] は SHA-256 が保存時と一致したか (verify のとき)、[error] はできなかった理由。
 * 理由は Core が作る文で、Windows・Mac・Linux の設定アプリと同じ。
 */
data class ModelLibraryResult(
    val models: List<ImportedModel>?,
    val imported: ImportedModel?,
    val verified: Boolean?,
    val error: String?,
)

/**
 * Core のローカルモデル (データフォルダの models/) の一覧・取り込み・SHA-256 の再確認。読み書きと検査は Core
 * (ModelLibraryRequests・ModelLibrary) がし、ここは頼みを JSON で渡して答えを読むだけ。
 * 取り込みと再確認は時間がかかる (21 MB の写しと SHA-256 の計算) ので、呼び出し側は別スレッドで呼ぶ。
 * 取り込むファイルは、呼び出し側がストレージアクセスフレームワークで選んだものを一時ファイルに写して渡す。
 */
object CoreModelLibrary {
    fun list(context: Context) = request(context, JSONObject().put("op", "list"))

    fun import(context: Context, file: File, name: String, expectedSha256: String?) =
        request(context, JSONObject().put("op", "import").put("path", file.absolutePath).put("name", name)
            .apply { if (!expectedSha256.isNullOrBlank()) put("sha256", expectedSha256) })

    fun verify(context: Context, id: String) =
        request(context, JSONObject().put("op", "verify").put("id", id))

    private fun request(context: Context, request: JSONObject): ModelLibraryResult {
        val response = try {
            NativeApi.modelLibrary(
                coreDataDirectory(context.applicationContext).absolutePath.encodeToByteArray(),
                request.toString().encodeToByteArray(),
            )?.decodeToString()
        } catch (_: LinkageError) {
            null
        }
        return response?.let(::parse) ?: ModelLibraryResult(null, null, null, UNAVAILABLE)
    }

    private fun parse(text: String): ModelLibraryResult? = try {
        val json = JSONObject(text)
        fun entry(obj: JSONObject) =
            ImportedModel(obj.getString("id"), obj.getString("name"), obj.getString("sha256"))
        val models = json.optJSONArray("models")?.let { array ->
            (0 until array.length()).map { i -> entry(array.getJSONObject(i)) }
        }
        ModelLibraryResult(
            models,
            if (json.isNull("imported")) null else entry(json.getJSONObject("imported")),
            if (json.isNull("verified")) null else json.getBoolean("verified"),
            if (json.isNull("error")) null else json.getString("error"),
        )
    } catch (_: JSONException) {
        null
    }

    /** Core を呼べなかったときの理由。 */
    const val UNAVAILABLE = "モデルを読み書きできませんでした。"
}
