package io.github.semuyi.hyperkit.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import io.github.semuyi.hyperkit.R
import io.github.semuyi.hyperkit.config.Config
import io.github.semuyi.hyperkit.config.ICON_ORDER
import io.github.semuyi.hyperkit.config.SystemOption
import io.github.semuyi.hyperkit.config.SystemOption.*
import java.util.Locale

/** One stable identifier for the UI, search, backup allowlist and recovery list. */
internal data class Feature(
    val key: String,
    val page: Page,
    @StringRes val title: Int,
    val defaultValue: Any? = null,
    @ArrayRes val choices: Int = 0,
    @StringRes val summary: Int = 0,
    val scope: String? = null,
    val local: Boolean = false,
) {
    val tab get() = if (page == Page.MAIN || page == Page.BACKUP || page == Page.RECOVERY) MainTab.SETTINGS else MainTab.HOME

    fun path(context: Context) = if (page == Page.MAIN) context.getString(R.string.settings)
        else page.path().joinToString(" › ") { context.getString(it.title) }
}

internal object Features {
    val system = buildMap {
        fun add(option: SystemOption, page: Page, title: Int, choices: Int = 0, summary: Int = 0) {
            val scope = if (option == BACK_EDGE) "system" else Config.SYSTEM_UI_PACKAGE
            put(option, Feature(option.key, page, title, 0, choices, summary, scope))
        }
        add(ISLAND_PROGRESS, Page.ISLAND, R.string.island_progress, summary = R.string.island_progress_summary)
        add(ISLAND_APPS, Page.ISLAND, R.string.island_apps, summary = R.string.island_apps_summary)
        add(ISLAND_FEEDBACK, Page.ISLAND, R.string.island_feedback)
        add(TILE_COLUMNS, Page.CONTROL, R.string.tile_columns, R.array.tile_columns)
        add(HIDE_CARRIER, Page.CONTROL, R.string.hide_carrier)
        add(HIDE_EDIT, Page.CONTROL, R.string.hide_edit)
        add(BRIGHTNESS, Page.CONTROL, R.string.slider_brightness)
        add(VOLUME, Page.CONTROL, R.string.slider_volume)
        add(HIDE_UNLOCK_HINT, Page.LOCK, R.string.lock_unlock_hint)
        add(HIDE_ZEN, Page.LOCK, R.string.lock_zen)
        add(TORCH, Page.LOCK, R.string.lock_torch)
        add(HANDLE_BACK, Page.GESTURES, R.string.handle_back)
        add(BACK_EDGE, Page.GESTURES, R.string.edge_width, R.array.edge_width)
        add(CLICK_WINDOW, Page.NOTIFICATIONS, R.string.click_window, summary = R.string.click_window_summary)
        add(SLIDE_WINDOW, Page.NOTIFICATIONS, R.string.slide_window, summary = R.string.slide_window_summary)
        add(HIDE_CLEAR, Page.NOTIFICATIONS, R.string.hide_clear)
        add(HIDE_SLOT, Page.STATUS_BAR, R.string.hide_slot, R.array.hide_slot)
        add(HIDE_EMPTY, Page.STATUS_BAR, R.string.hide_empty)
        add(HIDE_HD, Page.SIGNAL_DETAILS, R.string.hide_hd)
        add(HIDE_VOLTE, Page.SIGNAL_DETAILS, R.string.hide_volte)
        add(HIDE_VONR, Page.SIGNAL_DETAILS, R.string.hide_vonr)
        add(HIDE_VOWIFI, Page.SIGNAL_DETAILS, R.string.hide_vowifi)
        add(ROAMING, Page.SIGNAL_DETAILS, R.string.roaming)
        add(WIFI_STANDARD, Page.WIFI_SPEED, R.string.wifi_standard, R.array.wifi_standard)
        add(WIFI_STYLE, Page.WIFI_SPEED, R.string.wifi_style, R.array.wifi_style)
        add(SWAP_NETWORK, Page.WIFI_SPEED, R.string.swap_network)
        add(SPEED_LINES, Page.WIFI_SPEED, R.string.speed_lines)
        add(SPEED_INTERVAL, Page.WIFI_SPEED, R.string.speed_interval, R.array.speed_interval)
        add(SECONDS, Page.CLOCK, R.string.clock_seconds)
        add(DATE, Page.CLOCK, R.string.clock_date, R.array.clock_date)
        add(PAD_HOUR, Page.CLOCK, R.string.pad_hour)
        add(MERIDIEM, Page.CLOCK, R.string.meridiem, R.array.meridiem)
        add(LANDSCAPE, Page.CLOCK, R.string.landscape, R.array.landscape)
        add(ISLAND_CLOCK, Page.CLOCK, R.string.island_clock, summary = R.string.island_clock_summary)
        add(TABULAR, Page.CLOCK, R.string.tabular)
        add(FONT, Page.CLOCK, R.string.clock_font, R.array.clock_font)
        add(WEIGHT, Page.CLOCK, R.string.clock_weight, R.array.clock_weight)
        add(SIZE, Page.CLOCK, R.string.clock_size, R.array.clock_size)
        add(NOTIFICATION_COUNT, Page.ICONS, R.string.notification_count, R.array.notification_count)
        add(ALARM_WINDOW, Page.ICONS, R.string.alarm_window, R.array.alarm_window)
        add(COMBINE_ALERTS, Page.ICONS, R.string.combine_alerts, summary = R.string.combine_alerts_summary)
        add(CONTRAST, Page.ICONS, R.string.contrast)
        add(SCREENSHOT, Page.ICONS, R.string.screenshot)
        add(BATTERY_STYLE, Page.BATTERY, R.string.battery_style, R.array.battery_style)
        add(SHADE_BATTERY, Page.BATTERY, R.string.shade_battery, R.array.shade_battery)
        add(PERCENT_SIGN, Page.BATTERY, R.string.percent_sign, R.array.percent_sign)
        add(HIDE_BOLT, Page.BATTERY, R.string.hide_bolt)
        add(POWER, Page.BATTERY, R.string.power, summary = R.string.power_summary)
        add(TEMPERATURE, Page.BATTERY, R.string.temperature, R.array.readings)
        add(CURRENT, Page.BATTERY, R.string.current, R.array.readings)
        add(POWER_LINES, Page.BATTERY, R.string.power_lines)
    }

