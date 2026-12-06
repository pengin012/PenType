// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings as SystemSettings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowInsets
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import app.meltype.keyboard.core.CoreConfig
import app.meltype.keyboard.core.CoreLearning
import app.meltype.keyboard.core.LearnedConversion
import app.meltype.keyboard.core.CoreModelLibrary
import app.meltype.keyboard.core.ImportedModel
import app.meltype.keyboard.core.LlamaServerLocation
import app.meltype.keyboard.core.coreDataDirectory
import app.meltype.keyboard.dictionary.TypedReading
import app.meltype.keyboard.dictionary.CoreUserDictionary
import app.meltype.keyboard.dictionary.UserWord
import app.meltype.keyboard.view.KeyboardHeight
import app.meltype.keyboard.view.FlickAlignment
import app.meltype.keyboard.view.glassBackground
import app.meltype.keyboard.view.glassBackdrop
import app.meltype.keyboard.view.GlassStyle
import app.meltype.keyboard.view.KeyboardView
import app.meltype.keyboard.view.CandidateBarView
import app.meltype.keyboard.view.Palette
import app.meltype.keyboard.core.DisplayCandidate
import app.meltype.keyboard.layout.LayoutId
import app.meltype.keyboard.layout.Layouts
import java.util.Date
import java.io.File
import java.io.IOException

/** 設定、初期セットアップ、入力レイアウトの試し打ちを提供する。 */
class MainActivity : Activity() {
    private val settings by lazy { Settings(this) }
    private val density by lazy { resources.displayMetrics.density }
    private fun dp(n: Int) = (n * density + .5f).toInt()
    private enum class Page { HOME, LANGUAGES, GENERAL, CORRECTION, PRIVACY, EMOJI, DICTIONARY, WORD_EDIT, TUNER, MODELS }
    private var page = Page.HOME
    private var renderedPage: Page? = null
    private var renderedPane: ScrollView? = null
    private var sampleText = ""
    private var tunerQuery = ""
    private var tunerPendingOnly = false
    private var tunerLimit = 30
    /** 単語の画面で直している語。null なら新しく登録する。 */
    private var editingWord: UserWord? = null
    /** モデル画面で入力した、配布元の SHA-256（任意）。画面を作り直しても残す。 */
    private var modelChecksum = ""
    /** モデル画面に出す、取り込み・再確認の結果。null なら出さない。 */
    private var modelMessage: String? = null
    private var modelMessageIsError = false

    // Android 13+ gesture Back dispatches through this callback. Earlier
    // Android versions still call the onBackPressed() compatibility override.
    private var systemBackCallback: OnBackInvokedCallback? = null

    private fun navigateBack() {
        when (page) {
            Page.HOME -> finish()
            Page.WORD_EDIT -> navigate(Page.DICTIONARY)
            else -> navigate(Page.HOME)
        }
    }

