package io.github.semuyi.hyperkit.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.ElementLayout
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import io.github.semuyi.hyperkit.config.SystemOption.*
import io.github.semuyi.hyperkit.config.drag
import io.github.semuyi.hyperkit.config.overFill
import io.github.semuyi.hyperkit.config.sliderPoint
import io.github.semuyi.hyperkit.config.sliderRadius
import io.github.semuyi.hyperkit.hook.systemui.BatteryReading
import io.github.semuyi.hyperkit.hook.systemui.clockPattern
import io.github.semuyi.hyperkit.hook.systemui.clockSizeStep
import io.github.semuyi.hyperkit.hook.systemui.clockTypeface
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HighBrightness
import top.yukonga.miuix.kmp.icon.symbol.VolumeHigh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private const val ZOOM = 1.65f

@Composable
private fun sampleLines(target: LayoutTarget, settings: Settings): List<String> {
    return when (target) {
        LayoutTarget.CLOCK -> {
            val context = LocalContext.current
            val locale = LocalResources.current.configuration.locales[0]
            val is24 = remember(context, locale) { DateFormat.is24HourFormat(context) }
            val period = when (settings[MERIDIEM]) { 1 -> true; 2 -> false; else -> !is24 }
            val pattern = clockPattern(is24, period, settings[PAD_HOUR] != 0, settings[SECONDS] != 0,
                settings[DATE], landscape = 0, compact = false, chinese = locale.language == "zh")
            remember(pattern, locale) {
                listOf(LocalDateTime.of(2026, 10, 20, 9, 41, 8).format(DateTimeFormatter.ofPattern(pattern, locale)))
            }
        }
        LayoutTarget.READINGS -> remember(settings[POWER], settings[TEMPERATURE], settings[CURRENT], settings[POWER_LINES]) {
            BatteryReading(true, 4000, 315, 5_000_000)
                .format(settings[POWER] != 0, settings[TEMPERATURE], settings[CURRENT], settings[POWER_LINES] != 0)
                .ifEmpty { "20.0W" }.lines()
        }
        else -> emptyList()
    }
}

@Composable
internal fun LayoutPreview(
    target: LayoutTarget,
    saved: ElementLayout,
    wide: Boolean,
    preview: Placement,
    settings: Settings,
    onDrag: (Placement) -> Unit,
    onCommit: (Placement) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val accent = colors.primary.toArgb()
    val ink = colors.onSurface.toArgb()
    val line = colors.onSurface.copy(alpha = .10f).toArgb()
    val lines = sampleLines(target, settings)
    val renderer = remember(target, lines, settings[FONT], settings[SIZE], settings[WEIGHT], settings[TABULAR]) {
        LayoutDrawing(target, lines, settings)
    }
    val brightness = target == LayoutTarget.BRIGHTNESS
    val symbol = if (target.slider && !wide) {
        rememberSymbolPainter(if (brightness) MiuixIcons.Symbol.HighBrightness else MiuixIcons.Symbol.VolumeHigh)
    } else null
    val description = stringResource(R.string.layout_preview)
    val state = target.describeLayout(LocalResources.current, saved.withPosition(wide, preview))
    val currentDrag by rememberUpdatedState(onDrag)
    val commit by rememberUpdatedState(onCommit)
    val enabled = settings.available
    val area = when {
        !target.slider -> Modifier.fillMaxWidth().height(104.dp)
        wide -> Modifier.widthIn(max = 260.dp).fillMaxWidth().height(58.dp)
        else -> Modifier.size(72.dp, 156.dp)
    }
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Canvas(area.semantics {
            contentDescription = description
            stateDescription = state
        }.pointerInput(target, saved, wide, enabled, renderer) {
            if (!enabled) return@pointerInput
            val origin = saved.position(wide)
            var travel = Offset.Zero
            var value = origin
            detectDragGestures(
                onDragStart = { travel = Offset.Zero; value = origin },
                onDragCancel = { currentDrag(origin) },
                onDragEnd = { commit(value) },
            ) { change, delta ->
                change.consume()
                travel += delta
                val scale = renderer.zoom(size.width.toFloat(), density)
                value = target.drag(origin, travel.x, travel.y, size.width, size.height, scale, saved.afterBattery)
                currentDrag(value)
            }
        }) {
            drawIntoCanvas { canvas ->
                if (target.slider) {
                    renderer.slider(canvas.nativeCanvas, preview, wide, size.width.roundToInt(), size.height.roundToInt(),
                        (12f * preview.factor).sp.toPx(), brightness) {
                        // The system symbol occupies the bottom of the track. Draw it under the text like SystemUI.
                        if (symbol != null) {
                            val side = size.width * .5f
                            val tint = if (brightness) Color(0xffff9900) else Color(0xff3482ff)
                            translate((size.width - side) / 2, size.height - size.width * .72f) {
                                with(symbol) { draw(Size(side, side), colorFilter = ColorFilter.tint(tint)) }
                            }
                        }
                    }
                } else {
                    val c = canvas.nativeCanvas
                    val scale = renderer.zoom(size.width, density)
                    c.withTranslation(center.x, center.y) {
                        c.scale(scale, scale)
                        renderer.bar(c, target, saved.afterBattery, preview, settings, accent, ink, line, size.width / scale)
                    }
                }
            }
        }
    }
}

