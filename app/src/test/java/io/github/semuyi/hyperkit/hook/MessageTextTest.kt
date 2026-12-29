package io.github.semuyi.hyperkit.hook

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageTextTest {
    @Test
    fun recordingUsesOnlyTheAppLabelAndCount() {
        assertEquals("测试 应用 · 1 条新消息", recordingMessage("测试\r\n应用", 0, true))
        assertEquals("Test · 1 new message", recordingMessage("Test", 1, false))
        assertEquals("Test · 8 new messages", recordingMessage("Test", 8, false))
    }

    @Test
    fun keepsWholeMessageWhenUnlimited() {
        val content = "字".repeat(1000)
        assertEquals("名字: $content", formatMessage("名字", content, 0))
    }

    @Test
    fun joinsLines() {
        assertEquals("A: b c", formatMessage("A", "b\r\n\nc", 0))
    }

    @Test
    fun limitCountsWholeCharacters() {
        assertEquals("A: 😀😀...", formatMessage("A", "😀😀😀", 5))
        assertEquals("A: 😀😀😀", formatMessage("A", "😀😀😀", 6))
    }
}
