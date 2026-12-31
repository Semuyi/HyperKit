package io.github.semuyi.hyperkit.ui

import android.content.res.Resources
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.ElementLayout
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.config.Placement
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import kotlin.math.roundToInt

internal fun LayoutTarget.describeLayout(res: Resources, layout: ElementLayout): String {
    val p = layout.normal
    if (this == LayoutTarget.READINGS) {
        val side = res.getStringArray(R.array.layout_sides)[if (layout.afterBattery) 1 else 0]
        return res.getString(R.string.layout_readings_description, side, p.x, p.y, p.scale)
    }
    if (!slider) return res.getString(R.string.layout_status_description, p.x, p.y, p.scale)
    val forms = res.getStringArray(R.array.layout_forms)
    return listOf(false, true).mapIndexedNotNull { i, wide ->
        val pos = layout.position(wide)
        if (pos == defaults.position(wide)) null
        else res.getString(R.string.layout_slider_description, forms[i], pos.x, pos.y, pos.scale)
    }.joinToString("\n").ifEmpty { res.getString(R.string.backup_stock) }
}

@Composable
internal fun Settings.LayoutRow(page: Page, open: (Page) -> Unit, last: Boolean = false) {
    val target = requireNotNull(page.layout)
    val value = this[target]
    ArrowPreference(
        title = stringResource(page.title),
        summary = if (value != target.defaults) target.describeLayout(LocalResources.current, value) else null,
        modifier = pageSource(page, last = last),
        onClick = { open(page) },
    )
}

private enum class Field {
    X, Y, SCALE;

    fun title(target: LayoutTarget) = when (this) {
        X -> when {
            target == LayoutTarget.READINGS -> R.string.layout_gap
            target.slider -> R.string.layout_x_percent
            else -> R.string.layout_x
        }
        Y -> if (target.slider) R.string.layout_y_percent else R.string.layout_y
        SCALE -> R.string.layout_scale
    }

    fun range(target: LayoutTarget) = when (this) {
        X -> target.xRange
        Y -> target.yRange
        SCALE -> target.scaleRange
    }

    fun value(p: Placement) = when (this) {
        X -> p.x
        Y -> p.y
        SCALE -> p.scale
    }

    fun update(p: Placement, next: Int) = when (this) {
        X -> p.copy(x = next)
        Y -> p.copy(y = next)
        SCALE -> p.copy(scale = next)
    }
}

@Composable
internal fun LayoutScreen(settings: Settings, page: Page, back: () -> Unit) {
    val target = requireNotNull(page.layout)
    val saved = settings[target]
    var wide by rememberSaveable(target) { mutableStateOf(false) }
    var preview by remember(saved, wide) { mutableStateOf(saved.position(wide)) }
    val input = rememberTextFieldState()
    var editing by rememberSaveable { mutableStateOf(Field.X) }
    var show by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val modes = LocalInputModeManager.current
    var keyboard by rememberSaveable { mutableStateOf(false) }
    val focus = remember { Field.entries.associateWith { FocusRequester() } }

    fun save(value: Placement) {
        if (!settings.available) return
        val next = target.constrain(value)
        preview = next
        // A drag can outlive a recomposition. Merge into the latest side and other orientation.
        settings.setLayout(target, settings[target].withPosition(wide, next))
    }

    fun dismiss() {
        if (show) {
            closing = true
            show = false
        }
    }

    PreferenceScreen(
        title = stringResource(when (target) {
            LayoutTarget.CLOCK -> R.string.clock
            LayoutTarget.SPEED -> R.string.speed
            LayoutTarget.WIFI_BADGE -> R.string.layout_title_wifi
            LayoutTarget.BATTERY_DIGITS -> R.string.layout_title_digits
            LayoutTarget.PERCENT_MARK -> R.string.percent_sign
            LayoutTarget.READINGS -> R.string.power_group
            LayoutTarget.BRIGHTNESS -> R.string.layout_title_brightness
            LayoutTarget.VOLUME -> R.string.layout_title_volume
        }),
        onBack = back,
        modifier = Modifier.interactiveLayer(!show && !closing),
        overlay = { backdrop ->
            NumberDialog(
                show = show, draft = input, backdrop = backdrop,
                title = stringResource(editing.title(target)),
                range = editing.range(target),
                onDismiss = ::dismiss,
                onClosed = {
                    closing = false
                    if (keyboard && modes.inputMode == InputMode.Keyboard && settings.available) {
                        focus.getValue(editing).requestFocus()
                    }
                },
                onConfirm = {
                    if (show && settings.available) {
                        save(editing.update(preview, it))
                        dismiss()
                    }
                },
            )
        },
    ) {
        Section(stringResource(R.string.layout_preview), 0.dp) {
            LayoutPreview(
                target, saved, wide, preview, settings,
                onDrag = { preview = it }, onCommit = { save(it) },
            )
            if (target.slider) {
                GlassChoice(R.string.layout_form, R.array.layout_forms, if (wide) 1 else 0) { wide = it == 1 }
            } else if (target == LayoutTarget.READINGS) {
                GlassChoice(R.string.layout_side, R.array.layout_sides, if (saved.afterBattery) 1 else 0, settings.available) {
                    settings.setLayout(target, settings[target].copy(afterBattery = it == 1))
                }
            }
        }
        Section(stringResource(R.string.layout_position)) {
            for (field in Field.entries) {
                val range = field.range(target)
                val unit = if (target.slider || field == Field.SCALE) R.string.layout_percent else R.string.layout_dp
                SliderPreference(
                    title = stringResource(field.title(target)),
                    modifier = Modifier.focusRequester(focus.getValue(field)),
                    value = field.value(preview).toFloat(),
                    valueText = stringResource(unit, field.value(preview)),
                    valueRange = range.first.toFloat()..range.last.toFloat(),
                    steps = range.last - range.first - 1,
                    enabled = settings.available,
                    onValueChange = { preview = field.update(preview, it.roundToInt().coerceIn(range)) },
                    onValueChangeFinished = { save(preview) },
                    holdDownState = show && editing == field,
                    onClick = {
                        if (!show && !closing) {
                            editing = field
                            keyboard = modes.inputMode == InputMode.Keyboard
                            input.setTextAndSelectAll(field.value(preview).toString())
                            show = true
                        }
                    },
                )
            }
            val canReset = settings.available && saved != target.defaults
            BasicComponent(
                title = stringResource(R.string.layout_reset),
                modifier = Modifier.semantics(mergeDescendants = true) { if (!canReset) disabled() },
                enabled = canReset,
                onClick = { settings.setLayout(target, target.defaults) },
            )
        }
    }
}
