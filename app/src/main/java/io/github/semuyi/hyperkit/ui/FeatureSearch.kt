package io.github.semuyi.hyperkit.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.nav.core.LocalNavTransitionScope
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalTarget = compositionLocalOf { 0 }

/** Wait for the destination to settle before moving its list, then highlight only this row. */
@Composable
internal fun searchAnchor(title: Int): Modifier {
    if (title != LocalTarget.current) return Modifier
    val requester = remember { BringIntoViewRequester() }
    val alpha = remember { Animatable(0f) }
    val color = MiuixTheme.colorScheme.primary
    val motion = LocalNavTransitionScope.current
    val top = with(LocalDensity.current) { 114.dp.toPx() }
    val bottom = with(LocalDensity.current) { (LocalNavigationInset.current + 28.dp).toPx() }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(title) {
        withFrameNanos {}
        snapshotFlow { bounds != IntSize.Zero && !motion.isRunning }.first { it }
        requester.bringIntoView(Rect(0f, -top, bounds.width.toFloat(), bounds.height + bottom))
        alpha.animateTo(.17f, tween(170))
        delay(850)
        alpha.animateTo(0f, tween(500))
    }
    return Modifier.bringIntoViewRequester(requester).onSizeChanged { bounds = it }.drawWithContent {
        drawRect(color.copy(alpha = alpha.value))
        drawContent()
    }
}

@Composable
internal fun FeatureSearch(state: SearchState, navigate: (Feature) -> Unit) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val index = remember(context, config) { lazy(LazyThreadSafetyMode.NONE) { Features.index(context) } }
    SearchOverlay(
        state, stringResource(R.string.search_features),
        onSelected = { key -> Features.byKey[key]?.let(navigate) },
    ) { query ->
        if (query.isBlank()) return@SearchOverlay
        val matches = index.value.matches(query)
        if (matches.isEmpty()) item {
            Text(
                stringResource(R.string.no_features),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 16.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        items(matches, key = { it.feature.key }) { hit ->
            GlassCard(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                ArrowPreference(
                    title = hit.title, summary = hit.path, enabled = state.expanded,
                    // A horizontal swipe may start and finish inside the same full-width result.
                    modifier = Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ -> change.consume() }
                    },
                    onClick = { state.close(hit.feature.key) },
                )
            }
        }
    }
}
