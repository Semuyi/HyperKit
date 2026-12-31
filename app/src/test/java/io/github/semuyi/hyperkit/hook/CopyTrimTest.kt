package io.github.semuyi.hyperkit.hook

import org.junit.Assert.assertEquals
import org.junit.Test

class CopyTrimTest {
    @Test fun punctuationKeepNoSpaceBeforeAndAfter() {
        assertEquals("传送门是一款服务应用，您可长按触发。", normalizeCopiedText("传送门是一款服务应用 ， 您可长按触发 。"))
        assertEquals("第1条：测试；第2条：通过", normalizeCopiedText("第1条 ： 测试 ； 第2条 ： 通过"))
    }

    @Test fun repeatsAndEdgesAreCollapsed() {
        assertEquals("hello world", normalizeCopiedText("  hello   world  "))
        assertEquals("你好 world 你好", normalizeCopiedText("你好 world 你好"))
    }

    @Test fun quotesAndBracketsFollowTheSameRule() {
        assertEquals("他说「你好」然后离开", normalizeCopiedText("他说 「 你好 」 然后离开"))
        assertEquals("详见（附录 A）", normalizeCopiedText("详见 （ 附录 A ）"))
    }

    @Test fun asciiPunctuationIsCleanedToo() {
        assertEquals("answer: 42, done!", normalizeCopiedText("answer : 42 , done !"))
    }
}
