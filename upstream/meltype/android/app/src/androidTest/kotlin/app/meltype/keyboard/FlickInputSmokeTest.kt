// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.content.Intent
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import app.meltype.keyboard.layout.LayoutId
import app.meltype.keyboard.view.FlickAlignment
import app.meltype.keyboard.view.KeyboardView
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Test

class FlickInputSmokeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val settings = Settings(instrumentation.targetContext)

    @Test fun kanaVariantsAndEnglishNumbersReachTheEditor() {
        settings.flickEnabled = true
        settings.flickGuideEnabled = true
        settings.flickAlignment = FlickAlignment.Full
        settings.liveConversionEnabled = false
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        lateinit var editor: EditText
        try {
            instrumentation.runOnMainSync {
                editor = EditText(activity).apply {
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                }
                activity.setContentView(editor)
                editor.requestFocus()
            }
            eventually("The editor window received focus") { editor.hasWindowFocus() }
            instrumentation.runOnMainSync {
                val inputMethod = checkNotNull(activity.getSystemService(InputMethodManager::class.java))
                inputMethod.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)
            }
            eventually("PenType loaded its native engine") {
                val service = KeyboardService.activeForSmokeTest?.get()
                service?.activeKeysForSmokeTest() != null && service.nativeCoreActiveForSmokeTest()
            }
            var initial: LayoutId? = null
            instrumentation.runOnMainSync { initial = layout() }
            if (initial == LayoutId.ENGLISH_FLICK) {
                press("かな")
            }
            eventually("The kana flick layout opened") { layout() == LayoutId.FLICK }

            verifyFlickGuide()
            press("た", dy = -1)
            press("゛小", dy = -1)
            press("か")
            press("゛小", dx = -1)
            press("は")
            press("゛小", dx = 1)
            eventually("Small kana and voicing reached the editor") { editor.text.toString() == "っがぱ" }
            press("ABC")
            eventually("The English flick layout opened") { layout() == LayoutId.ENGLISH_FLICK }
            instrumentation.runOnMainSync { settings.flickAlignment = FlickAlignment.Right }
            eventually("The English layout moved into the right-hand zone") {
                val view = KeyboardService.activeForSmokeTest?.get()?.activeKeysForSmokeTest()
                    ?: return@eventually false
                val first = view.layout.keys.first()
                view.keyCenterForSmokeTest(first).first > view.width / view.layout.columns
            }
            press("abc", dx = -1)
            press("abc", dy = 1)
            press("123")
            eventually("The numeric keypad opened") { layout() == LayoutId.NUMPAD }
            press("9")
            eventually("English letters and both routes to digits reached the editor") {
                editor.text.toString() == "っがぱb29"
            }
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
        }
    }

    private fun layout() = KeyboardService.activeForSmokeTest?.get()?.activeKeysForSmokeTest()?.layout?.id

    private fun verifyFlickGuide() {
        lateinit var gesture: Touch
        instrumentation.runOnMainSync { gesture = startTouch("た") }
        try {
            eventually("A stationary long press opened the guide") { gesture.view.flickGuideVisibleForSmokeTest() }
        } finally {
            instrumentation.runOnMainSync { gesture.send(MotionEvent.ACTION_CANCEL) }
        }
        instrumentation.runOnMainSync {
            gesture = startTouch("た")
            gesture.send(MotionEvent.ACTION_MOVE, dy = -1)
        }
        try {
            SystemClock.sleep(ViewConfiguration.getLongPressTimeout().toLong() + 100)
            instrumentation.runOnMainSync {
                assertFalse("A flick already in motion should not open the guide", gesture.view.flickGuideVisibleForSmokeTest())
            }
        } finally {
            instrumentation.runOnMainSync { gesture.send(MotionEvent.ACTION_CANCEL) }
        }
    }

    private fun press(label: String, dx: Int = 0, dy: Int = 0) {
        instrumentation.runOnMainSync {
            val gesture = startTouch(label)
            if (dx != 0 || dy != 0) gesture.send(MotionEvent.ACTION_MOVE, dx, dy)
            gesture.send(MotionEvent.ACTION_UP, dx, dy)
        }
        instrumentation.waitForIdleSync()
    }

    private fun startTouch(label: String): Touch {
        val view = checkNotNull(KeyboardService.activeForSmokeTest?.get()?.activeKeysForSmokeTest())
        val key = checkNotNull(view.layout.keys.firstOrNull { it.label == label }) {
            "Missing key $label on ${view.layout.id}"
        }
        val (x, y) = view.keyCenterForSmokeTest(key)
        return Touch(view, x, y).also { it.send(MotionEvent.ACTION_DOWN) }
    }

    private class Touch(val view: KeyboardView, val x: Float, val y: Float) {
        private val down = SystemClock.uptimeMillis()
        private val distance = 30 * view.resources.displayMetrics.density

        fun send(action: Int, dx: Int = 0, dy: Int = 0) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x + dx * distance, y + dy * distance, 0)
            try { view.dispatchTouchEvent(event) } finally { event.recycle() }
        }
    }

    private fun eventually(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 10_000
        do {
            var ready = false
            instrumentation.runOnMainSync { ready = condition() }
            if (ready) return
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        fail(description)
    }
}
