package io.github.semuyi.hyperkit.config

import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Keep the whole percentage in its host, including a wider three-digit value. */
internal fun labelOffset(extent: Int, label: Int, percent: Int): Int {
    val available = (extent - label).coerceAtLeast(0)
    if (percent == 50) return available / 2
    return (extent * (percent / 100f) - label / 2f).roundToInt().coerceIn(0, available)
}

internal data class LabelPoint(val x: Int, val y: Int)

internal fun sliderRadius(w: Int, h: Int) = minOf(w, h) * .38f

/** Keep the corners of the text box inside the slider, without restricting movement along its flat sides. */
internal fun sliderPoint(w: Int, h: Int, textWidth: Int, textHeight: Int, position: Placement): LabelPoint {
    val wide = w > h
    val x = labelOffset(w, textWidth, position.x)
    val y = labelOffset(h, textHeight, position.y)
    val shortSpace = (if (wide) h - textHeight else w - textWidth).coerceAtLeast(0)
    val longSpace = (if (wide) w - textWidth else h - textHeight).coerceAtLeast(0)
    val radius = sliderRadius(w, h)
    val inner = radius * .95f
    fun inset(fromEdge: Int): Int {
        val d = (radius - fromEdge).coerceIn(0f, inner)
        return ceil(radius - sqrt(inner * inner - d * d)).toInt()
    }
    val along = if (wide) x else y
    val across = if (wide) y else x
    val diagonal = ceil(radius - inner * .7071f).toInt()
    val side = minOf(shortSpace / 2, diagonal, inset(minOf(along, longSpace - along)))
    val a = across.coerceIn(side, shortSpace - side)
    val end = minOf(longSpace / 2, inset(minOf(a, shortSpace - a)))
    val b = along.coerceIn(end, longSpace - end)
    return if (wide) LabelPoint(b, a) else LabelPoint(a, b)
}

internal fun overFill(progress: Int, start: Int, length: Int, extent: Int, reversed: Boolean): Boolean {
    if (extent <= 0 || progress <= 0) return false
    val center = (start + length / 2f).coerceIn(0f, extent.toFloat())
    return progress * extent >= (if (reversed) extent - center else center) * 100f
}

internal fun LayoutTarget.drag(
    origin: Placement, dx: Float, dy: Float, width: Int, height: Int, pixelsPerDp: Float, afterBattery: Boolean,
): Placement {
    if (width <= 0 || height <= 0 || pixelsPerDp <= 0f) return origin
    val x = when {
        slider -> dx * 100 / width
        this == LayoutTarget.READINGS && !afterBattery -> -dx / pixelsPerDp
        else -> dx / pixelsPerDp
    }
    val y = if (slider) dy * 100 / height else dy / pixelsPerDp
    return constrain(origin.copy(x = origin.x + x.roundToInt(), y = origin.y + y.roundToInt()))
}
