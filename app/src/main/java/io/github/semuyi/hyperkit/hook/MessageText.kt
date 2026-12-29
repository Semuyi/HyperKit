package io.github.semuyi.hyperkit.hook

private val LINE_BREAKS = Regex("[\\r\\n]+")

/** Do not accept notification titles, senders or text in the recording formatter. */
internal fun recordingMessage(app: String, number: Int, chinese: Boolean): String {
    val name = app.replace(LINE_BREAKS, " ").trim()
    val count = number.coerceAtLeast(1)
    return when {
        chinese -> "$name · $count 条新消息"
        count == 1 -> "$name · 1 new message"
        else -> "$name · $count new messages"
    }
}

/** Builds the single-line danmaku text; [maxLength] <= 0 means unlimited. */
internal fun formatMessage(title: String, content: String, maxLength: Int): String {
    val text = "$title: $content".replace(LINE_BREAKS, " ").trim()
    if (maxLength <= 0 || text.codePointCount(0, text.length) <= maxLength) return text
    return text.substring(0, text.offsetByCodePoints(0, maxLength)) + "..."
}
