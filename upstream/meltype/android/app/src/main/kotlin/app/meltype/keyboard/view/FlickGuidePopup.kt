// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.widget.PopupWindow
import app.meltype.keyboard.input.Direction

/** 指を離すまで元のキーにイベントを渡し、選択方向だけを案内する。 */
internal class FlickGuidePopup(private val context: Context) {
    private var popup: PopupWindow? = null
    private var guide: Guide? = null

    fun show(anchor: View, x: Float, y: Float, keySize: Float, choices: List<String>, direction: Direction) {
        if (!anchor.isAttachedToWindow || choices.size != 5) return
        if (popup != null) { select(direction); return }
        val density = context.resources.displayMetrics.density
        val cell = keySize.coerceIn(42f * density, 58f * density)
        val size = (cell * 3f).toInt()
        val position = IntArray(2)
        anchor.getLocationOnScreen(position)
        val display = context.resources.displayMetrics
        val left = (position[0] + x - size / 2f).toInt().coerceIn(0, (display.widthPixels - size).coerceAtLeast(0))
        val top = (position[1] + y - size / 2f).toInt().coerceIn(0, (display.heightPixels - size).coerceAtLeast(0))
        val view = Guide(context, choices, direction)
        val window = PopupWindow(view, size, size, false).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = 10f * density
            isTouchable = false
            isOutsideTouchable = false
        }
        guide = view
        popup = window
        window.showAtLocation(anchor, Gravity.TOP or Gravity.START, left, top)
    }

    fun select(direction: Direction) {
        guide?.let { it.direction = direction; it.invalidate() }
    }

    fun dismiss() {
        popup?.dismiss()
        popup = null
        guide = null
    }

    private class Guide(context: Context, private val choices: List<String>, var direction: Direction) : View(context) {
        private val palette = Palette.of(context)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        private val box = RectF()
        override fun onDraw(canvas: Canvas) {
            val cell = width / 3f
            val locations = listOf(1 to 1, 0 to 1, 1 to 0, 2 to 1, 1 to 2)
            locations.forEachIndexed { index, (column, row) ->
                val choice = choices[index]
                if (choice.isEmpty()) return@forEachIndexed
                val inset = resources.displayMetrics.density
                box.set(column * cell + inset, row * cell + inset, (column + 1) * cell - inset, (row + 1) * cell - inset)
                val selected = direction.ordinal == index
                paint.color = if (selected) palette.accent else palette.key
                canvas.drawRoundRect(box, 10f * inset, 10f * inset, paint)
                textPaint.color = if (selected) palette.onAccent else palette.text
                textPaint.textSize = 23f * inset
                val metrics = textPaint.fontMetrics
                canvas.drawText(choice, box.centerX(), box.centerY() - (metrics.ascent + metrics.descent) / 2, textPaint)
            }
        }
    }
}
