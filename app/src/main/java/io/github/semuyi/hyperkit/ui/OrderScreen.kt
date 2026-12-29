package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.defaultIcons
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private val labels = mapOf(
    "network_speed" to R.string.network_speed, "headset" to R.string.headset,
    "location" to R.string.location, "alarm_clock" to R.string.alarm_clock,
    "vpn" to R.string.vpn, "bluetooth" to R.string.bluetooth, "hotspot" to R.string.hotspot,
    "zen" to R.string.zen, "volume" to R.string.volume, "airplane" to R.string.airplane,
    "mobile" to R.string.mobile, "wifi" to R.string.wifi,
)

@Composable
internal fun OrderScreen(settings: Settings, onBack: () -> Unit) {
    val saved = settings.iconOrder
    var rows by remember(saved) { mutableStateOf(saved) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var distance by remember { mutableFloatStateOf(0f) }
    val height = 54.dp
    val pixels = with(LocalDensity.current) { height.toPx() }
    val earlier = stringResource(R.string.order_earlier)
    val later = stringResource(R.string.order_later)
    val color = MiuixTheme.colorScheme.onSurfaceVariantActions

    fun move(slot: String, to: Int) {
        rows = rows.toMutableList().apply {
            remove(slot)
            add(to, slot)
        }
    }
    PreferenceScreen(stringResource(R.string.icon_order), onBack) {
        Section(stringResource(R.string.order_section), 0.dp) {
            rows.forEachIndexed { index, slot ->
                key(slot) {
                    val active = dragging == slot
                    Row(
                        modifier = Modifier.fillMaxWidth().height(height).zIndex(if (active) 1f else 0f)
                            .graphicsLayer { translationY = if (active) distance else 0f }
                            .then(if (active) Modifier.background(MiuixTheme.colorScheme.primary.copy(alpha = .12f)) else Modifier)
                            .semantics(mergeDescendants = true) {
                                customActions = buildList {
                                    if (index > 0) add(CustomAccessibilityAction(earlier) {
                                        move(slot, index - 1)
                                        settings.saveOrder(rows)
                                        true
                                    })
                                    if (index < rows.lastIndex) add(CustomAccessibilityAction(later) {
                                        move(slot, index + 1)
                                        settings.saveOrder(rows)
                                        true
                                    })
                                }
                            }
                            .padding(start = 16.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(labels.getValue(slot)), modifier = Modifier.weight(1f))
                        Canvas(
                            Modifier.size(52.dp).pointerInput(slot, pixels) {
                                detectVerticalDragGestures(
                                    onDragStart = { dragging = slot },
                                    onDragEnd = {
                                        dragging = null
                                        distance = 0f
                                        settings.saveOrder(rows)
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        distance = 0f
                                        rows = settings.iconOrder
                                    },
                                ) { change, delta ->
                                    change.consume()
                                    val from = rows.indexOf(slot)
                                    val position = (from + (distance + delta) / pixels).coerceIn(0f, rows.lastIndex.toFloat())
                                    val to = position.roundToInt()
                                    if (from != to) move(slot, to)
                                    distance = (position - to) * pixels
                                }
                            },
                        ) {
                            for (line in -1..1) {
                                val y = center.y + line * 5.dp.toPx()
                                drawLine(color, Offset(center.x - 9.dp.toPx(), y), Offset(center.x + 9.dp.toPx(), y),
                                    strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                    }
                }
            }
        }
        BasicComponent(
            title = stringResource(R.string.reset_order),
            enabled = saved != defaultIcons,
            onClick = { settings.saveOrder(emptyList()) },
        )
    }
}
