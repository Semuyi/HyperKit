package io.github.semuyi.hyperkit.config

import kotlin.math.roundToInt

/** Percentages of the physical display. A missing rectangle keeps the vendor's three presets. */
internal data class BarrageArea(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    init {
        require(left in 0..(100 - MIN_WIDTH) && right in left + MIN_WIDTH..100)
        require(top in 0..(100 - MIN_HEIGHT) && bottom in top + MIN_HEIGHT..100)
    }

    val width get() = right - left
    val height get() = bottom - top
    fun encode() = "$left,$top,$right,$bottom"

    fun move(dx: Int, dy: Int): BarrageArea {
        val x = (left + dx).coerceIn(0, 100 - width)
        val y = (top + dy).coerceIn(0, 100 - height)
        return BarrageArea(x, y, x + width, y + height)
    }

    /** An edge is -1 for the start side, 1 for the end side and 0 for neither side. */
    fun adjust(xEdge: Int, yEdge: Int, dx: Int, dy: Int): BarrageArea {
        if (xEdge == 0 && yEdge == 0) return move(dx, dy)
        return BarrageArea(
            if (xEdge < 0) (left + dx).coerceIn(0, right - MIN_WIDTH) else left,
            if (yEdge < 0) (top + dy).coerceIn(0, bottom - MIN_HEIGHT) else top,
            if (xEdge > 0) (right + dx).coerceIn(left + MIN_WIDTH, 100) else right,
            if (yEdge > 0) (bottom + dy).coerceIn(top + MIN_HEIGHT, 100) else bottom,
        )
    }

    fun pixels(screenWidth: Int, screenHeight: Int): IntArray {
        fun Int.of(size: Int) = (this * .01f * size).roundToInt()
        val x = left.of(screenWidth)
        val y = top.of(screenHeight)
        return intArrayOf(x, y, right.of(screenWidth) - x, bottom.of(screenHeight) - y)
    }

    companion object {
        const val MIN_WIDTH = 25
        const val MIN_HEIGHT = 15
        fun parse(text: String?): BarrageArea? {
            val parts = text?.split(',') ?: return null
            if (parts.size != 4) return null
            val v = parts.map { it.toIntOrNull() ?: return null }
            return runCatching { BarrageArea(v[0], v[1], v[2], v[3]) }.getOrNull()
        }

        fun key(landscape: Boolean) = if (landscape) Config.KEY_LANDSCAPE_AREA else Config.KEY_PORTRAIT_AREA
    }
}
