package io.github.semuyi.hyperkit.hook

/** Keep the system list intact while subscriptions are changing or the data SIM is unknown. */
internal fun visibleMobileSubscriptions(ids: List<Int>, dataId: Int?): List<Int> =
    if (ids.size > 1 && dataId != null && dataId in 0 until Int.MAX_VALUE && dataId in ids) listOf(dataId) else ids
