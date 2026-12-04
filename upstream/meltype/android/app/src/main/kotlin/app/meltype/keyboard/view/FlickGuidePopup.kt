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
    private val palette = Palette.of(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val box = RectF()

    fun draw(canvas: Canvas, choices: List<String>, direction: Direction,
             x: Float, y: Float, keySize: Float, width: Int, height: Int) {
        if (choices.size != 5 || width <= 0 || height <= 0) return
        // 案内が View の端で切れないよう、中央を内側へ寄せる。
        val cell = minOf(keySize, 58f * density, width / 3f, height / 3f)
        if (cell <= 0f) return
        val half = cell * 1.5f
        val centerX = x.coerceIn(half, width - half)
        val centerY = y.coerceIn(half, height - half)
        val left = centerX - half
        val top = centerY - half
        val locations = listOf(1 to 1, 0 to 1, 1 to 0, 2 to 1, 1 to 2)
        locations.forEachIndexed { index, (column, row) ->
            val choice = choices[index]
            if (choice.isEmpty()) return@forEachIndexed
            box.set(left + column * cell + density, top + row * cell + density,
                left + (column + 1) * cell - density, top + (row + 1) * cell - density)
            val selected = direction.ordinal == index
            paint.color = if (selected) palette.accent else palette.key
            canvas.drawRoundRect(box, 10f * density, 10f * density, paint)
            textPaint.color = if (selected) palette.onAccent else palette.text
            textPaint.textSize = 23f * density
            val metrics = textPaint.fontMetrics
            canvas.drawText(choice, box.centerX(), box.centerY() - (metrics.ascent + metrics.descent) / 2, textPaint)
        }
    }
}