    val all = buildList {
        addAll(system.values)
        for (page in Page.entries) {
            val target = page.layout ?: continue
            add(Feature(target.key, page, page.title, "", scope = Config.SYSTEM_UI_PACKAGE))
        }
        add(Feature(Config.KEY_DATA_SIM_ONLY, Page.STATUS_BAR, R.string.data_sim_only, false,
            summary = R.string.data_sim_only_summary, scope = Config.SYSTEM_UI_PACKAGE))
        add(Feature(ICON_ORDER, Page.ORDER, R.string.icon_order, "", scope = Config.SYSTEM_UI_PACKAGE))
        add(Feature("tile_5g", Page.CONTROL, R.string.tile_add_five_g))
        add(Feature("tile_sunlight", Page.CONTROL, R.string.tile_add_sunlight))
        add(Feature("tile_station", Page.CONTROL, R.string.tile_add_station))
        fun barrage(key: String, title: Int, default: Any, page: Page = Page.BARRAGE, summary: Int = 0) {
            add(Feature(key, page, title, default, summary = summary, scope = Config.BARRAGE_PACKAGE))
        }
        barrage(Config.KEY_FULL_TEXT, R.string.full_text, true, summary = R.string.full_text_summary)
        barrage(Config.KEY_LIMIT_LENGTH, R.string.limit_length, false, summary = R.string.limit_length_summary)
        barrage(Config.KEY_MAX_PORTRAIT, R.string.max_portrait, Config.DEFAULT_MAX_PORTRAIT)
        barrage(Config.KEY_MAX_LANDSCAPE, R.string.max_landscape, Config.DEFAULT_MAX_LANDSCAPE)
        barrage(Config.KEY_STEADY_SPEED, R.string.steady_speed, true, summary = R.string.steady_speed_summary)
        barrage(Config.KEY_CLICK_BARRAGE, R.string.barrage_click, false)
        barrage(Config.KEY_PRIVATE_RECORDING, R.string.barrage_recording, false)
        barrage(Config.KEY_PORTRAIT_AREA, R.string.barrage_area_portrait, "", Page.BARRAGE_AREA)
        barrage(Config.KEY_LANDSCAPE_AREA, R.string.barrage_area_landscape, "", Page.BARRAGE_AREA)
        barrage(Config.KEY_EXTRA_APPS, R.string.extra_apps, emptySet<String>(), Page.APPS, R.string.extra_apps_summary)

        fun security(key: String, page: Page, title: Int, default: Any, choices: Int = 0, summary: Int = 0) {
            add(Feature(key, page, title, default, choices, summary, scope = Config.SECURITY_PACKAGE))
        }
        security(Config.KEY_CLEAN_HOME, Page.MANAGER, R.string.clean_home, false, summary = R.string.clean_home_summary)
        security(Config.KEY_MANUAL_BLUR, Page.MANAGER, R.string.manual_blur, false, summary = R.string.manual_blur_summary)
        security(Config.KEY_SUPPRESS_SIM_SUCCESS, Page.MANAGER, R.string.suppress_sim_success, false, summary = R.string.suppress_sim_success_summary)
        security(Config.KEY_DISABLE_OFFLINE_CONFIG, Page.MANAGER, R.string.disable_offline_config, false, summary = R.string.disable_offline_config_summary)

        security(Config.KEY_BATTERY_TEMPERATURE, Page.MANAGER, R.string.battery_temperature, false, summary = R.string.battery_temperature_summary)
        security(Config.KEY_TEMPERATURE_DECIMALS, Page.MANAGER, R.string.temperature_decimals, Config.DEFAULT_TEMPERATURE_DECIMALS, R.array.temperature_decimals)
        security(Config.KEY_TEMPERATURE_INTERVAL, Page.MANAGER, R.string.temperature_interval, Config.DEFAULT_TEMPERATURE_INTERVAL, R.array.temperature_intervals)
        security(Config.KEY_MORE_BATTERY_INFO, Page.MANAGER, R.string.more_battery_info, false, summary = R.string.more_battery_info_summary)
        security(Config.KEY_INFO_CYCLE_COUNT, Page.MANAGER, R.string.info_cycle_count, true)
        security(Config.KEY_INFO_DESIGN_CAPACITY, Page.MANAGER, R.string.info_design_capacity, true)
        security(Config.KEY_INFO_FULL_CAPACITY, Page.MANAGER, R.string.info_full_capacity, true)
        security(Config.KEY_INFO_HEALTH, Page.MANAGER, R.string.info_health, true)
        security(Config.KEY_INFO_CURRENT, Page.MANAGER, R.string.info_current, true)
        security(Config.KEY_INFO_VOLTAGE, Page.MANAGER, R.string.info_voltage, true)
        security(Config.KEY_DETAILED_USAGE, Page.MANAGER, R.string.detailed_usage, false, summary = R.string.detailed_usage_summary)
        security(Config.KEY_WIRELESS_TOP_SPEED, Page.MANAGER, R.string.wireless_top_speed, false, summary = R.string.wireless_top_speed_summary)
        security(Config.KEY_SAVER_KEEP_HAPTIC, Page.MANAGER, R.string.saver_keep_haptic, false, summary = R.string.saver_keep_haptic_summary)
        security(Config.KEY_SAVER_KEEP_REFRESH, Page.MANAGER, R.string.saver_keep_refresh, false, summary = R.string.saver_keep_refresh_summary)

        fun portal(key: String, title: Int, default: Any, choices: Int = 0, summary: Int = 0) {
            add(Feature(key, Page.PORTAL, title, default, choices, summary, scope = Config.PORTAL_PACKAGE))
        }
        portal(Config.KEY_PORTAL_BROWSER_MODE, R.string.portal_browser_mode, 0, R.array.portal_browser_modes, summary = R.string.portal_browser_mode_summary)
        portal(Config.KEY_PORTAL_SEARCH_ENGINE, R.string.portal_search_engine, 0, R.array.portal_search_engines, summary = R.string.portal_search_engine_summary)
        portal(Config.KEY_PORTAL_SEARCH_URL, R.string.portal_search_url, "")
        portal(Config.KEY_PORTAL_HIDE_COMMERCIAL, R.string.portal_hide_commercial, false, summary = R.string.portal_hide_commercial_summary)
        portal(Config.KEY_PORTAL_COPY_TRIM, R.string.portal_copy_trim, false, summary = R.string.portal_copy_trim_summary)
        portal(Config.KEY_PORTAL_DOUBLE_PRESS, R.string.portal_double_press, false, summary = R.string.portal_double_press_summary)
        portal(Config.KEY_PORTAL_CLIPBOARD_MODE, R.string.portal_clipboard_mode, 0, R.array.portal_clipboard_modes, summary = R.string.portal_clipboard_mode_summary)
        portal(Config.KEY_PORTAL_TEXT_EASY, R.string.portal_text_easy, false, summary = R.string.portal_text_easy_summary)
        portal(Config.KEY_PORTAL_LONG_PRESS, R.string.portal_long_press, false, summary = R.string.portal_long_press_summary)
        portal(Config.KEY_PORTAL_STATION, R.string.station, true, summary = R.string.station_summary)
        add(Feature("station_open", Page.STATION, R.string.station_open, summary = R.string.station_open_summary))
        add(Feature("navigation", Page.MAIN, R.string.bottom_bar, 1, R.array.navigation_styles, local = true))
        add(Feature("transition", Page.MAIN, R.string.page_transition, 0, R.array.transition_styles, local = true))
        add(Feature("theme", Page.MAIN, R.string.color_scheme, 0, R.array.themes, local = true))
        add(Feature("language", Page.MAIN, R.string.language, 0, R.array.languages, local = true))
        add(Feature("swipe_back", Page.MAIN, R.string.swipe_back, true, local = true))
        add(Feature(Config.KEY_AUTO_PAUSE, Page.RECOVERY, R.string.auto_pause, true))
        add(Feature("backup_save", Page.BACKUP, R.string.backup_save))
        add(Feature("backup_open", Page.BACKUP, R.string.backup_open))
    }
    val byKey = all.associateBy { it.key }
    val backedUp = all.filter { it.defaultValue != null }

