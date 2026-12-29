package io.github.semuyi.hyperkit.hook.systemui

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class BatteryReading(
    val charging: Boolean,
    val voltageMv: Int?,
    val temperatureTenths: Int?,
    val currentUa: Int?,
) {
    fun format(power: Boolean, temperature: Int, current: Int, split: Boolean): String {
        fun visible(mode: Int) = mode == 1 || mode == 2 && charging
        val readings = mutableListOf<String>()
        val ua = currentUa?.takeUnless { it == Int.MIN_VALUE || it == Int.MAX_VALUE }
        if (power && charging && voltageMv != null && voltageMv > 0 && ua != null) {
            val watts = abs(ua.toDouble()) * voltageMv / 1_000_000_000
            readings += String.format(Locale.ROOT, "%.1fW", watts)
        }
        if (visible(temperature) && temperatureTenths != null) {
            readings += String.format(Locale.ROOT, "%.1f℃", temperatureTenths / 10.0)
        }
        if (visible(current) && ua != null) {
            val ma = (ua / 1000.0).roundToInt()
            readings += (if (ma > 0) "+" else "") + ma + "mA"
        }
        if (!split || readings.size < 2) return readings.joinToString(" ")
        val bottom = readings.removeAt(readings.lastIndex)
        return readings.joinToString(" ") + "\n" + bottom
    }
}
