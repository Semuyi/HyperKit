package io.github.semuyi.hyperkit.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun PortalScreen(settings: Settings, onOpenStation: () -> Unit, onBack: () -> Unit) = with(settings) {
    PreferenceScreen(stringResource(R.string.portal), onBack) {
        Section(stringResource(R.string.section_portal_link), 0.dp) {
            ChoiceRow(Config.KEY_PORTAL_BROWSER_MODE)
            ChoiceRow(Config.KEY_PORTAL_SEARCH_ENGINE)
            if (choice(Config.KEY_PORTAL_SEARCH_ENGINE) == Config.PORTAL_SEARCH_CUSTOM) {
                UrlRow(Config.KEY_PORTAL_SEARCH_URL)
            }
        }
        Section(stringResource(R.string.section_portal_content)) {
            ChoiceRow(Config.KEY_PORTAL_CLIPBOARD_MODE)
            FlagRow(Config.KEY_PORTAL_HIDE_COMMERCIAL)
            FlagRow(Config.KEY_PORTAL_COPY_TRIM)
            FlagRow(Config.KEY_PORTAL_TEXT_EASY)
            FlagRow(Config.KEY_PORTAL_LONG_PRESS)
            FlagRow(Config.KEY_PORTAL_STATION)
            ArrowPreference(
                modifier = searchAnchor(R.string.station_open),
                title = stringResource(R.string.station_open),
                summary = stringResource(R.string.station_open_summary),
                onClick = onOpenStation,
            )
        }
        Section(stringResource(R.string.section_portal_gesture)) {
            FlagRow(Config.KEY_PORTAL_DOUBLE_PRESS)
        }
    }
}

/** A text preference storing the custom search template; empty falls back to stock behavior. */
@Composable
private fun Settings.UrlRow(key: String) {
    val feature = Features.byKey.getValue(key)
    var show by rememberSaveable { mutableStateOf(false) }
    val draft = remember(show) { TextFieldState(text(key)) }
    ArrowPreference(
        modifier = searchAnchor(feature.title),
        title = stringResource(feature.title),
        summary = text(key).ifEmpty { stringResource(R.string.portal_search_url_hint) },
        onClick = { show = true },
    )
    UrlDialog(show, draft, feature.title, onDismiss = { show = false }) { value ->
        setText(key, value)
        show = false
    }
}

@Composable
private fun Settings.UrlDialog(
    show: Boolean,
    draft: TextFieldState,
    @StringRes title: Int,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val accept = rememberUpdatedState(onConfirm)
    val shown = rememberUpdatedState(show)
    fun confirm() {
        if (!shown.value) return
        val value = draft.text.toString().trim()
        if (value.isEmpty() || Config.SEARCH_TEMPLATE.matches(value)) accept.value(value)
    }
    val valid = draft.text.toString().let { it.isEmpty() || Config.SEARCH_TEMPLATE.matches(it) }
    GlassDialog(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = { },
        backdrop = LocalPageBackdrop.current,
        title = stringResource(title),
        summary = stringResource(R.string.portal_search_url_hint),
    ) {
        val first = remember { FocusRequester() }
        LaunchedEffect(show) { if (show) first.requestFocus() }
        // The dialog handles Back while shown. Keep a second Back from popping the page during exit.
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = !show,
            onBackCompleted = onDismiss,
        )
        Column(
            modifier = Modifier
                .onPreviewKeyEvent { event ->
                    if (!show) true
                    else if (event.key == Key.Escape) {
                        if (event.type == KeyEventType.KeyUp) onDismiss()
                        true
                    } else false
                }
                .focusGroup()
                .overScrollVertical()
                .verticalScroll(rememberScrollState(), overscrollEffect = null),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlassTextField(
                state = draft,
                modifier = Modifier.fillMaxWidth().focusRequester(first),
                readOnly = !show,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                onKeyboardAction = { confirm() },
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    onClick = onDismiss,
                    enabled = show,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.cancel), style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = ::confirm,
                    modifier = Modifier.weight(1f),
                    enabled = show && valid,
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(stringResource(R.string.confirm), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}
