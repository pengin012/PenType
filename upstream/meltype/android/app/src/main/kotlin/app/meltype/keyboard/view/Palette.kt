// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Meltype Contributors
package app.meltype.keyboard.view

import android.content.Context
import android.content.res.Configuration

data class Palette(
    val background: Int,
    val key: Int,
    val functionKey: Int,
    val keyPressed: Int,
    val functionKeyPressed: Int,
    /** あa と確定キー（両端が半円のキー）の色と、その上に描く文字や絵の色。 */
    val pill: Int,
    val pillPressed: Int,
    val onPill: Int,
    /** フリックの案内の中の色と、ふちの線の色。キーと見分けがつく色にする。 */
    val popup: Int,
    val popupOutline: Int,
    val text: Int,
    val subText: Int,
    val accent: Int,
    /** [accent] で塗った上に書く文字の色。 */
    val onAccent: Int,
) {
    companion object {
        private fun create(dark: Boolean): Palette = Palette(
            background = if (dark) 0xEA142329.toInt() else 0xEAE8F2EF.toInt(),
            key = if (dark) 0xFF263A3F.toInt() else 0xFFFBFDFC.toInt(),
            functionKey = if (dark) 0xFF314C4D.toInt() else 0xFFD4E9E4.toInt(),
            keyPressed = if (dark) 0xFF365352.toInt() else 0xFFD6E7E2.toInt(),
            functionKeyPressed = if (dark) 0xFF42645F.toInt() else 0xFFB4D8CE.toInt(),
            pill = if (dark) 0xFF65DCC8.toInt() else 0xFF086B62.toInt(),
            pillPressed = if (dark) 0xFF45BAA9.toInt() else 0xFF07584F.toInt(),
            onPill = if (dark) 0xFF102B27.toInt() else 0xFFFFFFFF.toInt(),
            popup = if (dark) 0xFF47605A.toInt() else 0xFFAED7CB.toInt(),
            popupOutline = if (dark) 0xFFA1DCCF.toInt() else 0xFF246256.toInt(),
            text = if (dark) 0xFFEEF7F4.toInt() else 0xFF182A29.toInt(),
            subText = if (dark) 0xFFC1D8D1.toInt() else 0xFF3E5E58.toInt(),
            accent = if (dark) 0xFF65DCC8.toInt() else 0xFF086B62.toInt(),
            onAccent = if (dark) 0xFF102B27.toInt() else 0xFFFFFFFF.toInt(),
        )

        internal val light by lazy { create(false) }
        internal val dark by lazy { create(true) }

        fun of(context: Context): Palette {
            val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return if (night == Configuration.UI_MODE_NIGHT_YES) dark else light
        }
    }
}