    /**
     * Android 15+ enforces edge-to-edge. Keep all settings content below the
     * status bar / display cutout and above the system navigation bar.
     * Apply insets to the top-level view only, including the split fold UI.
     */
    private fun protectSystemBars(root: View): View {
        // Some OEM edge-to-edge windows dispatch consumed (zero) insets to
        // Activity content even though the status bar is visibly overlaying it.
        // Use the actual window insets where available and the platform bar
        // dimensions as a fallback, rather than assuming a zero top inset.
        fun platformBarHeight(name: String): Int {
            val id = resources.getIdentifier(name, "dimen", "android")
            return if (id != 0) resources.getDimensionPixelSize(id) else 0
        }
        fun applyBars(insets: WindowInsets?) {
            @Suppress("DEPRECATION")
            val reportedTop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets?.getInsetsIgnoringVisibility(
                    WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())?.top ?: 0
            } else insets?.systemWindowInsetTop ?: 0
            @Suppress("DEPRECATION")
            val reportedBottom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                insets?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
            } else insets?.systemWindowInsetBottom ?: 0
            // Legacy and synthetic window-inset dispatch can carry dimensions
            // not populated in the newer typed accessors (also true on OEMs).
            // Keep the larger nonzero reported value so no page enters the bars.
            @Suppress("DEPRECATION")
            val legacyTop = insets?.systemWindowInsetTop ?: 0
            @Suppress("DEPRECATION")
            val legacyBottom = insets?.systemWindowInsetBottom ?: 0
            val top = maxOf(reportedTop, legacyTop, platformBarHeight("status_bar_height"))
            val bottom = maxOf(reportedBottom, legacyBottom, platformBarHeight("navigation_bar_height"))
            if (root.paddingTop != top || root.paddingBottom != bottom) {
                root.setPadding(0, top, 0, bottom)
            }
        }
        root.setOnApplyWindowInsetsListener { _, insets ->
            applyBars(insets)
            insets
        }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                // Initial content insets can be zero before the first traversal.
                applyBars(window.decorView.rootWindowInsets)
                view.requestApplyInsets()
            }
            override fun onViewDetachedFromWindow(view: View) = Unit
        })
        // Protect the very first rendered frame, before Android delivers insets.
        applyBars(window.decorView.rootWindowInsets)
        return root
    }

    private data class Theme(val background: Int, val card: Int, val text: Int,
                             val secondary: Int, val line: Int)
    private val theme by lazy {
        if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES) Theme(
            0xFF1D1D1F.toInt(), 0xFF39393C.toInt(), Color.WHITE,
            0xFFC4C4CA.toInt(), 0xFF505055.toInt()
        ) else Theme(
            0xFFF5F5F8.toInt(), Color.WHITE, 0xFF1A1A20.toInt(),
            0xFF686872.toInt(), 0xFFE5E5EA.toInt()
        )
    }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        page = state?.getString("page")?.let { runCatching { Page.valueOf(it) }.getOrNull() } ?: Page.HOME
        // 直していた語は覚えていないので、作り直された画面では一覧に戻る。
        if (page == Page.WORD_EDIT) page = Page.DICTIONARY
        // Let our root own *all* bar insets. Android 15+ is edge-to-edge
        // regardless of target window flags; explicitly match that behavior
        // on Android 11-14 so our layout receives unconsumed status insets.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
        }
        window.statusBarColor = theme.background
        window.navigationBarColor = theme.background
        if (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK !=
            Configuration.UI_MODE_NIGHT_YES) {
            @Suppress("DEPRECATION")
            // Keep LAYOUT_FULLSCREEN / LAYOUT_HIDE_NAVIGATION flags installed
            // by setDecorFitsSystemWindows(false); replacing all flags here
            // would silently undo the edge-to-edge layout policy.
            window.decorView.systemUiVisibility =
                window.decorView.systemUiVisibility or
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback { navigateBack() }
            systemBackCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        }
        // Zenzai の llama-server の場所と既定 (OFF) を、キーボードが起動する前に済ませておく (別スレッド)。
        Thread { LlamaServerLocation.ensure(this) }.start()
        render()
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            systemBackCallback?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
            systemBackCallback = null
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(state: Bundle) {
        state.putString("page", page.name)
        super.onSaveInstanceState(state)
    }
    override fun onResume() { super.onResume(); render() }
    @Deprecated("Android 13+ uses the registered platform callback")
    override fun onBackPressed() = navigateBack()

    // Handle a hardware/adb Back key as one complete DOWN+UP interaction.
    // Navigating on DOWN makes an unmatched UP escape to Android's predictive
    // back dispatcher, which can close Settings immediately after returning
    // to HOME. Back gestures still use the OnBackInvokedCallback above.
    private var backKeyCaptured = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> if (page != Page.HOME || backKeyCaptured) {
                    backKeyCaptured = true
                    return true
                }
                KeyEvent.ACTION_UP -> if (backKeyCaptured) {
                    backKeyCaptured = false
                    if (!event.isCanceled) navigateBack()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }
    private fun navigate(next: Page) { page = next; render() }
    private fun background(color: Int, radius: Float = 22f, button: Boolean = false) =
        if (if (button) settings.glassButtonsEnabled else settings.glassBackgroundEnabled) {
            val style = if (button) settings.buttonGlassStyle else settings.glassStyle
            glassBackground(this, color, radius, style, button)
        } else GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * density
        }

    private fun AlertDialog.Builder.showStyled() {
        val dialog = show()
        if (settings.glassBackgroundEnabled) {
            val style = settings.glassStyle
            dialog.window?.setBackgroundDrawable(InsetDrawable(
                glassBackground(this@MainActivity, theme.card, 22f, style, alpha = style.keyAlpha), dp(12),
            ))
        }
    }
    private fun text(value: String, size: Float, muted: Boolean = false, strong: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size
            setTextColor(if (muted) theme.secondary else theme.text)
            if (strong) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

    private fun LinearLayout.divider() {
        addView(View(this@MainActivity).apply { setBackgroundColor(theme.line) },
            LinearLayout.LayoutParams(-1, dp(1)).apply {
                marginStart = dp(18); marginEnd = dp(18)
            })
    }

    private fun LinearLayout.entry(
        title: String, detail: String? = null, symbol: String? = null,
        checked: Boolean? = null, onToggle: ((Boolean) -> Unit)? = null,
        selected: Boolean = false, action: (() -> Unit)? = null
    ) {
        val row = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(10))
            minimumHeight = dp(if (detail == null) 68 else 84)
            if (selected) setBackgroundColor(
                if (theme.background == 0xFF1D1D1F.toInt()) 0xFF25252A.toInt()
                else 0xFFE8EDF6.toInt()
            )
        }
        if (settings.glassButtonsEnabled && (checked != null || action != null)) {
            row.background = this@MainActivity.background(
                if (selected) theme.line else theme.card, radius = 14f, button = true,
            )
        }
        if (symbol != null) row.addView(text(symbol, 21f, muted = true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(35), dp(40)).apply { marginEnd = dp(14) })
        val labels = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        labels.addView(text(title, 16f, strong = true))
        if (detail != null) labels.addView(text(detail, 13f, muted = true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))
        if (checked != null) {
            val toggle = Switch(this@MainActivity).apply {
                isChecked = checked
                contentDescription = title
                setOnCheckedChangeListener { _, value -> onToggle?.invoke(value) }
            }
            row.addView(toggle, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
            row.setOnClickListener { toggle.isChecked = !toggle.isChecked }
            row.isFocusable = true
        } else if (action != null) {
            row.addView(text("›", 26f, muted = true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(dp(25), -2))
            row.setOnClickListener { action() }
            row.isFocusable = true
        }
        addView(row)
    }

    private fun card(container: LinearLayout, heading: String? = null, items: LinearLayout.() -> Unit) {
        if (heading != null) container.addView(text(heading, 13f, strong = true),
            LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = dp(8); topMargin = dp(16); bottomMargin = dp(10)
            })
        val group = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = background(theme.card)
            clipToOutline = true
            items()
        }
        container.addView(group, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(17) })
    }

    private fun title(container: LinearLayout, value: String) {
        container.addView(text(value, 32f, strong = true),
            LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = dp(6); topMargin = dp(45); bottomMargin = dp(24)
            })
    }

    private fun hint(container: LinearLayout, value: String) {
        container.addView(text(value, 13f, muted = true),
            LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = dp(8); marginEnd = dp(8)
            })
    }

    private fun choose(title: String, selected: Int, values: List<Pair<String, () -> Unit>>) {
        AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(values.map { it.first }.toTypedArray(), selected) { dialog, index ->
                values[index].second()
                dialog.dismiss()
                render()
            }.setNegativeButton(android.R.string.cancel, null).showStyled()
    }

    /** Remains accessible from the launcher even when the IME process crashes. */
    private fun showSystemKeyboardPicker() {
        try {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        } catch (error: RuntimeException) {
            android.util.Log.e("Meltype", "Android IME picker unavailable", error)
        }
    }

    private fun showSystemKeyboardSettings() {
        startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
    }

    private fun setupStatus(): Int {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val id = ComponentName(this, KeyboardService::class.java).flattenToShortString()
        if (imm.enabledInputMethodList.none { it.id == id }) return 1
        val selected = SystemSettings.Secure.getString(
            contentResolver, SystemSettings.Secure.DEFAULT_INPUT_METHOD)
        return if (selected == id) 0 else 2
    }

    /**
     * Phones show one screen at a time. Expanded foldables keep the category
     * list and selected section visible side-by-side, like Gboard.
     */
    private fun render() {
        val expanded = resources.configuration.screenWidthDp >= 700
        val active = if (expanded && page == Page.HOME) Page.GENERAL else page
        val previousScroll = renderedPane?.scrollY?.takeIf { renderedPage == active } ?: 0
        val activePane = pane(active)
        if (previousScroll > 0) {
            activePane.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
                override fun onLayoutChange(view: View, left: Int, top: Int, right: Int, bottom: Int,
                                            oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int) {
                    activePane.removeOnLayoutChangeListener(this)
                    activePane.scrollTo(0, previousScroll)
                }
            })
        }
        renderedPage = active
        renderedPane = activePane
        val root = if (!expanded) activePane else LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(pane(Page.HOME, active), LinearLayout.LayoutParams(0, -1, 1f))
            addView(View(this@MainActivity).apply { setBackgroundColor(theme.line) },
                LinearLayout.LayoutParams(dp(1), -1))
            addView(activePane, LinearLayout.LayoutParams(0, -1, 1f))
        }
        root.background = if (settings.glassBackgroundEnabled) glassBackdrop(this, theme.background)
            else background(theme.background, radius = 0f)
        setContentView(protectSystemBars(root))
    }

    private fun pane(target: Page, selected: Page? = null): ScrollView {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(21), dp(10), dp(21), dp(40))
        }
        val top = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
        }
        if (target != Page.HOME) {
            val back = text("‹", 31f).apply {
                gravity = Gravity.CENTER
                contentDescription = "戻る"
                background = this@MainActivity.background(theme.card, radius = 22f, button = true)
                setOnClickListener { navigateBack() }
                isFocusable = true
                isClickable = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            }
            top.addView(back, LinearLayout.LayoutParams(dp(44), dp(44)).apply {
                marginEnd = dp(16)
            })
        }
        top.addView(text(if (target == Page.HOME) "PenType の設定" else "設定",
            19f, strong = true))
        content.addView(top)
        when (target) {
            Page.HOME -> home(content, selected)
            Page.LANGUAGES -> languages(content)
            Page.GENERAL -> general(content)
            Page.CORRECTION -> correction(content)
            Page.PRIVACY -> privacy(content)
            Page.EMOJI -> emoji(content)
            Page.DICTIONARY -> dictionary(content)
            Page.WORD_EDIT -> wordEditor(content)
            Page.TUNER -> tuner(content)
            Page.MODELS -> models(content)
        }
        return ScrollView(this).apply {
            isFillViewport = true
            addView(content)
            if (target == Page.GENERAL || target == Page.LANGUAGES) {
                isFocusableInTouchMode = true
                descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            }
        }
    }

    private fun home(content: LinearLayout, selected: Page? = null) {
        content.addView(View(this), LinearLayout.LayoutParams(1, dp(14)))
        when (setupStatus()) {
            1 -> card(content) {
                entry("PenTypeを有効にする", "Androidのキーボード設定を開く", "⌨") {
                    startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
                }
            }
            2 -> card(content) {
                entry("PenTypeを選択する", "入力方法として有効にする", "⌨") {
                    (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
                }
            }
        }
        // Never hide the emergency exits behind IME enable/selection state.
        card(content, "緊急時の切り替え") {
            entry("別のキーボードに切り替える",
                "PenTypeが動かない場合もAndroidの切替画面を開く", "⌨") {
                showSystemKeyboardPicker()
            }
         }
        card(content) {
            entry("言語", "日本語・English", "◎", selected = selected == Page.LANGUAGES) { navigate(Page.LANGUAGES) }
            divider()
            entry("設定", "外観・キー操作・背景画像", "☷", selected = selected == Page.GENERAL) { navigate(Page.GENERAL) }
        }
        card(content) {
            entry("修正と候補", "ライブ変換・入力候補", "✓", selected = selected == Page.CORRECTION) { navigate(Page.CORRECTION) }
            divider()
            entry("絵文字", if (settings.emojiEnabled) "有効" else "無効", "☺", selected = selected == Page.EMOJI) {
                navigate(Page.EMOJI)
            }
        }
        card(content) {
            entry("プライバシー", if (settings.privateMode) "プライバシーモード有効" else "学習と周辺テキスト", "◇",
                selected = selected == Page.PRIVACY) { navigate(Page.PRIVACY) }
        }
        card(content) {
            entry("ユーザー辞書", "読みから変換する単語の一覧と登録", "✎",
                selected = selected == Page.DICTIONARY || selected == Page.WORD_EDIT) { navigate(Page.DICTIONARY) }
        }
        card(content) {
            entry("Tuner", "学習した変換の一覧と削除", "◐",
                selected = selected == Page.TUNER) { navigate(Page.TUNER) }
            entry("モデル", modelSummary(), "✦",
                selected = selected == Page.MODELS) { navigate(Page.MODELS) }
        }
        card(content) {
            entry("PenType について", "ソースコード・著作権・同梱ライセンス", "ⓘ") {
                startActivity(Intent(this@MainActivity, LicensesActivity::class.java))
            }
        }
    }

    /** ホームの「モデル」に出す、いま選んでいる変換エンジン。 */
    private fun modelSummary(): String {
        val models = CoreModelLibrary.list(this).models.orEmpty()
        val primary = models.firstOrNull { it.id == settings.importedModelId }
        return when {
            !settings.zenzaiEnabled -> "Mozc のみ"
            primary != null -> primary.name
            else -> "Zenzai（モデル未選択）"
        }
    }

    @Deprecated("Android Activity result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode == 104 && resultCode == RESULT_OK && uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                settings.backgroundUri = uri.toString()
                render()
            } catch (error: SecurityException) {
                android.widget.Toast.makeText(this, "画像を開けませんでした", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        if (requestCode == 105 && resultCode == RESULT_OK && uri != null) {
            importModel(uri)
        }
    }

    private fun languages(content: LinearLayout) {
        title(content, "言語")
        card(content, "入力レイアウト") {
            entry("日本語・English", if (settings.flickEnabled) "フリック" else "QWERTY") {
                choose("入力レイアウト", if (settings.flickEnabled) 1 else 0,
                    listOf("QWERTY" to { settings.flickEnabled = false },
                        "フリック" to { settings.flickEnabled = true }))
            }
        }
        typingSample(content)
        if (settings.flickEnabled) {
            hint(content, "「゛小」を下にフリックすると「っ」を直接入力できます。直前のかなには、左で濁点、右で半濁点、上で小文字を付けます。「つ」の直後はタップでも「っ」になります。「ABC」で英字フリック、「123」でテンキーに切り替えます。英字キーは下にフリックすると、右下に小さく表示された数字を入力できます。")
        }
    }

    private fun typingSample(content: LinearLayout) {
        card(content, "試し打ち") {
            addView(EditText(this@MainActivity).apply {
                hint = if (settings.flickEnabled) "きって、ぱん、abc123" else "ここに入力"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                isSaveEnabled = false
                setText(sampleText)
                setSelection(length())
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                        sampleText = text?.toString().orEmpty()
                    }
                    override fun afterTextChanged(text: Editable?) = Unit
                })
                setTextColor(theme.text)
                setHintTextColor(theme.secondary)
                minHeight = dp(56)
                setPadding(dp(18), dp(12), dp(18), dp(12))
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun slider(
        container: LinearLayout, label: String, range: IntRange, value: Int, unit: String,
        onFinished: (() -> Unit)? = null, onChanged: (Int) -> Unit,
    ) {
        val caption = text("$label  $value$unit", 14f, strong = true).apply {
            setPadding(dp(18), dp(12), dp(18), 0)
        }
        container.addView(caption)
        container.addView(SeekBar(this).apply {
            max = range.last - range.first
            progress = value - range.first
            contentDescription = label
            val accent = ColorStateList.valueOf(Palette.of(this@MainActivity).accent)
            progressTintList = accent
            thumbTintList = accent
            setPadding(dp(18), dp(4), dp(18), dp(10))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                private var dragging = false
                private val finish = Runnable { onFinished?.invoke() }
                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    dragging = true
                    seekBar.removeCallbacks(finish)
                }
                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    dragging = false
                    onFinished?.invoke()
                }
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    val current = range.first + progress
                    caption.text = "$label  $current$unit"
                    if (Build.VERSION.SDK_INT >= 30) seekBar.stateDescription = "$current$unit"
                    onChanged(current)
                    if (!dragging && onFinished != null) {
                        seekBar.removeCallbacks(finish)
                        seekBar.postDelayed(finish, 240)
                    }
                }
            })
        }, LinearLayout.LayoutParams(-1, -2))
    }

    private fun chooseColor(role: String, title: String) {
        val field = EditText(this).apply {
            setSingleLine()
            hint = "#RRGGBB"
            setText(settings.color(role)?.let { "#%06X".format(it and 0xFFFFFF) } ?: "")
            imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        }
        val dialog = AlertDialog.Builder(this).setTitle(title).setView(field)
            .setPositiveButton("適用", null)
            .setNeutralButton("既定に戻す") { _, _ -> settings.setColor(role, null); render() }
            .setNegativeButton(android.R.string.cancel, null).show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val hex = field.text.toString().trim().removePrefix("#")
            if (hex.length != 6 || hex.any { it !in '0'..'9' && it.lowercaseChar() !in 'a'..'f' }) {
                field.error = "色を6桁の16進数で入力してください"
                return@setOnClickListener
            }
            settings.setColor(role, (hex.toInt(16) or 0xFF000000.toInt()))
            dialog.dismiss()
            render()
        }
    }

    private fun LinearLayout.glassControls(buttons: Boolean, refresh: () -> Unit) {
        val prefix = if (buttons) "ボタン" else "背景"
        fun current() = if (buttons) settings.buttonGlassStyle else settings.glassStyle
        fun update(value: GlassStyle) {
            if (buttons) settings.buttonGlassStyle = value else settings.glassStyle = value
            refresh()
        }
        slider(this, "${prefix}の透明度", GlassStyle.Transparency, current().transparency, "%", ::render) {
            update(current().copy(transparency = it))
        }
        slider(this, "${prefix}の縁の光", GlassStyle.Effect, current().highlight, "%", ::render) {
            update(current().copy(highlight = it))
        }
        slider(this, "${prefix}の屈折", GlassStyle.Effect, current().refraction, "%", ::render) {
            update(current().copy(refraction = it))
        }
    }

    private fun general(content: LinearLayout) {
        title(content, "外観と入力")
        val preview = KeyboardView(this).apply {
            layout = Layouts.of(if (settings.flickEnabled) LayoutId.FLICK else LayoutId.ROMAJI)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isEnabled = false
        }
        val sampleCandidates = CandidateBarView(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            show(listOf(DisplayCandidate("日本語"), DisplayCandidate("にほんご"), DisplayCandidate("ニホンゴ")), 0)
        }
        val previewFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
            addView(sampleCandidates, LinearLayout.LayoutParams(-1, -2))
            addView(preview, LinearLayout.LayoutParams(-1, -2))
        }
        fun refreshPreview() {
            val palette = Palette.of(this)
            preview.applyAppearance(settings)
            preview.flickAlignment = settings.flickAlignment
            sampleCandidates.applyAppearance(settings)
            sampleCandidates.keyboardHeight = settings.keyboardHeight
            sampleCandidates.heightPercent = settings.keyHeightPercent
            previewFrame.background = if (settings.glassBackgroundEnabled) {
                glassBackground(this, palette.background, 18f, settings.glassStyle, edge = false)
            } else GradientDrawable().apply {
                setColor(palette.background)
                cornerRadius = dp(18).toFloat()
            }
        }
        refreshPreview()
        content.addView(previewFrame, LinearLayout.LayoutParams(-1, -2))
        card(content, "ガラス") {
            entry("背景をリキッドガラスにする", checked = settings.glassBackgroundEnabled,
                onToggle = { settings.glassBackgroundEnabled = it; render() })
            if (settings.glassBackgroundEnabled) glassControls(buttons = false, ::refreshPreview)
            divider()
            entry("ボタンをリキッドガラスにする", checked = settings.glassButtonsEnabled,
                onToggle = { settings.glassButtonsEnabled = it; render() })
            if (settings.glassButtonsEnabled) glassControls(buttons = true, ::refreshPreview)
            if (settings.glassBackgroundEnabled || settings.glassButtonsEnabled) {
                divider()
                entry("ガラスの調整を戻す") {
                    settings.glassStyle = GlassStyle.Default
                    settings.buttonGlassStyle = GlassStyle.Default.copy(transparency = 58)
                    render()
                }
            }
        }
        card(content, "配色") {
            val modes = listOf("system" to "端末に合わせる", "light" to "ライト", "dark" to "ダーク")
            val mode = modes.indexOfFirst { it.first == settings.keyboardColorMode }.coerceAtLeast(0)
            entry("キーボードの配色", modes[mode].second) {
                choose("キーボードの配色", mode, modes.map { (value, name) -> name to { settings.keyboardColorMode = value } })
            }
            val accents = listOf("ミント" to 0xFF208F79.toInt(), "ブルー" to 0xFF3475CF.toInt(),
                "ラベンダー" to 0xFF9362D7.toInt(), "コーラル" to 0xFFD75F54.toInt())
            divider()
            entry("アクセントのプリセット", "ミント、ブルー、ラベンダー、コーラル") {
                choose("アクセントのプリセット", accents.indexOfFirst { it.second == settings.color("accent") },
                    accents.map { (name, color) -> name to { settings.setColor("accent", color) } })
            }
            val roles = listOf("background" to "キーボードの背景色", "key" to "文字キーの色",
                "function" to "操作キーの色", "accent" to "確定キー・選択候補の色", "text" to "文字とアイコンの色")
            roles.forEach { (role, label) ->
                divider()
                val value = settings.color(role)
                entry(label, value?.let { "#%06X".format(it and 0xFFFFFF) } ?: "既定") { chooseColor(role, label) }
            }
        }
        card(content, "背景") {
            entry("背景画像を選ぶ", if (settings.backgroundUri == null) "画像なし" else "画像を設定済み") {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                startActivityForResult(intent, 104)
            }
            if (settings.backgroundUri != null) {
                divider()
                slider(this, "背景画像の濃さ", 0..100, settings.backgroundOpacity, "%") {
                    settings.backgroundOpacity = it
                }
                divider()
                entry("背景画像を解除", "標準の背景に戻す") { settings.backgroundUri = null; render() }
            }
        }
        card(content, "サイズと形") {
            slider(this, "角丸", 4..28, settings.keyRadiusDp, " dp") {
                settings.keyRadiusDp = it
                refreshPreview()
            }
            slider(this, "候補の文字サイズ", 13..23, settings.candidateTextSize, " sp") {
                settings.candidateTextSize = it
                refreshPreview()
            }
            entry("キーの補助ラベル", "数字や「↓っ」を表示", checked = settings.showShortcuts,
                onToggle = { settings.showShortcuts = it; refreshPreview() })
            slider(this, "高さ", 90..125, settings.keyHeightPercent, "%") {
                settings.keyHeightPercent = it
                refreshPreview()
            }
            slider(this, "幅", 70..100, settings.keyWidthPercent, "%") {
                settings.keyWidthPercent = it
                refreshPreview()
            }
            slider(this, "キーの間隔", 2..10, settings.keyGapDp, " dp") {
                settings.keyGapDp = it
                refreshPreview()
            }
            slider(this, "キーの文字サイズ", 85..120, settings.keyTextPercent, "%") {
                settings.keyTextPercent = it
                refreshPreview()
            }
            entry("外観を初期値に戻す", "サイズと間隔をリセット") {
                settings.keyboardHeight = KeyboardHeight.Standard
                settings.keyHeightPercent = 100
                settings.keyWidthPercent = 100
                settings.keyGapDp = 6
                settings.keyTextPercent = 100
                settings.keyRadiusDp = 15
                settings.candidateTextSize = 17
                settings.showShortcuts = true
                render()
            }
        }
        card(content, "キー") {
            if (settings.flickEnabled) {
                divider()
                entry("フリックの片手配置", settings.flickAlignment.label) {
                    choose("フリックの片手配置", settings.flickAlignment.ordinal,
                        FlickAlignment.entries.map { alignment -> alignment.label to { settings.flickAlignment = alignment } })
                }
                divider()
                slider(this, "フリックに必要な移動距離", 15..40, settings.flickDistancePercent, "%") {
                    settings.flickDistancePercent = it
                }
                divider()
                entry("フリックの方向ガイド", "キーを長押しすると方向と文字を表示",
                    checked = settings.flickGuideEnabled, onToggle = { settings.flickGuideEnabled = it })
            }
            divider()
            entry("日本語入力時のスペース", if (settings.japaneseSpaceFullWidth) "全角" else "半角") {
                choose("日本語入力時のスペース", if (settings.japaneseSpaceFullWidth) 0 else 1,
                    listOf("全角" to { settings.japaneseSpaceFullWidth = true },
                        "半角" to { settings.japaneseSpaceFullWidth = false }))
            }
            divider()
            entry("キー入力時に振動", "キーを押したときの触覚フィードバック",
                checked = settings.hapticEnabled,
                onToggle = { settings.hapticEnabled = it })
        }
        typingSample(content)
    }

    private fun correction(content: LinearLayout) {
        title(content, "修正と候補")
        card(content, "変換") {
            entry("ライブ変換", "入力途中に漢字・かなの変換候補を更新する",
                checked = settings.liveConversionEnabled,
                onToggle = { settings.liveConversionEnabled = it })
        }
        hint(content, "日英自動判別と予測候補は、ライブ変換とは独立して動作する。")
    }

    private fun privacy(content: LinearLayout) {
        title(content, "プライバシー")
        card(content) {
            entry("プライバシーモード", "新しい入力から学習せず、カーソル周辺の本文も読み取らない",
                checked = settings.privateMode, onToggle = { settings.privateMode = it })
            divider()
            entry("カーソル周辺の本文を使う", "通常の入力欄で文脈に合う変換を行う",
                checked = settings.readEditorContext, onToggle = { settings.readEditorContext = it })
        }
        hint(content, "パスワード欄では設定にかかわらず本文を読み取らず、変換・学習を使いません。")
    }

    private fun emoji(content: LinearLayout) {
        title(content, "絵文字")
        card(content) {
            entry("絵文字を使う", "絵文字キー・パネル・候補の表示",
                checked = settings.emojiEnabled,
                onToggle = { settings.emojiEnabled = it })
        }
    }

    private fun tuner(content: LinearLayout) {
        title(content, "Tuner")
        val coreConfig = CoreConfig(coreDataDirectory(this))
        card(content) {
            entry("ユーザー学習を使う", "同じ変換を2回選び直すと、次から最初の候補にする",
                checked = coreConfig.boolean(CoreConfig.LEARNING_ENABLED) ?: true,
                onToggle = { coreConfig.set(CoreConfig.LEARNING_ENABLED, it); render() })
        }
        // 読めなければ entries が null で、一覧の代わりに理由を出す
        val listed = CoreLearning.list(this)
        val entries = listed.entries
        card(content, "学習の状況") {
            if (entries == null) {
                addView(text(listed.error ?: CoreLearning.UNAVAILABLE, 14f, muted = true).apply {
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                })
            } else {
                val pending = entries.count { !it.active }
                val lastUsed = entries.maxOfOrNull { it.usedMillis } ?: 0L
                entry("学習した変換", "${entries.size}件")
                if (pending > 0) {
                    divider()
                    entry("2回目を待っている", "${pending}件")
                }
                if (lastUsed > 0) {
                    divider()
                    entry("最終学習", formatDateTime(lastUsed))
                }
            }
        }
        if (!entries.isNullOrEmpty()) {
            card(content, "絞り込み") {
                entry("読み・候補を検索", tunerQuery.ifBlank { "すべて表示" }) {
                    val field = EditText(this@MainActivity).apply {
                        setSingleLine()
                        setText(tunerQuery)
                        hint = "読み、または候補"
                        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    }
                    AlertDialog.Builder(this@MainActivity).setTitle("読み・候補を検索").setView(field)
                        .setPositiveButton("検索") { _, _ ->
                            tunerQuery = field.text.toString().trim()
                            tunerLimit = 30
                            render()
                        }
                        .setNeutralButton("検索を解除") { _, _ -> tunerQuery = ""; tunerLimit = 30; render() }
                        .setNegativeButton(android.R.string.cancel, null).showStyled()
                }
                divider()
                entry("2回目を待つ項目だけ", "まだ有効になっていない変換",
                    checked = tunerPendingOnly, onToggle = { tunerPendingOnly = it; tunerLimit = 30; render() })
            }
        }
        val matches = entries.orEmpty().filter { learned ->
            (!tunerPendingOnly || !learned.active) &&
                (learned.reading.contains(tunerQuery, ignoreCase = true) ||
                    learned.text.contains(tunerQuery, ignoreCase = true))
        }
        card(content, "学習した変換") {
            val empty = when {
                entries == null -> listed.error ?: CoreLearning.UNAVAILABLE
                entries.isEmpty() -> "学習した変換はありません"
                matches.isEmpty() -> "条件に合う変換はありません"
                else -> null
            }
            if (empty != null) addView(text(empty, 14f, muted = true).apply {
                setPadding(dp(18), dp(18), dp(18), dp(18))
            })
            // デスクトップの設定画面と同じく、新しく使ったものから
            matches.take(tunerLimit).forEachIndexed { index, learned ->
                if (index > 0) divider()
                entry(learned.text,
                    learned.reading + if (learned.active) "" else "・2回目を待っている") {
                    confirmForget(learned)
                }
            }
            if (matches.size > tunerLimit) {
                divider()
                entry("さらに表示", "$tunerLimit / ${matches.size}件") {
                    tunerLimit += 30
                    render()
                }
            }
        }
        if (!entries.isNullOrEmpty()) {
            button(content, "学習した変換をすべて消す") {
                AlertDialog.Builder(this)
                    .setTitle("学習した変換をすべて消す")
                    .setMessage("選び直した変換の学習をすべて消しますか？英字・かなの学習や予測変換の語句は残ります。")
                    .setPositiveButton("すべて消す") { _, _ ->
                        showLearningResult(CoreLearning.clear(this))
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .showStyled()
            }
        }
        hint(content, "学習データはこの端末の中だけに保存され、ほかの端末やクラウドには送りません。パスワード欄では学習しません。")
    }

    private fun confirmForget(learned: LearnedConversion) {
        AlertDialog.Builder(this)
            .setTitle("学習した変換を忘れる")
            .setMessage("「${learned.reading} → ${learned.text}」を忘れますか？次から最初の候補にはなりません。")
            .setPositiveButton("忘れる") { _, _ ->
                showLearningResult(CoreLearning.forget(this, learned.reading))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showStyled()
    }

    private fun showLearningResult(result: app.meltype.keyboard.core.LearningResult) {
        val error = result.error
        if (error != null) AlertDialog.Builder(this).setMessage(error)
            .setPositiveButton(android.R.string.ok, null).showStyled()
        else render()
    }

    private fun formatDateTime(millis: Long): String {
        val date = Date(millis)
        return DateFormat.getDateFormat(this).format(date) + " " + DateFormat.getTimeFormat(this).format(date)
    }

    private fun dictionary(content: LinearLayout) {
        title(content, "ユーザー辞書")
        card(content) {
            entry("単語を登録", "読みと単語を入力する", "+") {
                editingWord = null
                navigate(Page.WORD_EDIT)
            }
        }
        // 読めなければ words が null で、一覧の代わりに理由を出す
        val listed = CoreUserDictionary.list(this)
        val words = listed.words
        card(content, "登録した単語") {
            val empty = when {
                words == null -> listed.error ?: "ユーザー辞書を読み込めませんでした"
                words.isEmpty() -> "登録した単語はありません"
                else -> null
            }
            if (empty != null) addView(text(empty, 14f, muted = true).apply { setPadding(dp(18), dp(18), dp(18), dp(18)) })
            // 設定アプリ (Windows・Mac・Linux) と同じく、新しく登録したものから
            words.orEmpty().asReversed().forEachIndexed { index, word ->
                if (index > 0) divider()
                entry(word.word, if (word.pos == UserWord.NOUN) word.reading else word.reading + "・" + word.pos) {
                    editingWord = word
                    navigate(Page.WORD_EDIT)
                }
            }
        }
        hint(content, "登録した単語は、読みを入力すると変換候補に出る。ほかの端末やクラウドには送らない。")
    }

    private fun models(content: LinearLayout) {
        title(content, "モデル")
        // 読めなければ models が空で、一覧の代わりに理由を出す
        val listed = CoreModelLibrary.list(this)
        val models = listed.models.orEmpty()
        val serverInstalled = LlamaServerLocation.isInstalled(this)
        val primary = models.firstOrNull { it.id == settings.importedModelId }
        val selectedName = when {
            !settings.zenzaiEnabled -> "Mozc のみ"
            primary != null -> primary.name
            else -> "Zenzai（モデル未選択）"
        }
        card(content, "使用するモデル") {
            entry("変換に使うモデル", selectedName, "✦") {
                val options = mutableListOf("Mozc のみ" to {
                    settings.zenzaiEnabled = false
                    settings.importedModelId = ""
                })
                models.forEach { model ->
                    options += "${model.name} · ${model.sha256.take(8)}" to {
                        settings.zenzaiEnabled = true
                        settings.importedModelId = model.id
                    }
                }
                val selected = when {
                    !settings.zenzaiEnabled -> 0
                    primary != null -> models.indexOf(primary) + 1
                    else -> 0
                }
                choose("変換に使うモデル", selected, options)
            }
        }
        hint(content, "Zenzai は互換性のある llama-server が必要です。利用できない場合は Mozc で変換します。")
        val alternatives = models.filter { it.id != settings.importedModelId }
        val secondary = alternatives.firstOrNull { it.id == settings.secondaryModelId }
        card(content, "追加モデル（試験機能）") {
            entry("追加モデル", secondary?.name ?: "使わない", "✦") {
                val options = mutableListOf("使わない" to { settings.secondaryModelId = "" })
                alternatives.forEach { model ->
                    options += "${model.name} · ${model.sha256.take(8)}" to {
                        settings.secondaryModelId = model.id
                    }
                }
                val selected = if (secondary == null) 0 else alternatives.indexOf(secondary) + 1
                choose("追加モデル", selected, options)
            }
        }
        hint(content, "２つのモデルを同時に動かし、追加モデルの結果を候補に加えます。メモリ使用量が増えます。")
        card(content, "ローカルモデル") {
            entry("取り込んだローカルモデルを許可する", "GGUF の取り込みと選択を有効にする",
                checked = settings.allowImportedModels,
                onToggle = { settings.allowImportedModels = it })
            divider()
            addView(text("配布元の SHA-256（任意）", 13f, muted = true),
                LinearLayout.LayoutParams(-1, -2).apply {
                    marginStart = dp(18); topMargin = dp(14)
                })
            addView(EditText(this@MainActivity).apply {
                setText(modelChecksum)
                hint = "64 桁の 16 進数（空なら確認しない）"
                setSingleLine(true)
                setTextColor(theme.text)
                setHintTextColor(theme.secondary)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        modelChecksum = s?.toString().orEmpty()
                    }
                })
            }, LinearLayout.LayoutParams(-1, -2).apply {
                marginStart = dp(14); marginEnd = dp(14); bottomMargin = dp(8)
            })
            divider()
            entry("GGUF を取り込む…", "手元の GGUF ファイルを選ぶ", "+") {
                if (!settings.allowImportedModels) {
                    modelMessage = "先に「取り込んだローカルモデルを許可する」を有効にしてください。"
                    modelMessageIsError = true
                    render()
                    return@entry
                }
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, 105)
            }
            divider()
            entry("選んだモデルの SHA-256 を再確認する", "取り込んだモデルの内容が保存時と同じか確認する") {
                verifyModels(models)
            }
        }
        if (listed.models == null) {
            hint(content, listed.error ?: "取り込んだモデルを一覧表示できませんでした。")
        }
        modelMessage?.let { message ->
            content.addView(text(message, 13f, muted = !modelMessageIsError),
                LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(8); marginEnd = dp(8) })
        }
        if (!serverInstalled) {
            hint(content, "llama-server が同梱されていません。ビルド時に android/tools/build-llama-server-android.sh を実行した APK を使ってください。")
        }
        hint(content, "モデルは端末内にだけ保存し、外部へは送りません。取り込みには zenz-v3.2-xsmall（21 MB）がおすすめです。プライバシーモードとパスワード欄では Zenzai を使わず、Mozc で変換します。")
    }

    /** ストレージアクセスフレームワークで選んだ GGUF を取り込む。写しと SHA-256 の計算は別スレッドで行う。 */
    private fun importModel(uri: Uri) {
        modelMessage = "モデルをコピーしています…"
        modelMessageIsError = false
        render()
        Thread {
            val name = displayName(uri)
            val temp = File(cacheDir, "pentype-model-import.gguf")
            try {
                contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IOException("ファイルを開けませんでした。")
                val result = CoreModelLibrary.import(this, temp, name, modelChecksum.ifBlank { null })
                runOnUiThread {
                    if (result.error != null) {
                        modelMessage = "モデルを取り込めませんでした。${result.error}"
                        modelMessageIsError = true
                    } else {
                        val entry = result.imported
                        if (entry != null) {
                            settings.importedModelId = entry.id
                            settings.zenzaiEnabled = true
                            modelMessage = "${entry.name} を取り込みました。SHA-256 ${entry.sha256}"
                        } else {
                            modelMessage = "モデルを取り込みました。"
                        }
                        modelMessageIsError = false
                    }
                    render()
                }
            } catch (error: IOException) {
                runOnUiThread {
                    modelMessage = "モデルを取り込めませんでした。${error.message}"
                    modelMessageIsError = true
                    render()
                }
            } finally {
                temp.delete()
            }
        }.start()
    }

    /** 選んでいるモデル (主・追加) の SHA-256 が保存時と同じか、別スレッドで確かめる。 */
    private fun verifyModels(models: List<ImportedModel>) {
        val targets = models.filter { it.id == settings.importedModelId || it.id == settings.secondaryModelId }
        if (targets.isEmpty()) {
            modelMessage = "確認するモデルが選ばれていません。"
            modelMessageIsError = true
            render()
            return
        }
        modelMessage = "取り込んだモデルの内容を確認しています…"
        modelMessageIsError = false
        render()
        Thread {
            val results = targets.map { model ->
                val result = CoreModelLibrary.verify(this, model.id)
                when {
                    result.error != null -> "${model.name} · ${model.sha256.take(8)}　確認できませんでした。${result.error}"
                    result.verified == true -> "${model.name} · ${model.sha256.take(8)}　保存時と一致"
                    else -> "${model.name} · ${model.sha256.take(8)}　保存時と不一致"
                }
            }
            runOnUiThread {
                modelMessage = results.joinToString("\n")
                modelMessageIsError = results.any { it.contains("不一致") || it.contains("できませんでした") }
                render()
            }
        }.start()
    }

    /** 選んだファイルの表示名。取れなければ GGUF。 */
    private fun displayName(uri: Uri): String {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0).takeIf { it.isNotBlank() } else null
            } ?: "GGUF"
        } catch (_: SecurityException) {
            "GGUF"
        }
    }

    private fun inputField(container: LinearLayout, label: String, value: String, example: String): EditText {
        container.addView(text(label, 13f, muted = true), LinearLayout.LayoutParams(-1, -2).apply {
            marginStart = dp(18); topMargin = dp(14)
        })
        val input = EditText(this).apply {
            setText(value)
            hint = example
            setSingleLine(true)
            setTextColor(theme.text)
            setHintTextColor(theme.secondary)
        }
        container.addView(input, LinearLayout.LayoutParams(-1, -2).apply {
            marginStart = dp(14); marginEnd = dp(14); bottomMargin = dp(8)
        })
        return input
    }

    private fun button(container: LinearLayout, label: String, action: (TextView) -> Unit) {
        container.addView(text(label, 16f, strong = true).apply {
            gravity = Gravity.CENTER
            background = this@MainActivity.background(theme.card, button = true)
            isClickable = true
            isFocusable = true
            setOnClickListener { action(this) }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
    }

    private fun wordEditor(content: LinearLayout) {
        val original = editingWord
        title(content, if (original == null) "単語を登録" else "単語を編集")
        lateinit var reading: EditText
        lateinit var word: EditText
        card(content) {
            setPadding(0, 0, 0, dp(8))
            reading = inputField(this, "読み", original?.reading.orEmpty(), "例　ぺんたいぷ")
            // ローマ字で打ったら、登録する読み (ひらがな) を出す。設定アプリと同じ
            val preview = text("", 13f, muted = true).apply { visibility = View.GONE }
            addView(preview, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(18) })
            reading.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val typed = s?.toString().orEmpty()
                    val hasLetters = typed.any { it in 'a'..'z' || it in 'A'..'Z' }
                    val kana = if (hasLetters) TypedReading.toHiragana(this@MainActivity, typed) else null
                    preview.text = if (kana != null) "→ " + kana else ""
                    preview.visibility = if (kana != null) View.VISIBLE else View.GONE
                }
            })
            word = inputField(this, "単語", original?.word.orEmpty(), "例　PenType")
        }
        val error = text("", 13f, muted = true).apply { visibility = View.GONE }
        content.addView(error, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(8) })
        fun failed(message: String) {
            error.text = message
            error.visibility = View.VISIBLE
        }
        button(content, "保存") {
            // 英字の読みをひらがなにできなければ、登録しない (英字のまま残ると変換に出ない)
            val kana = TypedReading.toHiragana(this@MainActivity, reading.text.toString())
            if (kana == null) {
                failed(CoreUserDictionary.UNAVAILABLE)
                return@button
            }
            // 登録できない理由 (読みの先頭の # など) は Core が返す。設定アプリと同じ文
            val result = if (original == null) CoreUserDictionary.add(this@MainActivity, kana, word.text.toString())
                else CoreUserDictionary.edit(this@MainActivity, original, kana, word.text.toString())
            val problem = result.error
            if (problem == null) navigate(Page.DICTIONARY) else failed(problem)
        }
        if (original != null) {
            // 確かめの画面を出さず、2 回目のタップで消す。
            var confirming = false
            button(content, "削除") { label ->
                if (!confirming) {
                    confirming = true
                    label.text = "もう一度タップして削除"
                } else {
                    val problem = CoreUserDictionary.remove(this@MainActivity, original).error
                    if (problem == null) navigate(Page.DICTIONARY) else failed(problem)
                }
            }
        }
        button(content, "キャンセル") { navigate(Page.DICTIONARY) }
    }

}
