package io.github.semuyi.hyperkit.hook.systemui

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.TypedValue
import android.view.Display
import android.widget.TextView
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.SystemOption.*
import java.time.LocalDateTime
import java.lang.ref.WeakReference
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.WeakHashMap

internal class ClockHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val options = arrayOf(SECONDS, DATE, PAD_HOUR, MERIDIEM, LANDSCAPE, TABULAR, FONT, WEIGHT, SIZE, ISLAND_CLOCK)
    private val enabled get() = ui[LayoutTarget.CLOCK] != LayoutTarget.CLOCK.defaults || options.any(ui::on)
    private class Style(text: TextView) {
        val typeface: Typeface = text.typeface ?: Typeface.DEFAULT
        val size = text.textSize
        val features = text.fontFeatureSettings
        val left = text.translationX
        val top = text.translationY
        var moved = false
    }
    private val original = WeakHashMap<TextView, Style>()
    private val formatters = mutableMapOf<String, DateTimeFormatter>()
    private var locale: Locale? = null
    private var islandLeft = 0
    private var listening = false
    private var active: WeakReference<TextView>? = null
    private val tick = Runnable { ui.safely { redraw() } }

    fun install() {
        bar.observe { root ->
            if (!listening) {
                listening = true
                ui.receive(root.context.applicationContext, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF) {
                    if (it.action == Intent.ACTION_SCREEN_ON) redraw() else ui.main.removeCallbacks(tick)
                }
            }
            redraw()
        }
        ui.after("$VIEWS.MiuiClock", "updateTime", 0) {
            val clock = it.thisObject as TextView
            if (clock.javaClass.name == "$VIEWS.MiuiClock" && clock.hasParent(BAR) && enabled) {
                bar.fromChild(clock)
                draw(clock)
            }
        }
        ui.after("$SB.StatusBarIslandControllerImpl\$IslandStateHandler", "islandUpdate", 2) {
            val handler = it.thisObject ?: return@after
            islandLeft = if (handler.read("islandShowing") == true) (handler.read("islandRect") as Rect).left else 0
            if (ui.on(ISLAND_CLOCK)) ui.main.post {
                ui.safely(ISLAND_CLOCK) { bar.view?.named("clock")?.call("updateTime") }
            }
        }
        ui.watch(*options, layouts = setOf(LayoutTarget.CLOCK)) {
            restore()
            redraw()
        }
        ui.onDispose { restore() }
    }

    private fun restore() {
        ui.main.removeCallbacks(tick)
        val copy = original.toMap()
        original.clear()
        for ((view, style) in copy) {
            view.typeface = style.typeface
            view.fontFeatureSettings = style.features
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, style.size)
            if (style.moved) {
                view.translationX = style.left
                view.translationY = style.top
            }
            if (view.isAttachedToWindow) view.call("updateTime")
        }
    }

    private fun redraw() {
        ui.main.removeCallbacks(tick)
        if (!enabled) return
        val clock = active?.get()?.takeIf { it.isAttachedToWindow } ?: bar.view?.named("clock") as? TextView ?: return
        draw(clock)
    }

    private fun draw(clock: TextView) {
        if (clock.display?.displayId != 0) return
        if (active?.get() !== clock) active = WeakReference(clock)
        val style = original.getOrPut(clock) { Style(clock) }
        val config = clock.resources.configuration
        val landscape = if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) ui[LANDSCAPE] else 0
        val face = clockTypeface(style.typeface, ui[FONT], ui[WEIGHT])
        if (clock.typeface != face) clock.typeface = face
        val features = if (ui.on(TABULAR)) "'tnum' 1, 'pnum' 0" else style.features
        if (clock.fontFeatureSettings != features) clock.fontFeatureSettings = features
        val layout = ui[LayoutTarget.CLOCK].normal
        val density = clock.resources.displayMetrics.density
        val step = clockSizeStep(ui[SIZE])
        val size = (style.size + step * density) * layout.factor
        if (size > 0 && clock.textSize != size) clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
        if (layout.x != 0 || layout.y != 0) {
            clock.translationX = style.left + layout.x * density
            clock.translationY = style.top + layout.y * density
            style.moved = true
        }

        val system24 = DateFormat.is24HourFormat(clock.context)
        val period = when (ui[MERIDIEM]) {
            1 -> true
            2 -> false
            else -> !system24 && clock.read("mAmPmStyle") == 0
        }
        val currentLocale = config.locales[0]
        if (locale != currentLocale) {
            locale = currentLocale
            formatters.clear()
        }
        val now = LocalDateTime.now()
        fun format(compact: Boolean): String {
            val pattern = clockPattern(system24, period, ui.on(PAD_HOUR), ui.on(SECONDS), ui[DATE], landscape,
                compact, chinese = currentLocale.language == "zh")
            val formatter = formatters.getOrPut(pattern) { DateTimeFormatter.ofPattern(pattern, currentLocale) }
            return now.format(formatter)
        }

        val custom = ui.on(SECONDS) || ui.on(DATE) || ui.on(PAD_HOUR) || ui.on(MERIDIEM) || landscape != 0
        var value = if (custom) format(false) else clock.text.toString()
        if (ui.on(ISLAND_CLOCK) && islandLeft > 0) {
            val xy = IntArray(2)
            clock.getLocationOnScreen(xy)
            if (xy[0] + clock.paint.measureText(value) + 8 * clock.resources.displayMetrics.density > islandLeft) {
                value = format(true)
            }
        }
        if (!clock.text.contentEquals(value)) clock.text = value
        ui.main.removeCallbacks(tick)
        if ((landscape == 2 || landscape == 0 && ui.on(SECONDS)) && clock.display?.state == Display.STATE_ON) {
            ui.main.postDelayed(tick, 1000L - System.currentTimeMillis() % 1000L)
        }
    }
}
