package io.github.semuyi.hyperkit.hook.portal

/**
 * Hook targets inside `com.miui.contentextension` (传送门 / Taplus).
 * Names verified against the 4.1.1 build shipped with HyperOS 3; missing targets are skipped.
 */
internal object PortalTargets {
    /** Builds the intent behind every recommendation card and the global-search button. */
    const val APPS_UTILS = "com.miui.contentextension.utils.AppsUtils"

    /** private static Intent getIntentWithBrowser(String) — wraps links into mibrowser://. */
    const val GET_INTENT_WITH_BROWSER = "getIntentWithBrowser"

    /** public static void openGlobalSearch(Context, String, String) — qsb:// global search. */
    const val OPEN_GLOBAL_SEARCH = "openGlobalSearch"

    /** Copies the selected words; word segmentation leaves repeated spaces inside the text. */
    const val UTILITIES = "com.miui.contentextension.utils.Utilities"
    const val COPY_TO_CLIPBOARD = "copyToClipboard"

    /** Fan-out point for recognition cards: filtering here hides cards on every surface. */
    const val RECOMMENDATION_MONITOR = "com.miui.contentextension.text.RecommendationMonitor"
    const val ON_DETAIL_READY = "onDetailReady"

    /** Reports hardware support for double-press capture. */
    const val CATCHER_UTIL = "com.miui.contentextension.utils.ContentCatcherUtil"
    const val IS_DOUBLE_PRESS_SUPPORTED = "isCatcherSupportDoublePress"

    /** Sole entry point every analytics call funnels through; a no-op kills all telemetry. */
    const val ANALYTICS = "com.miui.contentextension.analy.Analy"
    const val TRACK = "track"

    /** Gate of the copy-recommend bubbles; the settings checkbox reads the same method. */
    const val SETTING_UTILS = "com.miui.contentextension.utils.TaplusSettingUtils"
    const val IS_CLIPBOARD_OPEN = "isClipboardSettingOpen"

    /** Expanded recognition cards whose action rows host the Station action. */
    const val IMAGE_CARD = "com.miui.contentextension.text.cardview.TaplusRecognitionExpandedImageCard"
    const val TEXT_CARD = "com.miui.contentextension.text.cardview.TaplusRecognitionExpandedTextCard"
    const val REFRESH = "refresh"
    const val ENABLE_OPERATIONS = "enableOperations"
    const val UPDATE_SEGMENTS = "updateSegments"
    const val ON_SEARCH_CHANGED = "onSearchChanged"

    /** Segment adapter behind the text card: selected/all word access and operations state. */
    const val SEGMENT_ADAPTER = "com.miui.contentextension.text.adapter.TaplusSegmentAdapter"
    const val GET_SELECTED_WORDS = "getSelectedWords"
    const val GET_SELECTED_WORDS_WITH_SPLIT = "getSelectedWordsWithSplit"

    /** Holds the recognized bitmap and closes the portal task after Station captures it. */
    const val CONTENT_SERVICE = "com.miui.contentextension.services.TextContentExtensionService"
    const val SERVICE_CANCEL_EVENT = "com.miui.contentextension.text.TaplusServiceCancelEvent"
    const val EVENT_BUS = "org.greenrobot.eventbus.EventBus"
}
