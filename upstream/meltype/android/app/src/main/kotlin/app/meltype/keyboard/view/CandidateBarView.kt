// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import app.meltype.keyboard.core.DisplayCandidate
import app.meltype.keyboard.Settings

/** 変換候補を横に並べる。高さは候補が空でも変わらず、画面サイズに応じて決まる。 */
class CandidateBarView(context: Context) : HorizontalScrollView(context) {
    var onPick: ((index: Int) -> Unit)? = null

    private var palette = Palette.of(context)
    private var candidateTextSize = 17

    internal fun applyAppearance(settings: Settings) {
        val nextPalette = Palette.of(context)
        val size = settings.candidateTextSize
        val style = if (settings.glassButtonsEnabled) settings.buttonGlassStyle else null
        if (nextPalette == palette && size == candidateTextSize && style == glassStyle) return
        palette = nextPalette
        candidateTextSize = size
        glassStyle = style
        styleCandidates()
    }

    private val density = resources.displayMetrics.density

    internal var glassStyle: GlassStyle? = null
        private set

    var heightPercent = 100
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    var keyboardHeight = KeyboardHeight.Standard
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    private val candidateGlass by lazy { PrismalSurface(context, cacheSize = 32) }
    private val row = object : LinearLayout(context) {
        private val visible = Rect()

        override fun dispatchDraw(canvas: Canvas) {
            val style = glassStyle
            if (style != null && canvas.getClipBounds(visible)) {
                val gap = (2 * density).toInt()
                // 背景は見えている候補だけに描き、同じサイズと色のシェーダーを共有する。
                for (index in 0 until childCount) {
                    val child = getChildAt(index)
                    if (child.right <= visible.left || child.left >= visible.right) continue
                    val selected = index == shownSelected
                    val base = if (selected) palette.accent else palette.key
                    val save = canvas.save()
                    canvas.translate(child.left.toFloat(), child.top + gap.toFloat())
                    candidateGlass.draw(canvas, child.width, child.height - 2 * gap,
                        if (selected) base else palette.accent, base, 12 * density,
                        if (selected) (style.surfaceAlpha + 72).coerceAtMost(255) else style.surfaceAlpha,
                        style, lens = true)
                    canvas.restoreToCount(save)
                }
            }
            super.dispatchDraw(canvas)
        }
    }.apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding((7 * density).toInt(), 0, (7 * density).toInt(), 0)
    }
    private var shown: List<DisplayCandidate> = emptyList()
    private var shownSelected: Int? = null

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        setBackgroundColor(Color.TRANSPARENT)
        setPadding((6*density).toInt(), 0, (6*density).toInt(), 0)
        clipToPadding = false
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    fun show(candidates: List<DisplayCandidate>, selected: Int?) {
        if (candidates == shown && selected == shownSelected) return
        if (candidates != shown) {
            row.removeAllViews()
            val pad = (17 * density).toInt()
            candidates.forEachIndexed { i, c ->
                val tv = TextView(context).apply {
                    text = c.text
                    contentDescription = "変換候補: " + c.text
                    gravity = Gravity.CENTER
                    setPadding(pad, 0, pad, 0)
                    minWidth = (64*density).toInt()
                    // TextView.minWidth constrains text, but View.minimumWidth
                    // establishes a touch target. Both are required.
                    minimumWidth = (64*density).toInt()
                    isSingleLine = true
                    includeFontPadding = true
                    typeface = Typeface.DEFAULT
                    // 背景の変換で一覧が入れ替わったら、前の一覧のタップを新しい一覧に使わない。
                    setOnClickListener { if (parent == row) onPick?.invoke(i) }
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
                lp.marginStart = (3*density).toInt()
                lp.marginEnd = (3*density).toInt()
                row.addView(tv, lp)
            }
            // 並びが変わったら先頭から見せる（前の並びを横に送った位置のままだと、第一候補が隠れる）。
            scrollTo(0, 0)
        }
        shown = candidates
        shownSelected = selected
        styleCandidates()
        if (selected != null && selected in 0 until row.childCount) {
            val target = row.getChildAt(selected)
            post { scrollIntoView(target) }
        }
    }

    private fun styleCandidates() {
        for (i in 0 until row.childCount) {
            val view = row.getChildAt(i) as TextView
            val selected = i == shownSelected
            view.setTextSize(TypedValue.COMPLEX_UNIT_SP, candidateTextSize.toFloat())
            view.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            view.setTextColor(when {
                selected && glassStyle != null -> palette.onAccent
                selected -> palette.pill
                else -> palette.text
            })
        }
        row.invalidate()
    }

    private fun scrollIntoView(v: View) {
        val left = v.left
        val right = v.right
        when {
            left < scrollX -> scrollTo(left, 0)
            right > scrollX + width -> scrollTo(right - width, 0)
        }
    }

    /** 画面が回ったら、作り直されなくても、その向きの高さで測り直す。 */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        palette = Palette.of(context)
        styleCandidates()
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthDp = MeasureSpec.getSize(widthMeasureSpec) / density
        val heightDp = maxOf(
            resources.configuration.screenHeightDp.toFloat(),
            resources.displayMetrics.heightPixels / density,
        )
        val barHeight = (KeyboardHeights.forViewport(widthDp, heightDp, keyboardHeight, heightPercent).barDp * density).toInt()
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(barHeight, MeasureSpec.EXACTLY))
    }
}
