package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NumberDialog(
    show: Boolean,
    draft: TextFieldState,
    backdrop: Backdrop,
    title: String,
    range: IntRange,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val accept = rememberUpdatedState(onConfirm)
    val shown = rememberUpdatedState(show)
    fun confirm() {
        val value = draft.text.toString().toIntOrNull() ?: return
        if (shown.value && value in range) accept.value(value)
    }
    GlassDialog(
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = { if (!shown.value) onClosed() },
        backdrop = backdrop,
        title = title,
        summary = stringResource(R.string.length_range, range.first, range.last),
    ) {
        val first = remember { FocusRequester() }
        val cancel = remember { FocusRequester() }
        val submit = remember { FocusRequester() }
        val valid = draft.text.toString().toIntOrNull()?.let { it in range } == true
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
                .focusProperties {
                    onExit = {
                        when (requestedFocusDirection) {
                            FocusDirection.Next -> first.requestFocus()
                            FocusDirection.Previous -> (if (valid) submit else cancel).requestFocus()
                            else -> cancelFocusChange()
                        }
                    }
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
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (range.first < 0) KeyboardType.Ascii else KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                inputTransformation = remember(range) { integerInput(range) },
                onKeyboardAction = { confirm() },
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(
                    onClick = onDismiss,
                    enabled = show,
                    modifier = Modifier.weight(1f).focusRequester(cancel),
                ) {
                    Text(stringResource(R.string.cancel), style = MiuixTheme.textStyles.button)
                }
                GlassDialogButton(
                    onClick = ::confirm,
                    modifier = Modifier.weight(1f).focusRequester(submit),
                    enabled = show && valid,
                    role = GlassDialogButtonRole.Primary,
                ) {
                    Text(stringResource(R.string.confirm), style = MiuixTheme.textStyles.button)
                }
            }
        }
    }
}

private fun integerInput(range: IntRange): InputTransformation {
    val digits = maxOf(range.first.toString().removePrefix("-").length, range.last.toString().length)
    return InputTransformation {
        val text = asCharSequence()
        val number = if (range.first < 0) text.removePrefix("-") else text
        if (number.length > digits || number.any { it !in '0'..'9' }) revertAllChanges()
    }
}
