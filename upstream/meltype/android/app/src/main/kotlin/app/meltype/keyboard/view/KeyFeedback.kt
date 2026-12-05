// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * All themes use one feedback implementation. Neither dark/light palette nor
 * the current keyboard layout participates in the haptic decision.
 *
 * Native vibration is used for an IME because View.performHapticFeedback may
 * silently do nothing when a keyboard view is replaced during theme changes.
 */
internal object KeyFeedback {
    enum class Kind { TAP, LONG_PRESS }

    fun shouldPlay(userEnabled: Boolean, systemEnabled: Boolean): Boolean =
        userEnabled && systemEnabled

    // 打つたびに設定プロバイダへ問い合わせると遅いので、システム設定と Vibrator は
    // 1 秒だけ覚えておく (設定の変更は最大で 1 秒遅れて効く)。
    private var cachedVibrator: Vibrator? = null
    private var cachedSystemEnabled: Boolean? = null
    private var cachedAtMs = 0L

    fun play(view: View, userEnabled: Boolean, kind: Kind = Kind.TAP) {
        if (!userEnabled) return
        val now = SystemClock.elapsedRealtime()
        if (cachedSystemEnabled == null || now - cachedAtMs >= 1000L) {
            cachedSystemEnabled = try {
                Settings.System.getInt(
                    view.context.contentResolver,
                    Settings.System.HAPTIC_FEEDBACK_ENABLED,
                    1,
                ) != 0
            } catch (_: SecurityException) {
                true
            }
            cachedVibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                view.context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                view.context.getSystemService(Vibrator::class.java)
            }
            cachedAtMs = now
        }
        if (!shouldPlay(userEnabled, cachedSystemEnabled == true)) return
        val vibrator = cachedVibrator
        if (vibrator?.hasVibrator() == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val effect = if (kind == Kind.TAP)
                    VibrationEffect.EFFECT_TICK else VibrationEffect.EFFECT_CLICK
                vibrator.vibrate(VibrationEffect.createPredefined(effect))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(if (kind == Kind.TAP) 8L else 14L)
            }
        } else {
            view.performHapticFeedback(
                if (kind == Kind.TAP) HapticFeedbackConstants.KEYBOARD_TAP
                else HapticFeedbackConstants.LONG_PRESS,
            )
        }
    }
}
