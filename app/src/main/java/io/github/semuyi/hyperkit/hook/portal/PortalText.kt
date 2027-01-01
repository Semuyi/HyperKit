package io.github.semuyi.hyperkit.hook.portal

import io.github.semuyi.hyperkit.hook.securitycenter.callMethodIfPresent
import io.github.semuyi.hyperkit.hook.securitycenter.fieldValue
import io.github.semuyi.hyperkit.station.StationWord
import io.github.semuyi.hyperkit.station.joinStationWords

/** Reads the live segment list from the portal segment adapter. */
internal fun adapterWords(adapter: Any): List<StationWord> {
    val segments = adapter.fieldValue("mSegments") as? List<*> ?: return emptyList()
    val words = ArrayList<StationWord>(segments.size)
    for (segment in segments) {
        if (segment == null) continue
        val word = (segment.callMethodIfPresent("getWord") as? String).orEmpty()
        val needBlank = segment.callMethodIfPresent("isNeedBlank") as? Boolean ?: false
        words += StationWord(word, needBlank)
    }
    return words
}

/** All recognized words joined with the stock portal spacing rule. */
internal fun adapterAllText(adapter: Any): String = joinStationWords(adapterWords(adapter))

/**
 * Text used when a text action runs with nothing selected, or null when a selection exists or
 * there is nothing to act on. A null [separator] uses stock natural spacing; otherwise words
 * are joined by it.
 */
internal fun fallbackAllText(selectedCount: Int, words: List<StationWord>, separator: String?): String? {
    if (selectedCount > 0 || words.isEmpty()) return null
    return if (separator == null) joinStationWords(words) else words.joinToString(separator) { it.word }
}
