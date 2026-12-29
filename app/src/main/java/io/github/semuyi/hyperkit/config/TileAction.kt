package io.github.semuyi.hyperkit.config

/** Only short-lived, explicit requests from the two system-bound TileServices are actions.
 * The sign encodes the requested state. A retry cannot invert it a second time. */
internal enum class TileAction(val request: String, val setting: String) {
    FIVE_G("tile_request_5g", "fiveg_user_enable"),
    SUNLIGHT("tile_request_sunlight", "sunlight_mode");

    fun encode(enable: Boolean, now: Long) = if (enable) now else -now
}

internal class TileRequests(private val startedAt: Long) {
    private val consumed = mutableMapOf<TileAction, Long>()

    fun consume(action: TileAction, value: Long, now: Long): Boolean? {
        val issued = kotlin.math.abs(value)
        if (issued <= (consumed[action] ?: startedAt) || issued > now || now - issued > 2_000) return null
        consumed[action] = issued
        return value > 0
    }
}
