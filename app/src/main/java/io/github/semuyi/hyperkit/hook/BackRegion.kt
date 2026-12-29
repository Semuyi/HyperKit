package io.github.semuyi.hyperkit.hook

internal data class EdgeSlice(val left: Int, val right: Int)

/** The launcher uses two narrow windows in local coordinates. Never widen either window
 * into the app, or overwrite the launcher's vertical and per-app exclusions. */
internal fun backRegion(owner: String?, title: CharSequence?, width: Int, option: Int): EdgeSlice? {
    if (owner != "com.miui.home" || width !in 2..512) return null
    val percent = when (option) {
        1 -> 80
        2 -> 60
        3 -> 40
        else -> return null
    }
    val pixels = ((width * percent + 50) / 100).coerceAtLeast(1)
    return when (title?.toString()) {
        "GestureStubLeft" -> EdgeSlice(0, pixels)
        "GestureStubRight" -> EdgeSlice(width - pixels, width)
        else -> null
    }
}
