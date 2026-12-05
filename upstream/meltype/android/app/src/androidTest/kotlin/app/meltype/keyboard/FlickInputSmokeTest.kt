// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.text.InputType
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.view.inputmethod.InputMethodManager
import android.view.inputmethod.SurroundingText
import android.widget.EditText
import androidx.test.platform.app.InstrumentationRegistry
import app.meltype.keyboard.core.CoreChoice
import app.meltype.keyboard.layout.LayoutId
import app.meltype.keyboard.view.CandidateBarView
import app.meltype.keyboard.view.FlickAlignment
import app.meltype.keyboard.view.KeyboardView
import org.junit.Assert.assertEquals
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
        withEditor({ context ->
            EditText(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            }
        }) { editor ->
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
            press("記号")
            eventually("The flick symbols layout opened") { layout() == LayoutId.FLICK_SYMBOLS }
            press("%", dx = 1)
            eventually("The flicked symbol reached the editor") { editor.text.toString() == "っがぱb29@" }
            press("123")
            eventually("The symbol layout returns to the numeric keypad") { layout() == LayoutId.NUMPAD }
        }
    }

    @Test fun refreshingCandidatesCancelsAnInProgressTap() {
        val picked = mutableListOf<CoreChoice>()
        val replacement = CoreChoice("橋", 1)
        instrumentation.runOnMainSync {
            val bar = CandidateBarView(instrumentation.targetContext)
            bar.onPick = { picked.add(it) }
            val unchanged = CoreChoice("端", 2)
            bar.show(listOf(CoreChoice("箸", 0), unchanged), 0)
            val row = bar.getChildAt(0) as ViewGroup
            val oldCandidate = row.getChildAt(0)
            val unchangedView = row.getChildAt(1)
            val start = SystemClock.uptimeMillis()
            val down = MotionEvent.obtain(start, start, MotionEvent.ACTION_DOWN, 5f, 5f, 0)
            try { oldCandidate.dispatchTouchEvent(down) } finally { down.recycle() }
            bar.show(listOf(replacement, unchanged), 0)
            // 候補の更新前に始まったタップのクリックが遅れて届く場合を再現する。
            oldCandidate.performClick()
            assertEquals(unchangedView, row.getChildAt(1))
            row.getChildAt(0).performClick()
        }
        assertEquals(listOf(replacement), picked)
    }

    @Test fun protectedEditorsDoNotExposeTheirContextToTheKeyboard() {
        settings.flickEnabled = true
        settings.readEditorContext = true
        settings.privateMode = false
        withEditor({ context ->
            ObservedEditor(context, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        }) { editor ->
            eventually("Password editor used the English flick layout") { layout() == LayoutId.ENGLISH_FLICK }
            press("abc", dx = -1)
            press("abc", dy = 1)
            eventually("Password characters reached the editor directly") { editor.text.toString() == "probeb2" }
            instrumentation.runOnMainSync {
                assertEquals("The keyboard requested password context", 0, editor.reads)
                assertEquals("Password input used composing text", 0, editor.compositions)
            }
        }

        settings.privateMode = true
        try {
            withEditor({ context -> ObservedEditor(context, InputType.TYPE_CLASS_TEXT) }) { editor ->
                eventually("A flick layout opened in private mode") { layout()?.isFlick == true }
                var english = false
                instrumentation.runOnMainSync { english = layout() == LayoutId.ENGLISH_FLICK }
                if (english) press("かな")
                eventually("The kana layout opened in private mode") { layout() == LayoutId.FLICK }
                press("た", dy = -1)
                press("゛小", dy = -1)
                eventually("Kana still reached the private editor") { editor.text.toString() == "probeっ" }
                instrumentation.runOnMainSync { assertEquals("The keyboard requested private context", 0, editor.reads) }
            }
        } finally {
            settings.privateMode = false
        }
    }

    private fun <T : EditText> withEditor(create: (Context) -> T, run: (T) -> Unit) {
        val context = instrumentation.targetContext
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        var view: T? = null
        try {
            instrumentation.runOnMainSync {
                view = create(activity).also {
                    activity.setContentView(it)
                    it.requestFocus()
                }
            }
            val editor = checkNotNull(view)
            eventually("The editor window received focus") { editor.hasWindowFocus() }
            instrumentation.runOnMainSync {
                val inputMethod = checkNotNull(activity.getSystemService(InputMethodManager::class.java))
                inputMethod.showSoftInput(editor, InputMethodManager.SHOW_IMPLICIT)
            }
            eventually("PenType received the new editor") {
                val service = KeyboardService.activeForSmokeTest?.get()
                service?.activeKeysForSmokeTest() != null &&
                    service.currentInputEditorInfo?.inputType == editor.inputType
            }
            run(editor)
        } finally {
            instrumentation.runOnMainSync { activity.finish() }
            instrumentation.waitForIdleSync()
        }
    }

    private class ObservedEditor(context: Context, type: Int) : EditText(context) {
        var reads = 0
            private set
        var compositions = 0
            private set

        init {
            inputType = type
            setText("probe")
            setSelection(length())
        }

        override fun onCreateInputConnection(info: EditorInfo): InputConnection? {
            val connection = super.onCreateInputConnection(info) ?: return null
            return object : InputConnectionWrapper(connection, false) {
                override fun getTextBeforeCursor(length: Int, flags: Int): CharSequence? {
                    reads++
                    return super.getTextBeforeCursor(length, flags)
                }

                override fun getTextAfterCursor(length: Int, flags: Int): CharSequence? {
                    reads++
                    return super.getTextAfterCursor(length, flags)
                }

                override fun getSelectedText(flags: Int): CharSequence? {
                    reads++
                    return super.getSelectedText(flags)
                }

                override fun getSurroundingText(beforeLength: Int, afterLength: Int, flags: Int): SurroundingText? {
                    reads++
                    return super.getSurroundingText(beforeLength, afterLength, flags)
                }

                override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
                    if (text.isNotEmpty()) compositions++
                    return super.setComposingText(text, newCursorPosition)
                }
            }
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
