package cc.chenhe.qqnotifyevo.core

internal const val MAX_GROUP_EXPANDED_MESSAGES = 4

/**
 * Keeps the visible group messages in normal chat order: older at the top and
 * the newest message at the bottom.
 */
internal data class GroupMessageWindow<T>(
    val visibleMessages: List<T>,
    val omittedCount: Int
) {
    val latestMessage: T?
        get() = visibleMessages.lastOrNull()
}

internal fun <T> groupMessageWindow(
    messages: List<T>,
    maxVisibleMessages: Int
): GroupMessageWindow<T> {
    require(maxVisibleMessages > 0) { "maxVisibleMessages must be positive" }

    val omittedCount = (messages.size - maxVisibleMessages).coerceAtLeast(0)
    return GroupMessageWindow(
        visibleMessages = messages.takeLast(maxVisibleMessages),
        omittedCount = omittedCount
    )
}
