package io.github.semuyi.hyperkit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.semuyi.hyperkit.R
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.InfoFill
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val LocalNavigationInset = staticCompositionLocalOf { 0.dp }
internal enum class MainTab { HOME, SETTINGS, ABOUT }

@Composable
internal fun TabScaffold(
    tab: MainTab,
    floating: Boolean,
    search: SearchState,
    showSearch: Boolean,
    select: (MainTab) -> Unit,
    content: @Composable (Dp) -> Unit,
) {
    val backdrop = rememberLayerBackdrop()
    val tabs = MainTab.entries
    val selected = tab.ordinal
    val labels = listOf(stringResource(R.string.home), stringResource(R.string.settings), stringResource(R.string.about))
    val icons = remember {
        listOf(MiuixIcons.Symbol.HomeScreen, MiuixIcons.Symbol.AppSettings, MiuixIcons.Symbol.InfoFill)
            .map { it.toImageVector() }
    }
    Scaffold(
        bottomBar = {
            if (floating) {
                val width = GlassNavigationBarDefaults.maxWidth(tabs.size)
                val height = GlassNavigationBarDefaults.Height
                val material = GlassNavigationBarDefaults.material()
                val stroke = GlassNavigationBarDefaults.stroke()
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    GlassNavigationBar(
                        items = remember(labels) { labels.mapIndexed { index, label -> GlassNavigationItem(icons[index], label) } },
                        selectedIndex = selected,
                        onSelect = { select(tabs[it]) },
                        backdrop = backdrop,
                        selectedColor = MiuixTheme.colorScheme.primary,
                        capsuleMaxWidth = width,
                        material = material,
                        stroke = stroke,
                        modifier = Modifier.widthIn(max = width + height + GlassNavigationBarDefaults.ActionSpacing),
                        trailingAction = if (showSearch) {
                            {
                                GlassIconButton(
                                    onClick = search::open,
                                    modifier = Modifier.focusRequester(search.trigger),
                                    size = height,
                                    backdrop = backdrop,
                                    material = material,
                                    stroke = stroke,
                                    fill = MiuixTheme.colorScheme.surfaceContainer,
                                    shadow = GlassShadows.Float,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                        contentDescription = stringResource(R.string.search_features),
                                        modifier = Modifier.size(28.dp),
                                        tint = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        } else null,
                    )
                }
            } else {
                NavigationBar {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = index == selected,
                            onClick = { select(item) },
                            icon = icons[index],
                            label = labels[index],
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().then(if (floating) Modifier.layerBackdrop(backdrop) else Modifier)) {
            content(padding.calculateBottomPadding())
        }
    }
}
