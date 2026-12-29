package io.github.semuyi.hyperkit.config

/** HyperOS slot names, from left to right. Unknown slots and secondary subscriptions keep their position. */
internal val defaultIcons = listOf(
    "network_speed", "headset", "location", "alarm_clock", "vpn", "bluetooth", "hotspot",
    "zen", "volume", "airplane", "mobile", "wifi",
)

internal fun orderedIcons(preference: String, swapNetwork: Boolean): List<String> {
    val saved = preference.split(',').filter { it in defaultIcons }.distinct()
    val order = (saved + (defaultIcons - saved.toSet())).toMutableList()
    if (swapNetwork) java.util.Collections.swap(order, order.indexOf("mobile"), order.indexOf("wifi"))
    return order
}

/** A permutation of the original indices. Device-specific extra slots stay in place. */
internal fun slotOrder(names: List<String>, order: List<String>): List<Int> {
    val ranked = order.distinct().mapNotNull { name -> names.indexOf(name).takeIf { it >= 0 } }
    val result = names.indices.toMutableList()
    ranked.sorted().forEachIndexed { rank, position -> result[position] = ranked[rank] }
    return result
}
