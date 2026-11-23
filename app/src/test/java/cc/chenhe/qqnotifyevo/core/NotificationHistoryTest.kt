package cc.chenhe.qqnotifyevo.core

import cc.chenhe.qqnotifyevo.utils.Tag
import org.junit.Assert.*
import org.junit.Test

class NotificationHistoryTest {
    private data class Entry(val sender: String, val text: String, val time: Long, val avatar: String? = null)

    private fun merge(
        old: List<Entry>, incoming: List<Entry>, count: Int? = null, previousCount: Int? = null,
        hasStableMessageTimes: Boolean = false,
    ) = mergeMessageHistory(
        old, incoming, count, previousCount,
        hasStableMessageTimes = hasStableMessageTimes,
        sameContent = { a, b -> a.sender == b.sender && a.text == b.text },
        sameMessage = { a, b -> a.sender == b.sender && a.text == b.text && a.time == b.time },
    )

    @Test
    fun cumulativeSnapshotDoesNotDuplicateExistingMessages() {
        val first = Entry("朋友", "第一条", 1)
        val second = Entry("朋友", "第二条", 2)
        assertEquals(listOf(first, second), merge(listOf(first), listOf(first, second)))
        assertEquals(listOf(first, second), merge(listOf(first, second), listOf(first, second)))
    }

    @Test
    fun slidingSnapshotMergesItsOverlap() {
        val entries = (1L..3).map { Entry("朋友", "消息$it", it) }
        assertEquals(entries, merge(entries.take(2), entries.drop(1)))
    }

    @Test
    fun replayedSnapshotRefreshesOlderMessagesWithoutReplacingLatest() {
        val entries = (1L..3).map { Entry("朋友", "消息$it", it) }
        val replayed = entries.take(2).map { it.copy(avatar = "更新后的头像") }
        assertEquals(replayed + entries.last(), merge(entries, replayed, hasStableMessageTimes = true))
        assertEquals(
            listOf(replayed.last(), entries.last()),
            merge(entries, replayed, count = 2, previousCount = 3, hasStableMessageTimes = true),
        )
    }

    @Test
    fun movingSnapshotWithStableTimesStillAppendsNewMessages() {
        val entries = (1L..4).map { Entry("朋友", "好", it) }
        val incoming = entries.drop(1).map { it.copy(avatar = "更新后的头像") }
        assertEquals(listOf(entries.first()) + incoming, merge(entries.take(3), incoming, hasStableMessageTimes = true))
    }

    @Test
    fun identicalTextSentAtDifferentTimesRemainsTwoMessages() {
        val first = Entry("朋友", "好", 1)
        val second = Entry("朋友", "好", 2)
        assertEquals(listOf(first, second), merge(listOf(first), listOf(second)))
        assertEquals(listOf(first, second), merge(listOf(first), listOf(second), 2, 1))
    }

    @Test
    fun unchangedUnreadCountUpdatesLatestWithoutLosingOlderMessage() {
        val first = Entry("朋友", "第一条", 1)
        val latest = Entry("朋友", "最后一条", 2)
        val updated = latest.copy(time = 3)
        assertEquals(listOf(first, updated), merge(listOf(first, latest), listOf(updated), 2, 2))
    }

    @Test
    fun stableMessageTimeKeepsNewMessageWhenUnreadCountStaysTheSame() {
        val old = listOf(Entry("朋友", "好", 1), Entry("朋友", "好", 2))
        val latest = Entry("朋友", "好", 3)
        val result = mergeMessageHistory(
            old, listOf(latest), unreadCount = 2, previousUnreadCount = 2,
            hasStableMessageTimes = true,
            sameContent = { a, b -> a.sender == b.sender && a.text == b.text },
            sameMessage = { a, b -> a == b },
        )
        assertEquals(listOf(old.last(), latest), result)
    }

    @Test
    fun unreadCountResetDropsTheReadHistory() {
        val old = listOf(Entry("朋友", "已读", 1), Entry("朋友", "已读", 2))
        val new = Entry("朋友", "新消息", 3)
        assertEquals(listOf(new), merge(old, listOf(new), 1, 2))
    }

    @Test
    fun longConversationsRetainLatestMessages() {
        val entries = (1L..80).map { Entry("朋友", "消息$it", it) }
        assertEquals(entries.takeLast(MAX_HISTORY_MESSAGES), merge(emptyList(), entries))
    }

    @Test
    fun conversationTagsSeparateSourcesProfilesAndConversationKinds() {
        val tags = listOf(
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.PRIVATE, "相同名称"),
            conversationNotificationTag(Tag.TIM, 0, ConversationKind.PRIVATE, "相同名称"),
            conversationNotificationTag(Tag.QQ, 10, ConversationKind.PRIVATE, "相同名称"),
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.GROUP, "相同名称"),
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.QZONE, "相同名称"),
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.QZONE_SPECIAL, "相同名称"),
        )
        assertEquals(tags.size, tags.toSet().size)
        assertNotEquals(
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.PRIVATE, "FB"),
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.PRIVATE, "Ea"),
        )
    }

    @Test
    fun stableShortcutKeepsConversationTogetherAfterDisplayNameChanges() {
        assertEquals(
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.PRIVATE, "旧昵称", "contact-123"),
            conversationNotificationTag(Tag.QQ, 0, ConversationKind.PRIVATE, "新昵称", "contact-123"),
        )
    }

    @Test
    fun structuredPrivateMessageWithColonIsNotTreatedAsGroup() {
        val message = NotificationMessage("临时联系人", "提醒: 请查看", 100)
        val result = resolveMessagingNotification(Tag.QQ, "临时联系人(2条新消息)", false, listOf(message))
        assertTrue(result is QQNotification.PrivateMessage)
        result as QQNotification.PrivateMessage
        assertEquals("临时联系人", result.nickname)
        assertEquals(2, result.unreadCount)
        assertEquals(listOf(message), result.messages)
    }

    @Test
    fun structuredGroupRetainsEverySenderAndTimestamp() {
        val messages = listOf(NotificationMessage("甲", "一", 100), NotificationMessage("乙", "二", 200))
        val result = resolveMessagingNotification(Tag.QQ, "测试群", true, messages) as QQNotification.GroupMessage
        assertEquals("测试群", result.groupName)
        assertEquals("乙", result.nickname)
        assertEquals(messages, result.messages)
        assertEquals(2, result.num)
    }

    @Test
    fun structuredSingleMessageWithoutUnreadCountKeepsEarlierMessages() {
        val first = NotificationMessage("临时联系人", "第一条", 100)
        val second = NotificationMessage("临时联系人", "第二条", 200)
        val resolved = resolveMessagingNotification(Tag.QQ, "临时联系人", false, listOf(second))
            as QQNotification.PrivateMessage
        assertNull(resolved.unreadCount)
        val result = mergeMessageHistory(
            listOf(first), resolved.messages, resolved.unreadCount,
            sameContent = { a, b -> a.sender == b.sender && a.text == b.text },
            sameMessage = { a, b -> a.sender == b.sender && a.text == b.text && a.time == b.time },
        )
        assertEquals(listOf(first, second), result)
    }
}
