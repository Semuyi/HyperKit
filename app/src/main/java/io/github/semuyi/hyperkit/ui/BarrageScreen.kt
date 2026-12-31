package io.github.semuyi.hyperkit.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndSelectAll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
fun BarrageScreen(settings: Settings, onOpenApps: () -> Unit, onOpenArea: () -> Unit, onBack: () -> Unit) {
    val draft = rememberTextFieldState()
    val modes = LocalInputModeManager.current
    var openedWithKeyboard by rememberSaveable { mutableStateOf(false) }
    val exactMode = LocalTarget.current.let { it == R.string.max_portrait || it == R.string.max_landscape }
    val portrait = remember { FocusRequester() }
    val landscape = remember { FocusRequester() }
    var horizontal by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    fun close() {
        if (!editing) return
        closing = true
        editing = false
    }
    PreferenceScreen(
        title = stringResource(R.string.barrage),
        onBack = onBack,
        modifier = Modifier.interactiveLayer(!editing && !closing),
        minScrollRange = 32.dp,
        overlay = { backdrop ->
            NumberDialog(
                show = editing, draft = draft, backdrop = backdrop,
                range = Config.LENGTH_RANGE,
                title = stringResource(if (horizontal) R.string.max_landscape else R.string.max_portrait),
                onDismiss = ::close,
                onClosed = {
                    closing = false
                    if (openedWithKeyboard && modes.inputMode == InputMode.Keyboard && settings.available &&
                        ((settings.limitLength && settings.fullText) || exactMode)
                    ) {
                        (if (horizontal) landscape else portrait).requestFocus()
                    }
                },
                onConfirm = { value ->
                    if (editing && settings.available) {
                        close()
                        if (horizontal) settings.updateMaxLandscape(value) else settings.updateMaxPortrait(value)
                    }
                },
            )
        },
    ) {
        TextSection(settings, portrait, landscape, if (editing) horizontal else null) { target ->
            if (!editing && !closing) {
                horizontal = target
                openedWithKeyboard = modes.inputMode == InputMode.Keyboard
                draft.setTextAndSelectAll((if (target) settings.maxLandscape else settings.maxPortrait).toString())
                editing = true
            }
        }
        Section(stringResource(R.string.section_scroll)) {
            SwitchPreference(
                modifier = searchAnchor(R.string.steady_speed),
                checked = settings.steadySpeed,
                onCheckedChange = settings::updateSteadySpeed,
                title = stringResource(R.string.steady_speed),
                summary = stringResource(R.string.steady_speed_summary),
                enabled = settings.available,
            )
            ArrowPreference(
                modifier = pageSource(Page.BARRAGE_AREA, last = true),
                title = stringResource(R.string.barrage_area),
                onClick = onOpenArea,
                enabled = settings.available,
            )
        }
        Section(stringResource(R.string.barrage_actions)) {
            SwitchPreference(
                modifier = searchAnchor(R.string.barrage_click),
                title = stringResource(R.string.barrage_click),
                checked = settings.clickBarrage,
                onCheckedChange = settings::updateClickBarrage,
                enabled = settings.available,
            )
            SwitchPreference(
                modifier = searchAnchor(R.string.barrage_recording),
                title = stringResource(R.string.barrage_recording),
                checked = settings.privateRecording,
                onCheckedChange = settings::updatePrivateRecording,
                enabled = settings.available,
            )
        }
        Section(stringResource(R.string.section_apps)) {
            ArrowPreference(
                modifier = pageSource(Page.APPS, first = true, last = true),
                title = stringResource(R.string.extra_apps),
                summary = stringResource(R.string.extra_apps_summary),
                endActions = {
                    Text(
                        text = stringResource(R.string.extra_apps_count, settings.extraApps.size),
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                },
                onClick = onOpenApps,
                enabled = settings.available,
            )
        }
    }
}

@Composable
private fun TextSection(
    settings: Settings,
    portrait: FocusRequester,
    landscape: FocusRequester,
    editing: Boolean?,
    onEdit: (Boolean) -> Unit,
) {
    val target = LocalTarget.current
    val exact = target == R.string.max_portrait || target == R.string.max_landscape
    Section(stringResource(R.string.section_text), topSpacing = 0.dp) {
        SwitchPreference(
            modifier = searchAnchor(R.string.full_text),
            checked = settings.fullText,
            onCheckedChange = settings::updateFullText,
            title = stringResource(R.string.full_text),
            summary = stringResource(R.string.full_text_summary),
            enabled = settings.available,
        )
        AnimatedVisibility(visible = settings.fullText || target == R.string.limit_length || exact) {
            SwitchPreference(
                modifier = searchAnchor(R.string.limit_length),
                checked = settings.limitLength,
                onCheckedChange = settings::updateLimitLength,
                title = stringResource(R.string.limit_length),
                summary = stringResource(R.string.limit_length_summary),
                enabled = settings.available,
            )
        }
        AnimatedVisibility(visible = (settings.fullText && settings.limitLength) || exact) {
            Column {
                LengthSlider(
                    title = R.string.max_portrait,
                    value = settings.maxPortrait,
                    onValueChange = settings::updateMaxPortrait,
                    onEdit = { onEdit(false) },
                    trigger = portrait,
                    editing = editing == false,
                    enabled = settings.available,
                )
                LengthSlider(
                    title = R.string.max_landscape,
                    value = settings.maxLandscape,
                    onValueChange = settings::updateMaxLandscape,
                    onEdit = { onEdit(true) },
                    trigger = landscape,
                    editing = editing == true,
                    enabled = settings.available,
                )
            }
        }
    }
}

/** Keep the live thumb local. Commit the latest preview once, including on accessibility changes. */
@Composable
private fun LengthSlider(
    title: Int,
    value: Int,
    onValueChange: (Int) -> Unit,
    onEdit: () -> Unit,
    trigger: FocusRequester,
    editing: Boolean,
    enabled: Boolean,
) {
    var preview by remember(value) { mutableIntStateOf(value) }
    val range = Config.LENGTH_RANGE
    SliderPreference(
        modifier = searchAnchor(title).focusRequester(trigger),
        value = preview.toFloat(),
        onValueChange = { preview = it.roundToInt().coerceIn(range) },
        title = stringResource(title),
        valueText = stringResource(R.string.length_value, preview),
        onClick = onEdit,
        holdDownState = editing,
        onValueChangeFinished = { if (preview != value) onValueChange(preview) },
        steps = (range.last - range.first) / 5 - 1,
        valueRange = range.first.toFloat()..range.last.toFloat(),
        enabled = enabled,
    )
}
