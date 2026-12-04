// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import app.meltype.keyboard.input.Direction

/** キーボード内に案内を描き、入力中のタッチは元のキーが持ち続ける。 */
internal class FlickGuidePopup(context: Context) {
    private val density = context.resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val box = RectF()

    fun draw(canvas: Canvas, choices: List<String>, direction: Direction, palette: Palette,
             anchor: RectF, width: Int, height: Int) {
        val geometry = FlickGuideGeometry.atKey(anchor.centerX(), anchor.centerY(), 29f * density, width, height) ?: return
        val half = geometry.cell / 2f - .7f * density
        if (half <= 0f) return
        for (side in Direction.entries) {
            val choice = choices.getOrNull(side.ordinal).orEmpty()
            if (choice.isEmpty()) continue
            val (x, y) = geometry.center(side)
            box.set(x - half, y - half, x + half, y + half)
            val selected = direction == side
            paint.color = if (selected) palette.accent else palette.key
            canvas.drawRoundRect(box, 5f * density, 5f * density, paint)
            textPaint.color = if (selected) palette.onAccent else palette.text
            textPaint.textSize = minOf(18f * density, box.height() * .78f)
            val labelWidth = textPaint.measureText(choice)
            if (labelWidth > box.width() * .86f) textPaint.textSize *= box.width() * .86f / labelWidth
            val metrics = textPaint.fontMetrics
            canvas.drawText(choice, box.centerX(), box.centerY() - (metrics.ascent + metrics.descent) / 2, textPaint)
        }
    }
}
