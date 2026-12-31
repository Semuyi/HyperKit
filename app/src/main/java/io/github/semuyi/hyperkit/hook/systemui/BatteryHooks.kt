package io.github.semuyi.hyperkit.hook.systemui

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.BatteryManager
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.SystemOption.*
import java.util.IdentityHashMap
import kotlin.math.roundToInt

internal class BatteryHooks(private val ui: UiRuntime, private val bar: PhoneBar) {
    private val options = arrayOf(BATTERY_STYLE, SHADE_BATTERY, PERCENT_SIGN, POWER, TEMPERATURE, CURRENT, POWER_LINES, HIDE_BOLT)
    private val meters = IdentityHashMap<ViewGroup, Meter>()
    private val poll = Runnable { ui.safely { refreshReadings() } }
    private val styleChange by lazy { ui.method(TYPE, "onBatteryStyleChanged", 1) }
    private var chargeState: Intent? = null
    private var registered = false
    private var reading = ""
    private val enabled get() = options.any(ui::on)
    private val showReadings get() = ui.on(POWER) || ui.on(TEMPERATURE) || ui.on(CURRENT)

    fun install() {
        bar.observe { view ->
            if (!registered) {
                registered = true
                val context = view.context.applicationContext
                ui.receive(context, Intent.ACTION_BATTERY_CHANGED, Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF) {
                    if (it.action == Intent.ACTION_BATTERY_CHANGED) chargeState = it
                    if (it.action == Intent.ACTION_SCREEN_OFF) ui.main.removeCallbacks(poll)
                    else if (showReadings) refreshReadings()
                }
            }
            if (enabled) view.named("battery")?.let { bind(it as ViewGroup) }
        }
        ui.after(TYPE, "onAttachedToWindow", 0) { if (enabled) bind(it.thisObject as ViewGroup) }
        ui.after(TYPE, "onDetachedFromWindow", 0) { meters.remove(it.thisObject)?.restore() }
        ui.hook(TYPE, "onBatteryStyleChanged", 1) { chain ->
            val battery = chain.thisObject as ViewGroup
            val meter = meters[battery] ?: return@hook chain.proceed()
            val stock = chain.getArg(0) as Int
            val mode = meter.mode()
            val style = when (mode) {
                1, 2, 3 -> 3 // Native external percentage, optionally moved or shown alone.
                4 -> 1
                5 -> 0
                else -> stock
            }
            // HyperOS otherwise changes external digits to internal ones whenever an island is present.
            val keepExternal = mode in 1..3 && battery.read("mIsIslandShowing") == true
            if (keepExternal) battery.write("mIsIslandShowing", false)
            val result = try {
                if (style == stock) chain.proceed() else chain.proceed(arrayOf(style))
            } finally {
                if (keepExternal) battery.write("mIsIslandShowing", true)
                // The system reuses this value during island, AOD and keyguard transitions.
                if (style != stock) battery.write("mStoreRealStyle", stock)
            }
            meter.decorate()
            result
        }
        ui.after(TYPE, "updateChargeAndText", 0) { meters[it.thisObject]?.decorate() }
        ui.after(TYPE, "onDarkChangedInternal", 0) { meters[it.thisObject]?.tint() }
        ui.after(TYPE, "onLayout", 5) { meters[it.thisObject]?.layout() }
        ui.hook("$VIEWS.MiuiBatteryMeterIconView", "onDraw", 1) { chain ->
            if (!ui.on(HIDE_BOLT)) return@hook chain.proceed()
            val image = chain.thisObject as View
            val meter = meters[image.parent?.parent] ?: return@hook chain.proceed()
            if (meter.drawChargingIcon(image, chain.getArg(0) as Canvas)) null else chain.proceed()
        }
        ui.watch(*options, layouts = setOf(LayoutTarget.READINGS)) {
            clear()
            if (enabled) {
                bar.view?.let { view -> (view.read("mBattery") as? ViewGroup)?.let(::bind) }
                ui.windows().forEach { root ->
                    root.childrenOfType(TYPE).filterIsInstance<ViewGroup>().forEach(::bind)
                }
                refreshReadings()
            }
        }
        ui.onDispose { clear() }
    }

