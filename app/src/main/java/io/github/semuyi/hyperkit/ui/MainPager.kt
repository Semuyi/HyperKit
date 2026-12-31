package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerGestureNestedScrollConnection
import top.yukonga.miuix.kmp.utils.PagerInterceptionMode
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.pagerGestureOverride
import top.yukonga.miuix.kmp.utils.springAnimateToPage

@Composable
internal fun rememberMainPager(): MainPagerState {
    val pager = rememberPagerState { MainTab.entries.size }
    val scope = rememberCoroutineScope()
    return remember(pager, scope) { MainPagerState(pager, scope) }
}

/** Keep the bar on the tapped destination while the pager travels through intermediate tabs. */
@Stable
internal class MainPagerState(val pager: PagerState, private val scope: CoroutineScope) {
    private var requested by mutableStateOf<MainTab?>(null)
    private var animation: Job? = null
    val current get() = MainTab.entries[pager.currentPage]
    val selected get() = requested ?: current
    val showSearch get() = selected == MainTab.HOME && current == MainTab.HOME

    fun select(tab: MainTab) {
        if (tab == selected) return
        animation?.cancel()
        requested = tab
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                pager.springAnimateToPage(tab.ordinal)
            } finally {
                // A newer tap owns the indicator. A gesture taking over this animation owns the page.
                if (animation === coroutineContext.job) {
                    requested = null
                    animation = null
                }
            }
        }
        animation = job
        job.start()
    }

    fun align(tab: MainTab) {
        animation?.cancel()
        animation = null
        requested = null
        if (current != tab || pager.isScrollInProgress || pager.currentPageOffsetFraction != 0f) {
            pager.requestScrollToPage(tab.ordinal)
        }
    }
}

@Composable
internal fun MainPager(
    tabs: MainPagerState,
    enabled: Boolean,
    content: @Composable (MainTab, Boolean) -> Unit,
) {
    val pager = tabs.pager
    val fling = PagerDefaults.flingBehavior(state = pager, snapAnimationSpec = PagerNavigationSpringSpec)
    // Snap to a full page after restoring an interrupted swipe or changing gesture availability.
    LaunchedEffect(tabs, enabled) {
        tabs.align(tabs.selected)
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().pagerGestureOverride(
            pagerState = pager,
            flingBehavior = fling,
            mode = PagerInterceptionMode.CrossAxis,
            enabled = enabled,
        ),
        // CrossAxis owns the horizontal drag. Leave vertical gestures to each page's scrollable.
        userScrollEnabled = false,
        pageNestedScrollConnection = PagerGestureNestedScrollConnection,
        flingBehavior = fling,
        beyondViewportPageCount = 1,
        verticalAlignment = Alignment.Top,
        key = { MainTab.entries[it].name },
    ) { index ->
        val tab = MainTab.entries[index]
        val active = enabled && tab == tabs.current && tab == tabs.selected
        Box(Modifier.fillMaxSize().interactiveLayer(active)) {
            CompositionLocalProvider(LocalTarget provides if (active) LocalTarget.current else 0) {
                content(tab, active)
            }
        }
    }
}
