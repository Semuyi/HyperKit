package io.github.semuyi.hyperkit.station

import kotlinx.serialization.Serializable

/** One saved station entry. Images reference `images/<id>.jpg` in the app-private station folder. */
@Serializable
internal data class StationItem(
    val id: String,
    val kind: String,
    val createdAt: Long,
    val text: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val size: Long = 0,
) {
    val isImage: Boolean get() = kind == KIND_IMAGE
    val isText: Boolean get() = kind == KIND_TEXT

    companion object {
        const val KIND_IMAGE = "image"
        const val KIND_TEXT = "text"
    }
}

/** One recognized word before text is joined, mirroring the portal segment adapter. */
internal data class StationWord(val word: String, val needBlank: Boolean)

private fun isAsciiAlphanumeric(word: String): Boolean =
    word.length == 1 && when (val c = word[0]) {
        in 'a'..'z', in 'A'..'Z', in '0'..'9' -> true
        else -> false
    }

/**
 * Joins recognized words with the stock portal spacing rules.
 * When [selected] is non-null only marked entries are kept; otherwise every word is used.
 */
internal fun joinStationWords(words: List<StationWord>, selected: BooleanArray? = null): String {
    val out = StringBuilder()
    var previousAlnum = false
    var previousNeedBlank = false
    for (index in words.indices) {
        if (selected != null && !selected.getOrElse(index) { false }) continue
        val word = words[index].word
        val alnum = isAsciiAlphanumeric(word)
        if ((previousAlnum && alnum) || previousNeedBlank) out.append(' ')
        out.append(word)
        previousAlnum = alnum
        previousNeedBlank = words[index].needBlank
    }
    return out.toString()
}
