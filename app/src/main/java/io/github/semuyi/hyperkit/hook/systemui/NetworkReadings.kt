package io.github.semuyi.hyperkit.hook.systemui

import java.util.Locale

internal fun wifiGeneration(standard: Int): Int = when (standard) {
    5, 6 -> standard
    7, 8 -> 7 // HyperOS uses both values for the Wi-Fi 7 badge.
    else -> 0
}

internal data class Traffic(val time: Long, val tx: Long, val rx: Long) {
    fun speedsSince(last: Traffic?): Pair<String, String>? {
        if (last == null || time <= last.time || tx < last.tx || rx < last.rx || last.tx < 0 || last.rx < 0) return null
        val seconds = (time - last.time) / 1000.0
        return "↑" + rate((tx - last.tx) / seconds) to "↓" + rate((rx - last.rx) / seconds)
    }
}

internal fun rate(bytes: Double): String {
    val unit = when {
        bytes >= 1024.0 * 1024 * 1024 -> 3
        bytes >= 1024.0 * 1024 -> 2
        else -> 1
    }
    val value = bytes / (1L shl (unit * 10))
    val number = if (value in 0.05..9.95) String.format(Locale.ROOT, "%.1f", value)
        else String.format(Locale.ROOT, "%.0f", value)
    return number + "KMG"[unit - 1] + "/s"
}
