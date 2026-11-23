package cc.chenhe.qqnotifyevo.core

import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test
import java.io.File

/** The native/custom split changes the old always-custom layout expectations. */
class ConversationNotificationSourceTest {
    @Test
    fun notificationBuilderKeepsConversationShortcut() {
        val source = source("InnerNotificationProcessor.kt")
        source.contains("builder.setShortcutInfo(shortcutInfo)").shouldBeEqual(true)
    }

    @Test
    fun conversationShortcutIsPublishedBeforePosting() {
        val source = source("InnerNotificationProcessor.kt")
        val publish = source.indexOf("ShortcutManagerCompat.pushDynamicShortcut(ctx, shortcutInfo)")
        val attach = source.indexOf("builder.setShortcutInfo(shortcutInfo)")
        (publish >= 0 && attach > publish).shouldBeEqual(true)
    }

    @Test
    fun customGroupNotificationDoesNotReserveSystemLargeIconColumn() {
        source().contains("if (useCustomView) null else conversationAvatar").shouldBeEqual(true)
        source().contains("shortcutInfo = if (useCustomView) null else shortcut").shouldBeEqual(true)
    }

    @Test
    fun groupNotificationOnlyUsesCustomViewsWhenSelected() {
        val source = source()
        source.contains("isGroup && groupNotificationStyle.usesCustomLayout").shouldBeEqual(true)
        source.contains("NotificationCompat.DecoratedCustomViewStyle()").shouldBeEqual(true)
        source.contains("NotificationCompat.MessagingStyle(").shouldBeEqual(true)
        source.contains("buildGroupCollapsedView(context, conversation, it, conversationAvatar)").shouldBeEqual(true)
    }

    @Test
    fun customGroupMetadataKeepsTheCountNextToTheTime() {
        val source = source()
        source.contains("val count = conversation.unreadCount").shouldBeEqual(true)
        source.contains("GroupUnreadPosition.BeforeTime").shouldBeEqual(true)
        source.contains("count > 1 && beforeTime").shouldBeEqual(true)
        source.contains("count > 1 && !beforeTime").shouldBeEqual(true)
        source.contains("bindGroupMetadata(context, conversation, latestMessage.time)").shouldBeEqual(true)
    }

    @Test
    fun customExpandedMessagesCanUseTheFullContentWidth() {
        val expanded = expandedBuilder()
        expanded.contains("rowEndPadding").shouldBeEqual(false)
        expanded.contains("rv.addView(R.id.row_messages, row)").shouldBeEqual(true)
        expanded.contains("View.MeasureSpec.EXACTLY").shouldBeEqual(true)
    }

    @Test
    fun expandedRowsUseSenderAwareSpacing() {
        val expanded = expandedBuilder()
        expanded.contains("val startsGroup = sender != previousSender").shouldBeEqual(true)
        expanded.contains("!compact && startsGroup -> 8").shouldBeEqual(true)
    }

    @Test
    fun groupNotificationKeepsSourceTimeAndFormatsMessageReceiveTime() {
        val source = source()
        source.contains("DateFormat.getTimeFormat(context)").shouldBeEqual(true)
        source.contains("format(Date(time))").shouldBeEqual(true)
        source.contains("setWhen(original.`when`.takeIf { it > 0 }").shouldBeEqual(true)
        source.contains("DateUtils.getRelativeTimeSpanString").shouldBeEqual(false)
    }

    @Test
    fun repeatedSenderRowsCollapseTheHiddenSenderLabel() {
        expandedBuilder().contains("R.id.row_sender, if (!compact && startsGroup) View.VISIBLE else View.GONE")
            .shouldBeEqual(true)
    }

    @Test
    fun groupAvatarCacheKeepsTheOriginalTransparentAvatar() {
        val source = source()
        source.contains("saveAvatar(key, it, force = kind == ConversationKind.GROUP)").shouldBeEqual(true)
        source.contains("canvas.drawColor(Color.WHITE)").shouldBeEqual(false)
        source.contains("legacyConversationName").shouldBeEqual(false)
        source("AvatarManager.kt").contains("legacyConversationName").shouldBeEqual(true)
    }

    @Test
    fun conversationShortcutAlwaysHasAGroupAvatarFallback() {
        val source = source()
        source.contains("avatarManager.getAvatar(conversation.key)").shouldBeEqual(true)
        source.contains("groupAvatarStyle.groupAvatarStyle()").shouldBeEqual(true)
        source.contains("setIcon(IconCompat.createWithBitmap(conversationAvatar))").shouldBeEqual(true)
    }

    @Test
    fun customExpandedRowsLeaveMemberAvatarsToNativeMessagingStyle() {
        val expanded = expandedBuilder()
        expanded.contains("generateInitialAvatar").shouldBeEqual(false)
        expanded.contains("setImageViewBitmap").shouldBeEqual(false)
        source().contains("groupMessageAvatar(sender, getMessageIcon(message))").shouldBeEqual(true)
    }

    @Test
    fun collapsedGroupLineKeepsTheSenderIdAtBodyWeight() {
        val source = source()
        source.contains("getString(R.string.notify_sender_message, formatDisplayName(message, isGroup), message.content)")
            .shouldBeEqual(true)
        source.contains("StyleSpan(Typeface.BOLD)").shouldBeEqual(false)
    }

    @Test
    fun compactRowsShowMoreMessagesWithTheSenderInline() {
        val expanded = expandedBuilder()
        expanded.contains("if (compact) 8 else 6").shouldBeEqual(true)
        expanded.contains("if (compact) formatMessageLine(message, true) else message.content").shouldBeEqual(true)
        expanded.contains("if (compact) 1 else 2").shouldBeEqual(true)
    }

    private fun expandedBuilder(): String = source()
        .substringAfter("private fun buildGroupExpandedView(")
        .substringBefore("private fun formatDisplayName(")

    private fun source(name: String = "NotificationProcessor.kt"): String = sequenceOf(
        File("src/main/java/cc/chenhe/qqnotifyevo/core/$name"),
        File("app/src/main/java/cc/chenhe/qqnotifyevo/core/$name"),
    ).first(File::isFile).readText()
}
