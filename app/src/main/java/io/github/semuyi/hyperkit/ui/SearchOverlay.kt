package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassSearchOverlay
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun rememberSearchState(): SearchState {
    val modes = LocalInputModeManager.current
    return remember(modes) { SearchState(modes) }
}

/** Typing can switch input mode. Only return focus to a keyboard-activated trigger. */
@Stable
internal class SearchState(private val modes: InputModeManager) {
    val trigger = FocusRequester()
    val input = TextFieldState()
    var expanded by mutableStateOf(false)
        private set
    var outgoing by mutableStateOf<String?>(null)
        private set
    var selection by mutableStateOf<String?>(null)
        private set
    private var openedWithKeyboard = false

    fun open() {
        if (expanded) return
        openedWithKeyboard = modes.inputMode == InputMode.Keyboard
        selection = null
        outgoing = null
        expanded = true
    }

    fun close(key: String? = null) {
        if (!expanded) return
        outgoing = input.text.toString()
        selection = key
        expanded = false
    }

    fun restoreFocus() {
        if (openedWithKeyboard && modes.inputMode == InputMode.Keyboard) trigger.requestFocus()
        openedWithKeyboard = false
    }
}

@Composable
internal fun SearchOverlay(
    state: SearchState,
    label: String,
    onSelected: (String) -> Unit = {},
    results: LazyListScope.(String) -> Unit,
) {
    val list = rememberLazyListState()
    var bounce by remember { mutableFloatStateOf(0f) }
    val insets = safeInsets
    val horizontal = Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
    val gap = 12.dp
    val top = insets.asPaddingValues().calculateTopPadding()
    GlassSearchOverlay(
        expanded = state.expanded,
        onDismissRequest = { state.close() },
        queryState = state.input,
        modifier = Modifier.interactiveLayer(state.expanded),
        horizontalInsetsModifier = horizontal,
        topInsets = insets.only(WindowInsetsSides.Top),
        label = label,
        scrollMaterialThreshold = GlassSearchOverlayDefaults.VerticalPadding + gap,
        scrollOffset = {
            when {
                list.layoutInfo.totalItemsCount == 0 -> 0f
                list.firstVisibleItemIndex > 0 -> Float.MAX_VALUE
                else -> list.firstVisibleItemScrollOffset - bounce
            }
        },
    ) { text ->
        val query = (state.outgoing ?: text).trim()
        LaunchedEffect(query) { list.scrollToItem(0) }
        LazyColumn(
            modifier = Modifier.fillMaxSize().then(horizontal)
                .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom))
                .overScrollVertical(onOffsetChanged = { bounce = it }),
            overscrollEffect = null,
            state = list,
            contentPadding = PaddingValues(
                top = top + GlassSearchOverlayDefaults.BarHeight + GlassSearchOverlayDefaults.VerticalPadding * 2 + gap,
                bottom = gap,
            ),
        ) { results(query) }
    }
    val selected by rememberUpdatedState(onSelected)
    LaunchedEffect(state.outgoing) {
        if (state.outgoing == null) return@LaunchedEffect
        withFrameNanos {}
        if (state.expanded) return@LaunchedEffect
        val key = state.selection
        if (key != null) selected(key) else state.restoreFocus()
    }
}
