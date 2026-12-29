package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassSearchBarTransition
import top.yukonga.miuix.kmp.glass.rememberGlassSearchBarAlpha
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.utils.overScrollVertical

internal val LocalPageBackdrop = staticCompositionLocalOf<Backdrop> { error("Missing page host") }

internal val safeInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.captionBar).union(WindowInsets.displayCutout)

// Popups sample the entire page including its bars. The root popup host itself is not recorded.
@Composable
internal fun PageHost(modifier: Modifier, content: @Composable () -> Unit) {
    val page = rememberLayerBackdrop()
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = WindowInsets(0)) { _ ->
        Box(modifier.fillMaxSize().layerBackdrop(page)) {
            CompositionLocalProvider(LocalPageBackdrop provides page) { content() }
        }
    }
}

internal fun Modifier.interactiveLayer(active: Boolean) = focusProperties {
    onEnter = { if (!active) cancelFocusChange() }
}.focusGroup().then(if (active) Modifier else Modifier.clearAndSetSemantics {})

@Composable
internal fun Modifier.pageScroll(scroll: ScrollBehavior): Modifier {
    val bar = scroll.state
    val offset: (Float) -> Unit = remember(bar) { { bar.overscrollOffset = it } }
    return scrollEndHaptic().overScrollVertical(onOffsetChanged = offset)
        .nestedScroll(scroll.nestedScrollConnection)
}

@Composable
internal fun PaddingValues.pagePadding(top: Dp = 0.dp, bottom: Dp = 12.dp) = PaddingValues(
    start = calculateStartPadding(LocalLayoutDirection.current),
    end = calculateEndPadding(LocalLayoutDirection.current),
    top = calculateTopPadding() + top,
    bottom = maxOf(calculateBottomPadding(), LocalNavigationInset.current) + bottom,
)

@Composable
internal fun PreferenceScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    minScrollRange: Dp = 0.dp,
    modifier: Modifier = Modifier,
    searching: Boolean = false,
    actions: @Composable () -> Unit = {},
    overlay: @Composable (Backdrop) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val scrollState = rememberScrollState()
    val backdrop = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
    val alpha = rememberGlassSearchBarAlpha(searching)
    Scaffold(
        modifier = modifier.graphicsLayer { this.alpha = alpha.value },
        contentWindowInsets = safeInsets,
        topBar = {
            GlassTopAppBar(
                title = title,
                isContentScrolled = scrollState.canScrollBackward,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                progressiveBlur = true,
                navigationIcon = { if (onBack != null) BackButton(onBack) },
                actions = { actions() },
                contentModifier = Modifier.glassSearchBarTransition(searching) { 1f },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val insets = padding.pagePadding()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop)
                    .background(MiuixTheme.colorScheme.surface)
                    .pageScroll(scrollBehavior)
                    .consumeWindowInsets(insets)
                    .verticalScroll(scrollState, overscrollEffect = null)
                    // Keep short pages scrollable after the large title has collapsed.
                    .heightIn(min = maxHeight + minScrollRange)
                    .padding(insets),
            ) {
                content()
            }
        }
    }
    overlay(LocalPageBackdrop.current)
}