    fun index(context: Context): List<SearchItem> {
        val locale = if (context.resources.configuration.locales[0].language == "en") Locale.SIMPLIFIED_CHINESE else Locale.ENGLISH
        val other = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
        return all.map { feature ->
            fun words(ctx: Context) = buildString {
                append(ctx.getString(feature.title)).append(' ').append(feature.path(ctx))
                if (feature.summary != 0) append(' ').append(ctx.getString(feature.summary))
                if (feature.choices != 0) append(' ').append(ctx.resources.getStringArray(feature.choices).joinToString(" "))
                if (feature.page.layout != null) {
                    append(' ').append(ctx.getString(R.string.layout_search_words))
                    if (feature.page == Page.READINGS_LAYOUT) append(' ').append(ctx.getString(R.string.layout_reading_words))
                }
            }
            SearchItem(feature, context.getString(feature.title), feature.path(context), words(context) + " " + words(other))
        }
    }
}

internal data class SearchItem(val feature: Feature, val title: String, val path: String, val words: String)

internal fun List<SearchItem>.matches(query: String): List<SearchItem> {
    if (query.isBlank()) return emptyList()
    val terms = query.trim().split(Regex("\\s+"))
    return filter { item -> terms.all { item.words.contains(it, ignoreCase = true) } }
        .sortedByDescending { it.title.contains(query.trim(), ignoreCase = true) }
}
