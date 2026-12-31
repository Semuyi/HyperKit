package io.github.semuyi.hyperkit.config

import android.content.SharedPreferences

/** Status bar offsets use dp. Slider coordinates refer to the center of the label, in percent. */
internal data class Placement(val x: Int = 0, val y: Int = 0, val scale: Int = 100) {
    val factor get() = scale / 100f
}

internal data class ElementLayout(
    val normal: Placement = Placement(),
    val horizontal: Placement? = null,
    val afterBattery: Boolean = false,
) {
    fun position(wide: Boolean) = if (wide) horizontal ?: normal else normal
    fun withPosition(wide: Boolean, value: Placement) =
        if (wide && horizontal != null) copy(horizontal = value) else copy(normal = value)
}

private val sliderDefaults = ElementLayout(Placement(50, 15), Placement(50, 50))

internal enum class LayoutTarget(
    val key: String,
    val xRange: IntRange,
    val yRange: IntRange = -10..10,
    val defaults: ElementLayout = ElementLayout(),
) {
    CLOCK("layout_clock", -48..48),
    SPEED("layout_speed", -24..24),
    WIFI_BADGE("layout_wifi_badge", -12..12),
    BATTERY_DIGITS("layout_battery_digits", -12..12),
    PERCENT_MARK("layout_battery_percent", -10..10),
    // Reserve the horizontal gap on the selected side, so the label can grow with its content.
    READINGS("layout_battery_readings", 0..24, defaults = ElementLayout(Placement(3))),
    BRIGHTNESS("layout_brightness", 0..100, 0..100, sliderDefaults),
    VOLUME("layout_volume", 0..100, 0..100, sliderDefaults);

    val slider get() = defaults.horizontal != null
    val scaleRange get() = 60..160

    fun constrain(p: Placement) = Placement(
        p.x.coerceIn(xRange), p.y.coerceIn(yRange), p.scale.coerceIn(scaleRange),
    )

    /** One preference per element keeps moves, rotations and resets atomic for remote listeners. */
    fun encode(layout: ElementLayout): String {
        if (layout == defaults) return ""
        require(layout.normal == constrain(layout.normal))
        require(slider == (layout.horizontal != null))
        require(this == READINGS || !layout.afterBattery)
        val p = layout.normal
        val first = "${p.x},${p.y},${p.scale}"
        val h = layout.horizontal
        return when {
            h != null -> {
                require(h == constrain(h))
                "$first,${h.x},${h.y},${h.scale}"
            }
            this == READINGS -> "$first,${if (layout.afterBattery) 1 else 0}"
            else -> first
        }
    }

    fun parse(raw: String?): ElementLayout? {
        if (raw.isNullOrEmpty()) return defaults
        if (raw.length > 32) return null
        val parts = raw.split(',')
        val count = when { slider -> 6; this == READINGS -> 4; else -> 3 }
        if (parts.size != count) return null
        val v = parts.map { it.toIntOrNull() ?: return null }
        fun placement(i: Int) = Placement(v[i], v[i + 1], v[i + 2]).takeIf { it == constrain(it) }
        val normal = placement(0) ?: return null
        if (this == READINGS && v[3] !in 0..1) return null
        val horizontal = if (slider) placement(3) ?: return null else null
        return ElementLayout(normal, horizontal, this == READINGS && v[3] == 1)
    }

    fun read(prefs: SharedPreferences?): ElementLayout {
        val stored = try { prefs?.getString(key, null) } catch (_: ClassCastException) { null }
        return parse(stored) ?: defaults
    }
}
