// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.content.Context
import android.content.SharedPreferences
import app.meltype.keyboard.core.CoreConfig
import app.meltype.keyboard.core.coreDataDirectory
import app.meltype.keyboard.input.FlickSensitivity
import app.meltype.keyboard.view.KeyboardHeight
import app.meltype.keyboard.view.GlassStyle
import app.meltype.keyboard.view.FlickAlignment

/**
 * 設定の保存先。値はアプリ専用の領域に残る。
 * キーボードの画面の設定（振動・絵文字）はここ（SharedPreferences）に、Core（Meltype.Core）の設定は
 * ほかの OS と同じ config.json に持つ（[CoreConfig]）。
 */
class Settings(private val context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val core by lazy { CoreConfig(coreDataDirectory(context)) }

    /** 日本語入力時の Space を全角にするか（Core の設定 SpaceWidth。config.json に書く）。次に打つキーから効く。 */
    var japaneseSpaceFullWidth: Boolean
        get() = core.string(CoreConfig.SPACE_WIDTH) == CoreConfig.SPACE_WIDTH_FULL
        set(value) { core.set(CoreConfig.SPACE_WIDTH, if (value) CoreConfig.SPACE_WIDTH_FULL else CoreConfig.SPACE_WIDTH_STANDARD) }

    /** Hides emoji keys/panel when disabled. */
    var emojiEnabled: Boolean
        get() = prefs.getBoolean(KEY_EMOJI_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_EMOJI_ENABLED, value).apply() }

    var hapticEnabled: Boolean
        get() = prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
        set(value) { prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, value).apply() }

    /** ライブ変換（Core の設定 LiveConversion。config.json に書く）。次に打つキーから効く。 */
    var liveConversionEnabled: Boolean
        get() = core.boolean(CoreConfig.LIVE_CONVERSION) ?: LIVE_CONVERSION_DEFAULT
        set(value) { core.set(CoreConfig.LIVE_CONVERSION, value) }

    /** Zenzai（ローカル AI 変換）を使うか（Core の設定 UseZenzai。config.json に書く）。Android は既定 OFF。次に打つキーから効く。 */
    var zenzaiEnabled: Boolean
        get() = core.boolean(CoreConfig.USE_ZENZAI) ?: false
        set(value) { core.set(CoreConfig.USE_ZENZAI, value) }

    /** 取り込んだローカルモデル（GGUF）を許可するか（Core の設定 AllowImportedModels。config.json に書く）。 */
    var allowImportedModels: Boolean
        get() = core.boolean(CoreConfig.ALLOW_IMPORTED_MODELS) ?: false
        set(value) { core.set(CoreConfig.ALLOW_IMPORTED_MODELS, value) }

    /** 主モデルにする取り込んだモデルの ID（Core の設定 ImportedModelId。config.json に書く）。 */
    var importedModelId: String
        get() = core.string(CoreConfig.IMPORTED_MODEL_ID).orEmpty()
        set(value) { core.set(CoreConfig.IMPORTED_MODEL_ID, value) }

    /** 追加モデルにする取り込んだモデルの ID（Core の設定 SecondaryModelId。config.json に書く）。 */
    var secondaryModelId: String
        get() = core.string(CoreConfig.SECONDARY_MODEL_ID).orEmpty()
        set(value) { core.set(CoreConfig.SECONDARY_MODEL_ID, value) }

    /** 値が変わったときの通知を受ける。呼び出し側が listener を強い参照で持つこと（保存先は弱い参照しか持たない）。 */
    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.registerOnSharedPreferenceChangeListener(listener)

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) =
        prefs.unregisterOnSharedPreferenceChangeListener(listener)

    internal var lastFlickJapanese: Boolean
        get() = prefs.getBoolean("last_flick_japanese", true)
        set(value) { prefs.edit().putBoolean("last_flick_japanese", value).apply() }

    var flickEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLICK, false)
        set(value) { prefs.edit().putBoolean(KEY_FLICK, value).apply() }

    var keyboardHeight: KeyboardHeight
        get() {
            val saved = prefs.getString(KEY_KEYBOARD_HEIGHT, null)
            return KeyboardHeight.entries.firstOrNull { it.name == saved } ?: KeyboardHeight.Standard
        }
        set(value) { prefs.edit().putString(KEY_KEYBOARD_HEIGHT, value.name).apply() }

    var keyHeightPercent: Int
        get() = prefs.getInt("key_height_percent", 100).coerceIn(90, 125)
        set(value) { prefs.edit().putInt("key_height_percent", value.coerceIn(90, 125)).apply() }

    var keyWidthPercent: Int
        get() = prefs.getInt("key_width_percent", 100).coerceIn(70, 100)
        set(value) { prefs.edit().putInt("key_width_percent", value.coerceIn(70, 100)).apply() }

    var keyGapDp: Int
        get() = prefs.getInt("key_gap_dp", 6).coerceIn(2, 10)
        set(value) { prefs.edit().putInt("key_gap_dp", value.coerceIn(2, 10)).apply() }

    var keyTextPercent: Int
        get() = prefs.getInt("key_text_percent", 100).coerceIn(85, 120)
        set(value) { prefs.edit().putInt("key_text_percent", value.coerceIn(85, 120)).apply() }

    private val legacyGlass: Boolean
        get() = prefs.getBoolean("liquid_glass", prefs.getBoolean("glass_keyboard", false))

    var glassBackgroundEnabled: Boolean
        get() = prefs.getBoolean("glass_background_enabled", legacyGlass)
        set(value) { prefs.edit().putBoolean("glass_background_enabled", value).apply() }

    var glassButtonsEnabled: Boolean
        get() = prefs.getBoolean("glass_buttons_enabled", legacyGlass)
        set(value) { prefs.edit().putBoolean("glass_buttons_enabled", value).apply() }

    internal var glassStyle: GlassStyle
        get() = GlassStyle(
            prefs.getInt("glass_transparency", GlassStyle.Default.transparency).coerceIn(GlassStyle.Transparency),
            prefs.getInt("glass_highlight", GlassStyle.Default.highlight).coerceIn(GlassStyle.Effect),
            prefs.getInt("glass_refraction", GlassStyle.Default.refraction).coerceIn(GlassStyle.Effect),
        )
        set(value) {
            prefs.edit()
                .putInt("glass_transparency", value.transparency)
                .putInt("glass_highlight", value.highlight)
                .putInt("glass_refraction", value.refraction)
                .apply()
        }

    internal var buttonGlassStyle: GlassStyle
        get() = GlassStyle(
            prefs.getInt("button_glass_transparency", 58).coerceIn(GlassStyle.Transparency),
            prefs.getInt("button_glass_highlight", glassStyle.highlight).coerceIn(GlassStyle.Effect),
            prefs.getInt("button_glass_refraction", glassStyle.refraction).coerceIn(GlassStyle.Effect),
        )
        set(value) { prefs.edit().putInt("button_glass_transparency", value.transparency)
            .putInt("button_glass_highlight", value.highlight).putInt("button_glass_refraction", value.refraction).apply() }

    internal var keyboardColorMode: String
        get() = prefs.getString("keyboard_color_mode", "system") ?: "system"
        set(value) { prefs.edit().putString("keyboard_color_mode", value).apply() }

    internal var keyRadiusDp: Int
        get() = prefs.getInt("key_radius_dp", 15).coerceIn(4, 28)
        set(value) { prefs.edit().putInt("key_radius_dp", value.coerceIn(4, 28)).apply() }

    internal var candidateTextSize: Int
        get() = prefs.getInt("candidate_text_size", 17).coerceIn(13, 23)
        set(value) { prefs.edit().putInt("candidate_text_size", value.coerceIn(13, 23)).apply() }

    internal var showShortcuts: Boolean
        get() = prefs.getBoolean("show_key_shortcuts", true)
        set(value) { prefs.edit().putBoolean("show_key_shortcuts", value).apply() }

    internal fun color(role: String): Int? = if (prefs.contains("appearance_$role")) prefs.getInt("appearance_$role", 0) else null

    internal fun setColor(role: String, value: Int?) {
        val key = "appearance_$role"
        val edit = prefs.edit()
        if (value == null) edit.remove(key) else edit.putInt(key, value)
        edit.apply()
    }

    var flickAlignment: FlickAlignment
        get() {
            val saved = prefs.getString(KEY_FLICK_ALIGNMENT, null)
            return FlickAlignment.entries.firstOrNull { it.name == saved } ?: FlickAlignment.Full
        }
        set(value) { prefs.edit().putString(KEY_FLICK_ALIGNMENT, value.name).apply() }

    var flickDistancePercent: Int
        get() {
            val saved = prefs.getString(KEY_FLICK_SENSITIVITY, null)
            val legacy = FlickSensitivity.entries.firstOrNull { it.name == saved } ?: FlickSensitivity.Standard
            return prefs.getInt("flick_distance_percent", (legacy.distance * 100f).toInt()).coerceIn(15, 40)
        }
        set(value) { prefs.edit().putInt("flick_distance_percent", value.coerceIn(15, 40)).apply() }

    var backgroundUri: String?
        get() = prefs.getString(KEY_BACKGROUND, null)
        set(value) { prefs.edit().putString(KEY_BACKGROUND, value).apply() }

    var backgroundOpacity: Int
        get() = prefs.getInt(KEY_BACKGROUND_OPACITY, DEFAULT_BACKGROUND_OPACITY)
            .coerceIn(0, 100)
        set(value) { prefs.edit().putInt(KEY_BACKGROUND_OPACITY, value).apply() }

    var flickGuideEnabled: Boolean
        get() = prefs.getBoolean(KEY_FLICK_GUIDE, true)
        set(value) { prefs.edit().putBoolean(KEY_FLICK_GUIDE, value).apply() }

    var privateMode: Boolean
        get() = prefs.getBoolean(KEY_PRIVATE_MODE, false)
        set(value) { prefs.edit().putBoolean(KEY_PRIVATE_MODE, value).apply() }

    var readEditorContext: Boolean
        get() = prefs.getBoolean(KEY_EDITOR_CONTEXT, true)
        set(value) { prefs.edit().putBoolean(KEY_EDITOR_CONTEXT, value).apply() }

    companion object {
        const val KEY_PRIVATE_MODE = "private_mode"
        const val KEY_EDITOR_CONTEXT = "read_editor_context"
        const val KEY_FLICK = "flick_enabled"
        private const val KEY_KEYBOARD_HEIGHT = "keyboard_height"
        private const val KEY_FLICK_SENSITIVITY = "flick_sensitivity"
        private const val KEY_FLICK_ALIGNMENT = "flick_alignment"
        const val KEY_BACKGROUND = "background_uri"
        const val KEY_BACKGROUND_OPACITY = "background_opacity"
        private const val KEY_FLICK_GUIDE = "flick_guide_enabled"
        private const val DEFAULT_BACKGROUND_OPACITY = 43
        const val KEY_EMOJI_ENABLED = "emoji_enabled"
        const val KEY_HAPTIC_ENABLED = "haptic_enabled"

        /** config.json に LiveConversion が無いときの値（Core の Settings.LiveConversion の既定）。 */
        private const val LIVE_CONVERSION_DEFAULT = true
    }
}
