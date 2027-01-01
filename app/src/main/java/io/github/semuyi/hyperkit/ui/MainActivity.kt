package io.github.semuyi.hyperkit.ui

import android.app.ActivityManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import io.github.semuyi.hyperkit.config.LayoutTarget
import io.github.semuyi.hyperkit.station.StationContract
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
    private var stationRequest by mutableIntStateOf(0)

    override fun onResume() {
        super.onResume()
        appearance.refreshLanguage()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null && consumeStationIntent(intent)) stationRequest = 1
        setKitContent(appearance) {
            LocalConfiguration.current
            Content(appearance, fullScreen = !isInMultiWindowMode, stationRequest = stationRequest)
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeStationIntent(intent)) stationRequest++
    }

    /** Prevents a configuration change from replaying the Station action from the launch intent. */
    private fun consumeStationIntent(intent: Intent?): Boolean {
        if (intent?.action != StationContract.ACTION_OPEN_STATION) return false
        setIntent(Intent(intent).setAction(Intent.ACTION_MAIN))
        return true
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
private fun Content(appearance: ModuleSettings, fullScreen: Boolean, stationRequest: Int) {
    val service = App.xposed
    // The previous saved stack can contain a removed enum value. The Miuix saver decodes it strictly.
    val stack = key("page-stack-v2") { rememberNavBackStack<Page>(Page.MAIN) }
    val tabs = rememberMainPager()

    var targetKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(stationRequest) {
        if (stationRequest <= 0) return@LaunchedEffect
        targetKey = null
        tabs.align(MainTab.HOME)
        val target = listOf(Page.MAIN, Page.PORTAL, Page.STATION)
        if (stack.toList() != target) {
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
            for (page in target.drop(1)) {
                if (stack.lastOrNull() != page) stack.add(page)
            }
        }
    }
    LaunchedEffect(tabs.current) {
        val feature = targetKey?.let(Features.byKey::get)
        if (feature?.page == Page.MAIN && feature.tab != tabs.current) targetKey = null
    }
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
        stack.size == 1 || !appearance.swipeBack || (stack.lastOrNull() as? Page)?.layout != null ||
            stack.lastOrNull() == Page.BARRAGE_AREA -> NavSwipeDirection.None
        LocalLayoutDirection.current == LayoutDirection.Rtl -> NavSwipeDirection.RightToLeft
        else -> NavSwipeDirection.LeftToRight
    }
    // The whole tab scaffold, including its glass backdrop, is one navigation entry.
    BackHandler(enabled = stack.size == 1 && tabs.selected != MainTab.HOME) {
        tabs.select(MainTab.HOME)
    }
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
                            appearance, settings, tabs, active,
                            open = ::open,
                            jump = { feature ->
                                if (stack.size == 1) {
                                    // Place the correct parent under a detail destination before pushing its path.
                                    tabs.align(feature.tab)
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
                        Page.STATION -> StationScreen(back)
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
    tabs: MainPagerState,
    active: Boolean,
    open: (Page) -> Unit,
    jump: (Feature) -> Unit,
) {
    val search = rememberSearchState()
    val enabled = active && !search.expanded
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().interactiveLayer(!search.expanded)) {
            TabScaffold(tabs.selected, appearance.navigation == 1, search, tabs.showSearch, {
                if (active && !search.expanded) tabs.select(it)
            }) { inset ->
                CompositionLocalProvider(LocalNavigationInset provides inset) {
                    MainPager(tabs, enabled) { shown, selected ->
                        val navigate: (Page) -> Unit = {
                            if (selected && shown == tabs.current && shown == tabs.selected && !search.expanded) open(it)
                        }
                        when (shown) {
                            MainTab.HOME -> if (settings == null) Connecting() else {
                                HomeScreen(App.xposed, search, tabs.showSearch && appearance.navigation == 0, navigate)
                            }
                            MainTab.SETTINGS -> ModuleSettingsScreen(appearance, navigate)
                            MainTab.ABOUT -> AboutScreen(animate = selected) { navigate(Page.LICENSES) }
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
        Page.CONTROL -> ControlScreen(settings, open, back)
        Page.ISLAND -> IslandScreen(settings, back)
        Page.STATUS_BAR -> StatusBarScreen(settings, open, back)
        Page.SIGNAL_DETAILS -> SignalScreen(settings, back)
        Page.WIFI_SPEED -> NetworkScreen(settings, open, back)
        Page.CLOCK -> ClockScreen(settings, open, back)
        Page.BATTERY -> BatteryScreen(settings, open, back)
        Page.CLOCK_LAYOUT, Page.SPEED_LAYOUT, Page.WIFI_BADGE_LAYOUT, Page.BATTERY_DIGITS_LAYOUT,
        Page.PERCENT_LAYOUT, Page.READINGS_LAYOUT, Page.BRIGHTNESS_LAYOUT, Page.VOLUME_LAYOUT ->
            LayoutScreen(settings, page, back)
        Page.ICONS -> IconsScreen(settings, { open(Page.ORDER) }, back)
        Page.ORDER -> OrderScreen(settings, back)
        Page.BARRAGE -> BarrageScreen(settings, { open(Page.APPS) }, { open(Page.BARRAGE_AREA) }, back)
        Page.MANAGER -> ManagerScreen(settings, back)
        Page.PORTAL -> PortalScreen(settings, { open(Page.STATION) }, back)
        Page.BARRAGE_AREA -> BarrageAreaScreen(settings, back)
        Page.APPS -> if (settings.available) AppsScreen(settings, back) else Connecting()
        Page.RECOVERY -> RecoveryScreen(settings, back)
        Page.MAIN, Page.LICENSES, Page.BACKUP, Page.STATION -> error("Not a detail page")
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
internal enum class Page(val parent: Page?, @StringRes val title: Int, val layout: LayoutTarget? = null) : NavKey {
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
    MANAGER(MAIN, R.string.security_center),
    PORTAL(MAIN, R.string.portal),
    STATION(PORTAL, R.string.station),
    BARRAGE_AREA(BARRAGE, R.string.barrage_area),
    APPS(BARRAGE, R.string.extra_apps),
    BACKUP(MAIN, R.string.backup),
    RECOVERY(MAIN, R.string.recovery),
    LICENSES(MAIN, R.string.licenses),
    CLOCK_LAYOUT(CLOCK, R.string.layout_clock, LayoutTarget.CLOCK),
    WIFI_BADGE_LAYOUT(WIFI_SPEED, R.string.layout_wifi_badge, LayoutTarget.WIFI_BADGE),
    SPEED_LAYOUT(WIFI_SPEED, R.string.layout_speed, LayoutTarget.SPEED),
    BATTERY_DIGITS_LAYOUT(BATTERY, R.string.layout_battery_digits, LayoutTarget.BATTERY_DIGITS),
    PERCENT_LAYOUT(BATTERY, R.string.layout_percent_mark, LayoutTarget.PERCENT_MARK),
    READINGS_LAYOUT(BATTERY, R.string.layout_readings, LayoutTarget.READINGS),
    BRIGHTNESS_LAYOUT(CONTROL, R.string.layout_brightness, LayoutTarget.BRIGHTNESS),
    VOLUME_LAYOUT(CONTROL, R.string.layout_volume, LayoutTarget.VOLUME);

    fun path(): List<Page> = generateSequence(this) { it.parent }.takeWhile { it != MAIN }.toList().asReversed()
}
