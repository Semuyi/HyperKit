package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag as dragPointer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.BarrageArea
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun BarrageAreaScreen(settings: Settings, onBack: () -> Unit) {
    PreferenceScreen(stringResource(R.string.barrage_area), onBack) {
        val window = LocalWindowInfo.current.containerSize
        val ratio = maxOf(window.width, window.height).toFloat() / minOf(window.width, window.height).coerceAtLeast(1)
        for (landscape in listOf(true, false)) {
            val saved = settings.area(landscape)
            val initial = if (landscape) BarrageArea(16, 8, 92, 40) else BarrageArea(4, 8, 96, 28)
            Section(
                stringResource(if (landscape) R.string.barrage_area_landscape else R.string.barrage_area_portrait),
                if (landscape) 0.dp else 12.dp,
            ) {
                SwitchPreference(
                    modifier = searchAnchor(if (landscape) R.string.barrage_area_landscape else R.string.barrage_area_portrait),
                    title = stringResource(R.string.barrage_area),
                    checked = saved != null,
                    enabled = settings.available,
                    onCheckedChange = { settings.setArea(landscape, if (it) initial else null) },
                )
                if (saved != null) {
                    var area by remember(saved) { mutableStateOf(saved) }
                    Text(
                        stringResource(R.string.barrage_area_edit),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                    Box(Modifier.fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) {
                        AreaPreview(
                            saved, area,
                            Modifier.widthIn(max = if (landscape) 480.dp else 158.dp)
                                .fillMaxWidth().aspectRatio(if (landscape) ratio else 1f / ratio),
                            drag = { area = it },
                            save = { settings.setArea(landscape, it) },
                        )
                    }
                    BasicComponent(
                        title = stringResource(R.string.barrage_area_reset),
                        summary = stringResource(R.string.barrage_area_size, area.width, area.height, area.left, area.top),
                        onClick = { settings.setArea(landscape, initial) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AreaPreview(
    saved: BarrageArea,
    area: BarrageArea,
    modifier: Modifier,
    drag: (BarrageArea) -> Unit,
    save: (BarrageArea) -> Unit,
) {
    val accent = MiuixTheme.colorScheme.primary
    val base = MiuixTheme.colorScheme.surface
    val line = MiuixTheme.colorScheme.onSurface.copy(alpha = .16f)
    val description = stringResource(R.string.barrage_area_size, area.width, area.height, area.left, area.top)
    val labels = stringArrayResource(R.array.barrage_area_actions)
    val accessible = modifier.semantics {
        contentDescription = description
        val targets = listOf(
            saved.move(-1, 0), saved.move(1, 0), saved.move(0, -1), saved.move(0, 1),
            if (saved.right == 100) saved.adjust(-1, 0, -1, 0) else saved.adjust(1, 0, 1, 0),
            saved.adjust(1, 0, -1, 0),
            if (saved.bottom == 100) saved.adjust(0, -1, 0, -1) else saved.adjust(0, 1, 0, 1),
            saved.adjust(0, 1, 0, -1),
        )
        customActions = targets.mapIndexedNotNull { index, next ->
            if (next == saved) null else CustomAccessibilityAction(labels[index]) {
                save(next)
                true
            }
        }
    }
    Canvas(accessible.pointerInput(saved) {
        val hit = 22.dp.toPx()
        fun edge(value: Float, low: Int, high: Int, extent: Int): Int? {
            val start = low * extent / 100f
            val end = high * extent / 100f
            if (value < start - hit || value > end + hit) return null
            // Keep a movable center even for the smallest allowed rectangle.
            val inner = minOf(hit, (end - start) / 4f)
            return when {
                value <= start + inner -> -1
                value >= end - inner -> 1
                else -> 0
            }
        }
        awaitEachGesture {
            val down = awaitFirstDown()
            val origin = down.position
            val xEdge = edge(origin.x, saved.left, saved.right, size.width) ?: return@awaitEachGesture
            val yEdge = edge(origin.y, saved.top, saved.bottom, size.height) ?: return@awaitEachGesture
            val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                ?: return@awaitEachGesture
            var current = saved
            fun update(point: Offset) {
                val dx = ((point.x - origin.x) * 100 / size.width).roundToInt()
                val dy = ((point.y - origin.y) * 100 / size.height).roundToInt()
                current = saved.adjust(xEdge, yEdge, dx, dy)
                drag(current)
            }
            update(start.position)
            val complete = dragPointer(start.id) { change ->
                change.consume()
                update(change.position)
            }
            if (complete) save(current) else drag(saved)
        }
    }) {
        val radius = CornerRadius(12.dp.toPx())
        drawRoundRect(base, cornerRadius = radius)
        drawRoundRect(line, cornerRadius = radius, style = Stroke(1.dp.toPx()))
        val origin = Offset(area.left * size.width / 100, area.top * size.height / 100)
        val extent = Size(area.width * size.width / 100, area.height * size.height / 100)
        drawRoundRect(accent.copy(alpha = .22f), origin, extent, CornerRadius(5.dp.toPx()))
        drawRoundRect(accent, origin, extent, CornerRadius(5.dp.toPx()), style = Stroke(2.dp.toPx()))
        for (dx in listOf(0f, extent.width)) for (dy in listOf(0f, extent.height)) {
            drawCircle(accent, 5.dp.toPx(), origin + Offset(dx, dy))
        }
    }
}
