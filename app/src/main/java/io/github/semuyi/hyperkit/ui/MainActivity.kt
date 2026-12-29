package io.github.semuyi.hyperkit.ui

import android.app.ActivityManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.annotation.StringRes
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.semuyi.hyperkit.App
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {
    private val appearance by lazy { ModuleSettings(applicationContext) }

    override fun onResume() {
        super.onResume()
        appearance.refreshLanguage()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setKitContent(appearance) {
            LocalConfiguration.current
            Content(appearance, fullScreen = !isInMultiWindowMode)
        }
    }
}

internal fun ComponentActivity.setKitContent(appearance: ModuleSettings, content: @Composable () -> Unit) {
    enableEdgeToEdge()
    window.isNavigationBarContrastEnforced = false
    setContent {
        MiuixTheme(controller = remember(appearance.scheme) { ThemeController(appearance.scheme) }) {
            val surface = MiuixTheme.colorScheme.surface
            val bars = remember(window) { WindowCompat.getInsetsController(window, window.decorView) }
            SideEffect {
                val light = surface.luminance() >= .5f
                bars.isAppearanceLightStatusBars = light
                bars.isAppearanceLightNavigationBars = light
            }
            LaunchedEffect(surface) {
                val color = surface.toArgb()
                setTaskDescription(
                    ActivityManager.TaskDescription.Builder()
                        .setPrimaryColor(color).setBackgroundColor(color)
                        .setStatusBarColor(color).setNavigationBarColor(color).build(),
                )
            }
            content()
        }
    }
}

// An inactive module receives no bind callback. A late bind still replaces the fallback.
private const val BIND_TIMEOUT_MS = 3_000L