    private fun bind(view: ViewGroup) {
        if (view.display?.displayId != Display.DEFAULT_DISPLAY || view in meters) return
        val meter = Meter(view)
        meters[view] = meter
        meter.refresh()
    }

    private fun clear() {
        ui.main.removeCallbacks(poll)
        val old = meters.values.toList()
        meters.clear()
        for (meter in old) ui.safely { meter.restore() }
        reading = ""
    }

    private fun refreshReadings() {
        ui.main.removeCallbacks(poll)
        if (!showReadings) return
        val root = bar.view ?: return
        if (root.display?.state != Display.STATE_ON) return
        val battery = chargeState ?: return
        val status = battery.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
        fun extra(key: String): Int? = if (battery.hasExtra(key)) battery.getIntExtra(key, 0) else null
        val needCurrent = ui[CURRENT] == 1 || charging && (ui.on(CURRENT) || ui.on(POWER))
        val current = if (needCurrent) root.context.getSystemService(BatteryManager::class.java)
            .getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) else null
        val data = BatteryReading(charging, extra(BatteryManager.EXTRA_VOLTAGE), extra(BatteryManager.EXTRA_TEMPERATURE), current)
        val value = data.format(ui.on(POWER), ui[TEMPERATURE], ui[CURRENT], ui.on(POWER_LINES))
        if (reading != value) {
            reading = value
            meters.values.toList().forEach { it.updateReading() }
        }
        if (needCurrent) ui.main.postDelayed(poll, 2000L)
    }

    private inner class Meter(val view: ViewGroup) {
        val icon = view.read("mBatteryDigitalView") as View
        val percent = view.read("mBatteryPercentContainer") as View
        val digits = view.read("mBatteryPercentView") as TextView
        val mark = view.read("mBatteryPercentMarkView") as TextView
        val bolt = view.read("mBatteryChargingView") as View
        val signSize = mark.textSize
        val signBaseline = mark.translationY
        val signVisibility = mark.visibility
        val start = view.paddingStart
        val end = view.paddingEnd
        val placement = ui[LayoutTarget.READINGS]
        val density = view.resources.displayMetrics.density
        private var label: TextView? = null
        private var hiddenIcon = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        private fun inBar() = view.read("mLayoutFromTag") == 0 || view.hasParent(BAR)
        private fun inShade() = when (view.read("mLayoutFromTag")) {
            5, 6 -> true
            1 -> view.read("mStatusBarState") == 0
            else -> false
        }

        fun mode(): Int {
            if (view.read("mToAod") == true) return 0
            return when {
                inBar() -> ui[BATTERY_STYLE]
                inShade() -> ui[SHADE_BATTERY].let { if (it == 6) ui[BATTERY_STYLE] else it }
                else -> 0
            }
        }

        fun refresh() {
            styleChange.invoke(view, view.read("mStoreRealStyle"))
            decorate()
            updateReading()
            (view.read("mBatteryIconView") as View).invalidate()
        }

        // Graphic mode bakes the lightning cutout into both layers of the native charging asset.
        // Keep the live fill, tint and dimensions, drawing an uninterrupted outline in that case.
        fun drawChargingIcon(image: View, canvas: Canvas): Boolean {
            if ((!inBar() && !inShade()) || view.read("mCharging") != true ||
                view.read("mToAod") == true || view.read("mBatteryStyle") == 1
            ) return false
            val width = image.width.toFloat()
            val height = image.height.toFloat()
            if (width <= 0 || height <= 0) return false
            val level = (view.read("mLevel") as Int).coerceIn(0, 100) / 100f
            val color = image.read("mBatteryChargingColor") as Int
            val stroke = height * .085f
            val right = width - stroke * 1.8f
            val radius = height * .26f
            paint.color = digits.currentTextColor
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke
            canvas.drawRoundRect(stroke, stroke, right - stroke, height - stroke, radius, radius, paint)
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(right, height * .35f, width, height * .65f, stroke, stroke, paint)
            paint.color = color
            val inset = stroke * 2.2f
            val end = inset + (right - 2 * inset) * level
            canvas.drawRoundRect(inset, inset, end, height - inset, radius / 2, radius / 2, paint)
            return true
        }

        fun decorate() {
            val active = (inBar() || inShade()) && view.read("mToAod") != true
            val onlyText = mode() == 1 && view.read("mBatteryStyle") == 3
            if (onlyText) {
                icon.visibility = View.GONE
                hiddenIcon = true
            } else if (hiddenIcon) {
                icon.visibility = View.VISIBLE
                hiddenIcon = false
            }
            if (active && ui.on(HIDE_BOLT)) bolt.visibility = View.GONE
            val sign = if (active) ui[PERCENT_SIGN] else 0
            mark.visibility = if (sign == 1) View.GONE else signVisibility
            val size = if (sign == 2) signSize * .72f else signSize
            if (mark.textSize != size) mark.setTextSize(TypedValue.COMPLEX_UNIT_PX, size)
            mark.translationY = signBaseline + when (sign) { 3 -> -2f; 4 -> 2f; else -> 0f } * density
            view.requestLayout()
        }

        fun updateReading() {
            if (!inBar()) return
            if (reading.isEmpty()) {
                removeReading()
                return
            }
            val text = label ?: TextView(view.context).apply {
                includeFontPadding = false
                gravity = (if (placement.afterBattery) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
                typeface = digits.typeface
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setTextColor(digits.currentTextColor)
                view.addView(this)
                label = this
            }
            val position = placement.normal
            val fontSize = if ('\n' in reading) 8.2f else 10.5f
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, fontSize * position.factor)
            text.text = reading
            text.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val width = text.measuredWidth + (density * position.x).roundToInt()
            val after = if (placement.afterBattery) width else 0
            view.setPaddingRelative(start + width - after, view.paddingTop, end + after, view.paddingBottom)
            view.requestLayout()
        }

        fun tint() { label?.setTextColor(digits.currentTextColor) }

        fun layout() {
            val rtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
            if (hiddenIcon && percent.visibility == View.VISIBLE) {
                val left = if (rtl) view.width - view.paddingStart - percent.measuredWidth else view.paddingStart
                percent.layout(left, percent.top, left + percent.measuredWidth, percent.bottom)
            }
            if (percent.visibility == View.VISIBLE && icon.visibility == View.VISIBLE &&
                (mode() == 2 && !rtl || mode() == 3 && rtl)
            ) {
                val left = icon.left.coerceAtMost(percent.left)
                percent.layout(left, percent.top, left + percent.measuredWidth, percent.bottom)
                icon.layout(percent.right, icon.top, percent.right + icon.measuredWidth, icon.bottom)
            }
            label?.let {
                val x = if (placement.afterBattery xor rtl) view.width - it.measuredWidth else 0
                val y = (view.height - it.measuredHeight) / 2 + (density * placement.normal.y).roundToInt()
                it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight)
            }
        }

        private fun removeReading() {
            label?.let {
                view.removeView(it)
                label = null
                view.setPaddingRelative(start, view.paddingTop, end, view.paddingBottom)
            }
        }

        fun restore() {
            removeReading()
            mark.setTextSize(TypedValue.COMPLEX_UNIT_PX, signSize)
            mark.translationY = signBaseline
            mark.visibility = signVisibility
            if (hiddenIcon) icon.visibility = View.VISIBLE
            if (view.isAttachedToWindow) {
                styleChange.invoke(view, view.read("mStoreRealStyle"))
                view.call("updateChargeAndText")
                (view.read("mBatteryIconView") as View).invalidate()
            }
        }
    }

    private companion object { const val TYPE = "$VIEWS.MiuiBatteryMeterView" }
}
