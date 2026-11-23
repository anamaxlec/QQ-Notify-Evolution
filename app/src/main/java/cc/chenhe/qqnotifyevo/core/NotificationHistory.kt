package cc.chenhe.qqnotifyevo.core

import cc.chenhe.qqnotifyevo.utils.Tag

internal const val MAX_HISTORY_MESSAGES = 25

enum class ConversationKind { PRIVATE, GROUP, BINDING, QZONE, QZONE_SPECIAL }

internal fun conversationNotificationTag(
    source: Tag,
    userId: Int,
    kind: ConversationKind,
    name: String,
    shortcutId: String? = null,
): String {
    val identifier = shortcutId?.takeIf { it.isNotEmpty() }?.let { "shortcut:$it" }
        ?: "name:$name"
    return "qqevo.${source.name}.$userId.${kind.name}:$identifier"
}

/** 按消息身份合并通知快照，保留内容相同但实际时间不同的新消息。 */
internal fun <T> mergeMessageHistory(
    history: List<T>,
    incoming: List<T>,
    unreadCount: Int? = null,
    previousUnreadCount: Int? = null,
    hasStableMessageTimes: Boolean = false,
    sameContent: (T, T) -> Boolean,
    sameMessage: (T, T) -> Boolean,
): List<T> {
    // 普通通知的 postTime 可能因头像更新而变动；原生消息时间则可区分内容相同的新消息。
    val oldMessages = if (!hasStableMessageTimes && incoming.size == 1 && history.isNotEmpty() && unreadCount != null &&
        unreadCount == previousUnreadCount && sameContent(history.last(), incoming.single())
    ) history.dropLast(1) else history
    val overlap = (minOf(oldMessages.size, incoming.size) downTo 1).firstOrNull { size ->
        oldMessages.takeLast(size).zip(incoming.take(size)).all { (old, new) -> sameMessage(old, new) }
    } ?: 0
    val limit = unreadCount?.takeIf { it > 0 }?.coerceAtMost(MAX_HISTORY_MESSAGES)
        ?: MAX_HISTORY_MESSAGES
    if (hasStableMessageTimes && overlap < incoming.size) {
        // 已知的旧快照可以刷新历史中的对应条目，保留它之后收到的消息。
        val lastReplayStart = oldMessages.size - incoming.size - 1
        val replayStart = (lastReplayStart downTo 0).firstOrNull { start ->
            incoming.indices.all { index -> sameMessage(oldMessages[start + index], incoming[index]) }
        }
        if (replayStart != null) {
            val refreshed = oldMessages.take(replayStart) + incoming + oldMessages.drop(replayStart + incoming.size)
            return refreshed.takeLast(limit)
        }
    }
    return (oldMessages.dropLast(overlap) + incoming).takeLast(limit)
}

/** 结构化消息的会话类型优先于 ticker 文本中的冒号。 */
internal fun resolveMessagingNotification(
    tag: Tag,
    title: String?,
    isGroup: Boolean,
    messages: List<NotificationMessage>,
    textNotification: QQNotification? = null,
): QQNotification? {
    val latest = messages.lastOrNull() ?: return null
    val titlePattern = """^(?:\[特别关心])?(?<name>.+?)(?:\s*[（(](?<num>\d+)条新消息[）)])?$""".toRegex()
    val titleGroups = title?.let { titlePattern.matchEntire(it)?.groups }
    val titleName = titleGroups?.get("name")?.value?.takeUnless { it == "QQ" || it == "TIM" }
    val titleCount = titleGroups?.get("num")?.value?.toIntOrNull()
    if (isGroup) {
        val previous = textNotification as? QQNotification.GroupMessage
        val name = titleName ?: previous?.groupName ?: return null
        val count = titleCount ?: previous?.unreadCount
        return QQNotification.GroupMessage(
            tag, name, latest.sender.removePrefix("[特别关心]"), latest.text,
            previous?.special == true || latest.sender.startsWith("[特别关心]"),
            count ?: messages.size, count, messages,
        )
    }
    val previous = textNotification as? QQNotification.PrivateMessage
    val name = titleName ?: previous?.nickname ?: latest.sender.removePrefix("[特别关心]")
    val count = titleCount ?: previous?.unreadCount
    return QQNotification.PrivateMessage(
        tag, name, latest.text,
        previous?.special == true || title?.startsWith("[特别关心]") == true,
        count ?: messages.size, count, messages,
    )
}