@Composable
private fun Content(appearance: ModuleSettings, fullScreen: Boolean) {
    val service = App.xposed
    val stack = rememberNavBackStack<Page>(Page.MAIN)
    var tab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    var targetKey by rememberSaveable { mutableStateOf<String?>(null) }
    var loaded by remember(service) { mutableStateOf<Settings?>(null) }
    LaunchedEffect(service) {
        val settings = if (service == null) {
            delay(BIND_TIMEOUT_MS)
            Settings(null)
        } else {
            withContext(Dispatchers.IO) {
                Settings(runCatching { service.getRemotePreferences(Config.GROUP) }.getOrNull())
            }
        }
        // A restored app picker cannot edit preferences after the service disconnects.
        if (stack.lastOrNull() == Page.APPS && !settings.available) stack.removeAt(stack.lastIndex)
        loaded = settings
    }

    fun pop() {
        if (stack.size > 1) {
            targetKey = null
            stack.removeAt(stack.lastIndex)
        }
    }

    val swipe = when {
        !appearance.swipeBack || stack.lastOrNull() in listOf(Page.BARRAGE_AREA, Page.GALLERY) -> NavSwipeDirection.None
        LocalLayoutDirection.current == LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
        else -> NavSwipeDirection.LeftToRight
    }
    // The whole tab scaffold, including its glass backdrop, is one navigation entry.
    BackHandler(enabled = stack.size == 1 && tab != MainTab.HOME) { tab = MainTab.HOME }
    NavDisplay(
        backStack = stack,
        modifier = Modifier.fillMaxSize(),
        transition = if (appearance.transition == 1) NavTransitions.Expansion else NavTransitions.MiuixDefault,
        effects = NavDisplayEffects(
            cornerClipRadius = if (fullScreen) rememberNavSystemCornerRadius() else 0.dp,
            backdropColor = MiuixTheme.colorScheme.surface,
        ),
        onBack = ::pop,
    ) {
        entry<Page>(swipeDismiss = swipe) { page ->
            // Recheck the source at click time. Two clicks can arrive before recomposition.
            fun open(target: Page) {
                if (stack.lastOrNull() == page && target.parent == page) {
                    targetKey = null
                    stack.add(target)
                }
            }
            val back = {
                if (stack.lastOrNull() == page) pop()
            }
            val active = stack.lastOrNull() == page
            val target = targetKey?.let(Features.byKey::get)
            val anchor = target?.takeIf { active && it.page == page }?.title ?: 0
            CompositionLocalProvider(LocalTarget provides anchor) {
                PageHost(if (active) Modifier else CoveredPage) {
                    val settings = loaded
                    when (page) {
                        Page.MAIN -> MainTabs(
                            appearance, settings, tab,
                            select = {
                                if (stack.size == 1) {
                                    targetKey = null
                                    tab = it
                                }
                            },
                            open = ::open,
                            jump = { feature ->
                                if (stack.size == 1) {
                                    tab = feature.tab
                                    targetKey = feature.key
                                    val destination = when {
                                        feature.page in listOf(Page.APPS, Page.BARRAGE_AREA) &&
                                            settings?.available != true -> Page.BARRAGE
                                        else -> feature.page
                                    }
                                    stack.addAll(destination.path())
                                }
                            },
                        )
                        Page.LICENSES -> LicensesScreen(back)
                        Page.GALLERY -> GalleryScreen(onBack = back)
                        Page.BACKUP -> if (settings == null) Connecting() else {
                            BackupScreen(appearance, settings, service, back) { loaded = Settings(settings.prefs) }
                        }
                        else -> if (settings == null) Connecting() else DetailScreen(page, settings, ::open, back)
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabs(
    appearance: ModuleSettings,
    settings: Settings?,
    tab: MainTab,
    select: (MainTab) -> Unit,
    open: (Page) -> Unit,
    jump: (Feature) -> Unit,
) {
    val states = rememberSaveableStateHolder()
    val search = rememberSearchState()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().interactiveLayer(!search.expanded)) {
            TabScaffold(tab, appearance.navigation == 1, search, { if (!search.expanded) select(it) }) { inset ->
                CompositionLocalProvider(LocalNavigationInset provides inset) {
                    AnimatedContent(
                        targetState = tab,
                        transitionSpec = { fadeIn(tween(175)) togetherWith fadeOut(tween(125)) },
                        label = "Tabs",
                    ) { shown ->
                        states.SaveableStateProvider(shown) {
                            val navigate: (Page) -> Unit = { if (shown == tab && !search.expanded) open(it) }
                            when (shown) {
                                MainTab.HOME -> if (settings == null) Connecting() else {
                                    HomeScreen(App.xposed, search, tab == MainTab.HOME && appearance.navigation == 0, navigate)
                                }
                                MainTab.SETTINGS -> ModuleSettingsScreen(appearance, navigate)
                                MainTab.ABOUT -> AboutScreen { navigate(Page.LICENSES) }
                            }
                        }
                    }
                }
            }
        }
        FeatureSearch(search, jump)
    }
}

// Miuix keeps a covered page composed so that a gesture can reveal its actual scroll position.
private val CoveredPage = Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@Composable
private fun DetailScreen(page: Page, settings: Settings, open: (Page) -> Unit, back: () -> Unit) {
    when (page) {
        Page.SYSTEM_UI -> SystemUiScreen(open, back)
        Page.NOTIFICATIONS -> NotificationScreen(settings, back)
        Page.GESTURES -> GestureScreen(settings, back)
        Page.LOCK -> LockScreen(settings, back)
        Page.CONTROL -> ControlScreen(settings, back)
        Page.ISLAND -> IslandScreen(settings, back)
        Page.STATUS_BAR -> StatusBarScreen(settings, open, back)
        Page.SIGNAL_DETAILS -> SignalScreen(settings, back)
        Page.WIFI_SPEED -> NetworkScreen(settings, back)
        Page.CLOCK -> ClockScreen(settings, back)
        Page.BATTERY -> BatteryScreen(settings, back)
        Page.ICONS -> IconsScreen(settings, { open(Page.ORDER) }, back)
        Page.ORDER -> OrderScreen(settings, back)
        Page.BARRAGE -> BarrageScreen(settings, { open(Page.APPS) }, { open(Page.BARRAGE_AREA) }, back)
        Page.BARRAGE_AREA -> BarrageAreaScreen(settings, back)
        Page.APPS -> if (settings.available) AppsScreen(settings, back) else Connecting()
        Page.RECOVERY -> RecoveryScreen(settings, back)
        Page.MAIN, Page.LICENSES, Page.BACKUP, Page.GALLERY -> error("Not a detail page")
    }
}

@Composable
private fun Connecting() {
    Column(
        modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.status_connecting), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Serializable
internal enum class Page(val parent: Page?, @StringRes val title: Int) : NavKey {
    MAIN(null, R.string.home),
    SYSTEM_UI(MAIN, R.string.system_ui),
    STATUS_BAR(SYSTEM_UI, R.string.status_bar),
    SIGNAL_DETAILS(STATUS_BAR, R.string.more_signals),
    WIFI_SPEED(STATUS_BAR, R.string.wifi_speed),
    CLOCK(STATUS_BAR, R.string.clock),
    BATTERY(STATUS_BAR, R.string.battery),
    ICONS(STATUS_BAR, R.string.icons),
    ORDER(ICONS, R.string.icon_order),
    NOTIFICATIONS(SYSTEM_UI, R.string.notifications),
    GESTURES(SYSTEM_UI, R.string.gestures),
    LOCK(SYSTEM_UI, R.string.lock_screen),
    CONTROL(SYSTEM_UI, R.string.control_center),
    ISLAND(SYSTEM_UI, R.string.island),
    BARRAGE(MAIN, R.string.barrage),
    BARRAGE_AREA(BARRAGE, R.string.barrage_area),
    APPS(BARRAGE, R.string.extra_apps),
    GALLERY(MAIN, R.string.gallery),
    BACKUP(MAIN, R.string.backup),
    RECOVERY(MAIN, R.string.recovery),
    LICENSES(MAIN, R.string.licenses);

    fun path(): List<Page> = generateSequence(this) { it.parent }.takeWhile { it != MAIN }.toList().asReversed()
}