/** Draw sample content only. Never read notification text or current radio/battery state for previews. */
private class LayoutDrawing(target: LayoutTarget, private val lines: List<String>, settings: Settings) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        if (target == LayoutTarget.CLOCK) {
            typeface = clockTypeface(Typeface.DEFAULT, settings[FONT], settings[WEIGHT])
            if (settings[TABULAR] != 0) fontFeatureSettings = "'tnum' 1, 'pnum' 0"
        } else {
            typeface = Typeface.DEFAULT_BOLD
        }
        strokeCap = Paint.Cap.ROUND
    }
    private val textBase = when (target) {
        LayoutTarget.CLOCK -> 15f + clockSizeStep(settings[SIZE])
        LayoutTarget.READINGS -> if (lines.size == 2) 8.2f else 10.5f
        else -> 0f
    }

    // Fit the longest sample at either end of the allowed travel. Keep zoom stable while dragging.
    private val requiredWidth = if (lines.isEmpty()) 0f else {
        paint.textSize = textBase * target.scaleRange.last / 100f
        val travel = target.xRange.last - target.xRange.first
        lines.maxOf { paint.measureText(it) } + travel + if (target == LayoutTarget.READINGS) 36f else 6f
    }

    fun zoom(width: Float, density: Float) =
        if (requiredWidth > 0f) minOf(density * ZOOM, width / requiredWidth) else density * ZOOM

    private fun Canvas.label(
        text: String, x: Float, y: Float, size: Float, color: Int, align: Paint.Align = Paint.Align.CENTER,
    ) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textAlign = align
        paint.textSize = size
        drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)
    }

    inline fun slider(c: Canvas, p: Placement, wide: Boolean, w: Int, h: Int, base: Float, brightness: Boolean, icon: () -> Unit) {
        val value = if (brightness) 64 else 38
        val radius = sliderRadius(w, h)
        paint.style = Paint.Style.FILL
        paint.color = 0xff44464d.toInt()
        c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
        c.withSave {
            if (wide) c.clipRect(0, 0, w * value / 100, h) else c.clipRect(0, h * (100 - value) / 100, w, h)
            paint.color = 0xffe3e6ef.toInt()
            c.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, paint)
        }
        icon()
        val text = "$value%"
        paint.textSize = base
        val fit = minOf(w * .95f / paint.measureText(text).coerceAtLeast(1f),
            h * .95f / (paint.descent() - paint.ascent()).coerceAtLeast(1f))
        if (fit < 1f) paint.textSize *= fit
        val width = paint.measureText(text).roundToInt()
        val height = (paint.descent() - paint.ascent()).roundToInt()
        val (x, y) = sliderPoint(w, h, width, height, p)
        val light = if (wide) overFill(value, x, width, w, false) else overFill(value, y, height, h, true)
        c.label(text, x + width / 2f, y + height / 2f, paint.textSize, if (light) android.graphics.Color.DKGRAY else android.graphics.Color.WHITE)
    }

    fun bar(
        c: Canvas, target: LayoutTarget, after: Boolean, p: Placement, settings: Settings,
        accent: Int, ink: Int, line: Int, width: Float,
    ) {
        val x = p.x.toFloat()
        val y = p.y.toFloat()
        paint.color = line
        paint.strokeWidth = .6f
        c.drawLine(-width / 2, 0f, width / 2, 0f, paint)
        c.drawLine(0f, -23f, 0f, 23f, paint)
        when (target) {
            LayoutTarget.CLOCK -> c.label(lines.first(), x, y, textBase * p.factor, accent)
            LayoutTarget.SPEED -> {
                val gap = 5f * p.factor
                if (settings[SPEED_LINES] != 0) {
                    c.label("↑24K/s", x, y - gap, 8.5f * p.factor, accent)
                    c.label("↓1.2M/s", x, y + gap, 8.5f * p.factor, accent)
                } else {
                    c.label("1.2", x, y - gap, 10f * p.factor, accent)
                    c.label("MB/s", x, y + gap, 7.5f * p.factor, accent)
                }
            }
            LayoutTarget.WIFI_BADGE -> {
                paint.color = ink
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.2f
                for (r in listOf(5f, 10f, 15f)) c.drawArc(-r, 8 - r, r, 8 + r, 226f, 88f, false, paint)
                c.drawPoint(0f, 8f, paint)
                c.label("7", 10f + x, y + 5f, 8f * p.factor, accent)
            }
            LayoutTarget.READINGS -> {
                val size = textBase * p.factor
                paint.textSize = size
                val maxWidth = lines.maxOf { paint.measureText(it) }
                val room = (width / 2 - 16f).coerceAtLeast(0f)
                val cx = (if (after) -1 else 1) * maxOf(maxWidth / 2, maxWidth + target.xRange.last - room).coerceAtMost(room)
                battery(c, cx, ink)
                val align = if (after) Paint.Align.LEFT else Paint.Align.RIGHT
                val textX = cx + (if (after) 1 else -1) * (14f + x)
                lines.forEachIndexed { i, text ->
                    c.label(text, textX, y + (i - lines.lastIndex / 2f) * size * 1.12f, size, accent, align)
                }
            }
            LayoutTarget.BATTERY_DIGITS, LayoutTarget.PERCENT_MARK -> {
                val digits = target == LayoutTarget.BATTERY_DIGITS
                val number = if (digits) p else settings[LayoutTarget.BATTERY_DIGITS].normal
                val mark = if (digits) settings[LayoutTarget.PERCENT_MARK].normal else p
                val style = settings[BATTERY_STYLE]
                val sign = settings[PERCENT_SIGN]
                val start = when (style) { 1 -> -7f; 3 -> 12f; else -> -15f }
                if (style != 1) battery(c, if (style == 3) -14f else 20f, ink)
                c.label("82", start + number.x, number.y.toFloat(), 14f * number.factor, if (digits) accent else ink)
                if (sign != 1 || !digits) {
                    val baseline = when (sign) { 3 -> -2f; 4 -> 2f; else -> 0f }
                    val size = if (sign == 2) 7.2f else 10f
                    c.label("%", start + 15f + mark.x, baseline + mark.y, size * mark.factor, if (digits) ink else accent)
                }
            }
            else -> Unit
        }
    }

    private fun battery(c: Canvas, center: Float, color: Int) {
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.3f
        c.drawRoundRect(center - 12, -5.7f, center + 10, 5.7f, 3f, 3f, paint)
        c.drawLine(center + 12, -1.6f, center + 12, 1.6f, paint)
        paint.style = Paint.Style.FILL
        c.drawRoundRect(center - 10f, -3.8f, center + 5f, 3.8f, 1.5f, 1.5f, paint)
    }
}
