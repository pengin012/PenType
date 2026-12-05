// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import app.meltype.keyboard.core.CoreChoice

/** 変換候補を横に並べる。高さは候補が空でも変わらず、画面サイズに応じて決まる。 */
internal class CandidateBarView(context: Context) : HorizontalScrollView(context) {
    var onPick: ((CoreChoice) -> Unit)? = null

    private var palette = Palette.of(context)
    private val density = resources.displayMetrics.density

    var keyboardHeight = KeyboardHeight.Standard
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    private val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        // 複数の指で別々の変換候補を同時に押さない。
        isMotionEventSplittingEnabled = false
        // Also restores the 12dp leading/trailing inset visible on iOS.
        setPadding((7*density).toInt(), 0, (7*density).toInt(), 0)
    }
    private var shown: List<CoreChoice> = emptyList()
    private var shownSelected: Int? = null
    private var touchedCandidate: View? = null

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        setBackgroundColor(Color.TRANSPARENT)
        setPadding((6*density).toInt(), 0, (6*density).toInt(), 0)
        clipToPadding = false
        addView(row, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT))
    }

    fun show(candidates: List<CoreChoice>, selected: Int?) {
        if (candidates == shown && selected == shownSelected) return
        val candidatesChanged = candidates != shown
        val previousSelected = shownSelected
        if (candidatesChanged) {
            // タップ中の候補だけ入れ替え、離した指で更新後の候補が選ばれないようにする。
            val touchedIndex = touchedCandidate?.let(row::indexOfChild) ?: -1
            if (touchedIndex >= 0) {
                row.removeViewAt(touchedIndex)
                row.addView(candidateView(touchedIndex), touchedIndex, candidateLayoutParams())
            }
            touchedCandidate = null
            // 候補は打つたびに変わるので、それ以外の TextView は使い回す
            // (並びの位置は変わらない。増えた分だけ足し、余った分だけ末尾から外す)。
            for (i in candidates.indices) {
                val tv = row.getChildAt(i) as? TextView ?: candidateView(i).also { row.addView(it, candidateLayoutParams()) }
                if (tv.text.toString() != candidates[i].label) {
                    tv.text = candidates[i].label
                    tv.contentDescription = "変換候補: " + candidates[i].label
                }
            }
            while (row.childCount > candidates.size) row.removeViewAt(row.childCount - 1)
            // 並びが変わったら先頭から見せる（前の並びを横に送った位置のままだと、第一候補が隠れる）。
            scrollTo(0, 0)
        }
        shown = candidates
        shownSelected = selected
        if (candidatesChanged) {
            for (i in 0 until row.childCount) styleChild(i, selected)
        } else {
            // 選択だけ変わったときは、関係する 2 件だけ塗り直す。
            previousSelected?.let { styleChild(it, selected) }
            selected?.let { styleChild(it, selected) }
        }
        if (selected != null && (candidatesChanged || selected != previousSelected) && selected in 0 until row.childCount) {
            val target = row.getChildAt(selected)
            post {
                if (shownSelected == selected && target.parent == row) scrollIntoView(target)
            }
        }
    }

    private fun candidateView(index: Int): TextView {
        return TextView(context).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            gravity = Gravity.CENTER
            minWidth = (64 * density).toInt()
            // TextView.minWidth constrains text, but View.minimumWidth
            // establishes a touch target. Both are required.
            minimumWidth = (64 * density).toInt()
            isSingleLine = true
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (240 * density).toInt()
            includeFontPadding = true
            typeface = Typeface.DEFAULT
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> touchedCandidate = view
                    MotionEvent.ACTION_CANCEL -> if (touchedCandidate === view) touchedCandidate = null
                }
                false
            }
            setOnClickListener {
                if (touchedCandidate === this) touchedCandidate = null
                if (parent == row) shown.getOrNull(index)?.let { onPick?.invoke(it) }
            }
        }
    }

    private fun candidateLayoutParams(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT)
        lp.marginStart = (3 * density).toInt()
        lp.marginEnd = (3 * density).toInt()
        return lp
    }

    private fun styleChild(i: Int, selected: Int?) {
        val tv = row.getChildAt(i) as? TextView ?: return
        val on = i == selected
        val color = if (on) palette.onPill else palette.text
        if (tv.isSelected != on || tv.currentTextColor != color || tv.background == null) {
            tv.isSelected = on
            val chip = GradientDrawable().apply {
                setColor(if (on) palette.pill else palette.key)
                cornerRadius = 12 * density
            }
            val inset = (4 * density).toInt()
            tv.background = InsetDrawable(chip, 0, inset, 0, inset)
            val horizontal = (17 * density).toInt()
            tv.setPadding(horizontal, inset, horizontal, inset)
            tv.setTextColor(color)
        }
        val typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        if (tv.typeface != typeface) tv.typeface = typeface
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
        // 色が替わっているので、表示中の候補をすべて塗り直す。
        for (i in 0 until row.childCount) {
            row.getChildAt(i).background = null
            styleChild(i, shownSelected)
        }
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val widthDp = MeasureSpec.getSize(widthMeasureSpec) / density
        val heightDp = maxOf(
            resources.configuration.screenHeightDp.toFloat(),
            resources.displayMetrics.heightPixels / density,
        )
        val barHeight = (KeyboardHeights.forViewport(widthDp, heightDp, keyboardHeight).barDp * density).toInt()
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(barHeight, MeasureSpec.EXACTLY))
    }
}
