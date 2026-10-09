package cc.chenhe.qqnotifyevo.core

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test

class GroupMessageWindowTest {
    @Test
    fun expandedMessagesKeepChronologicalOrderWithNewestAtTheBottom() {
        val window = groupMessageWindow(
            messages = listOf("older", "newest"),
            maxVisibleMessages = 4
        )

        window.visibleMessages.shouldContainExactly("older", "newest")
        window.latestMessage!!.shouldBeEqual("newest")
        window.omittedCount.shouldBeEqual(0)
    }

    @Test
    fun expandedWindowReportsMessagesThatAreNotShown() {
        val window = groupMessageWindow(
            messages = listOf("one", "two", "three", "four", "five"),
            maxVisibleMessages = 3
        )

        window.visibleMessages.shouldContainExactly("three", "four", "five")
        window.latestMessage!!.shouldBeEqual("five")
        window.omittedCount.shouldBeEqual(2)
    }
}
