package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.nav.transition.NavTransitionCorners
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun pageSource(page: Page, first: Boolean = false, last: Boolean = false): Modifier {
    val top = if (first) 16.dp else 0.dp
    val bottom = if (last) 16.dp else 0.dp
    return Modifier.navTransitionSource(
        route = page,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
        corners = NavTransitionCorners(top, top, bottom, bottom),
        sourceKey = page.name,
    )
}

@Composable
internal fun Section(title: String, topSpacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    SmallTitle(text = title, modifier = Modifier.padding(top = topSpacing))
    GlassCard(modifier = Modifier.padding(horizontal = 12.dp), content = content)
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    BarButton(MiuixIcons.Symbol.ChevronBackward, stringResource(R.string.back), onClick = onBack)
}

@Composable
internal fun BarButton(symbol: VariableSymbol, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val mirror = symbol == MiuixIcons.Symbol.ChevronBackward && LocalLayoutDirection.current == LayoutDirection.Rtl
    GlassIconButton(onClick = onClick, modifier = modifier) {
        Icon(
            painter = rememberSymbolPainter(symbol),
            contentDescription = description,
            modifier = Modifier.size(28.dp).graphicsLayer { scaleX = if (mirror) -1f else 1f },
            tint = MiuixTheme.colorScheme.onSurface,
        )
    }
}

/** Opens links in the browser, doing nothing if the device has none. */
@Composable
internal fun rememberUrlOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    return remember(uriHandler) {
        { url ->
            try {
                uriHandler.openUri(url)
            } catch (_: IllegalArgumentException) {
                // No app can open the link.
            }
        }
    }
}
