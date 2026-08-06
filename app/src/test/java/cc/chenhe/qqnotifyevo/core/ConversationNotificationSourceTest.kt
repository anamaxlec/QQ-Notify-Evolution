package cc.chenhe.qqnotifyevo.core

import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test
import java.io.File

class ConversationNotificationSourceTest {
    @Test
    fun notificationBuilderKeepsConversationShortcut() {
        val source = findInnerNotificationProcessor().readText()

        source.contains("shortcutInfo?.also { builder.setShortcutInfo(it) }")
            .shouldBeEqual(true)
    }

    @Test
    fun conversationShortcutIsPublishedBeforePosting() {
        val source = findNotificationProcessor().readText()

        source.contains("ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)")
            .shouldBeEqual(true)
    }

    @Test
    fun groupNotificationDoesNotReserveSystemLargeIconColumn() {
        val source = findNotificationProcessor().readText()

        source.substringAfter("return createNotification(")
            .substringBefore("original = original")
            .contains("largeIcon = if (isGroup) null else")
            .shouldBeEqual(true)
    }

    @Test
    fun groupNotificationUsesNativeTypographyForCollapsedAndCustomExpandedViews() {
        val source = findNotificationProcessor().readText()

        source.contains("buildGroupCollapsedView(context, conversation, it)")
            .shouldBeEqual(true)
        source.contains("customContentView = customCollapsedView")
            .shouldBeEqual(true)
        source.contains("customBigView = groupWindow?.let")
            .shouldBeEqual(true)
    }

    @Test
    fun collapsedGroupMetaUsesOneUiSpacing() {
        val source = findNotificationProcessor().readText()

        source.contains("private const val COLLAPSED_META_SEPARATOR").shouldBeEqual(false)
        source.contains("conversation.messages.size.toString()").shouldBeEqual(true)
        source.contains("if (conversation.messages.size > 1)").shouldBeEqual(true)
        source.contains("rv.setViewVisibility(R.id.collapsed_count, View.GONE)")
            .shouldBeEqual(true)
        source.contains("R.id.collapsed_time,\n            receivedTime").shouldBeEqual(true)
    }

    @Test
    fun firstExpandedMessageReservesTheAvatarColumn() {
        val source = findNotificationProcessor().readText()

        source.contains("val rowEndPadding = if (i == 0) dpToPx(context, 48) else 0")
            .shouldBeEqual(true)
        source.contains(
            "rv.setViewPadding(rowIds[i], 0, rowTopPadding, rowEndPadding, 0)",
        ).shouldBeEqual(true)
    }

    @Test
    fun expandedRowsUseSenderAwareSpacing() {
        val source = findNotificationProcessor().readText()

        source.contains("i == 0 -> 2").shouldBeEqual(true)
        source.contains("sender == lastSender -> 2").shouldBeEqual(true)
        source.contains("else -> 4").shouldBeEqual(true)
    }

    @Test
    fun groupNotificationUsesTheMessageReceiveTime() {
        val source = findNotificationProcessor().readText()

        source.contains("DateFormat.getTimeFormat(context)").shouldBeEqual(true)
        source.contains("format(Date(latestMessage.time))").shouldBeEqual(true)
        source.contains("whenMillis = lastMsg?.time").shouldBeEqual(true)
        source.contains("DateUtils.getRelativeTimeSpanString").shouldBeEqual(false)
    }

    @Test
    fun repeatedSenderRowsCollapseTheHiddenSenderLabel() {
        val source = findNotificationProcessor().readText()

        source.contains("rv.setViewVisibility(senderIds[i], View.GONE)")
            .shouldBeEqual(true)
    }

    @Test
    fun groupAvatarCacheKeepsTheOriginalTransparentAvatar() {
        val source = findNotificationProcessor().readText()

        source.contains("getNotifyAvatar(context, original)").shouldBeEqual(true)
        source.contains("saveAvatar(r.groupName.hashCode(), it, force = true)")
            .shouldBeEqual(true)
        source.substringAfter("is QQNotification.GroupMessage ->")
            .substringBefore("is QQNotification.HiddenMessage")
            .contains("if (r.num == 1)")
            .shouldBeEqual(false)
    }

    @Test
    fun conversationShortcutAlwaysHasAGroupAvatarFallback() {
        val source = findNotificationProcessor().readText()

        source.contains("conversationAvatar(conversation)").shouldBeEqual(true)
        source.contains("conversationAvatar(conversation)?.let { IconCompat.createWithBitmap(it) }")
            .shouldBeEqual(true)
    }

    @Test
    fun groupExpandedRowsNeverGenerateMemberAvatars() {
        val source = findNotificationProcessor().readText()
        val expandedBuilder = source
            .substringAfter("private fun buildGroupExpandedView(")
            .substringBefore("private fun dpToPx(")

        expandedBuilder.contains("showMessageAvatars").shouldBeEqual(false)
        expandedBuilder.contains("generateInitialAvatar").shouldBeEqual(false)
        expandedBuilder.contains("rv.setViewVisibility(avatarIds[i], View.GONE)")
            .shouldBeEqual(true)
        expandedBuilder.contains("rv.setViewPadding(R.id.row_overflow, 0, 0, 0, 0)")
            .shouldBeEqual(true)
    }

    @Test
    fun collapsedGroupLineKeepsTheSenderIdAtBodyWeight() {
        val source = findNotificationProcessor().readText()

        source.contains("return \"\$sender: \${message.content}\"").shouldBeEqual(true)
        source.contains("StyleSpan(Typeface.BOLD)").shouldBeEqual(false)
    }

    private fun findInnerNotificationProcessor(): File {
        return sequenceOf(
            File("src/main/java/cc/chenhe/qqnotifyevo/core/InnerNotificationProcessor.kt"),
            File("app/src/main/java/cc/chenhe/qqnotifyevo/core/InnerNotificationProcessor.kt"),
        ).firstOrNull(File::isFile)
            ?: error("InnerNotificationProcessor.kt not found")
    }

    private fun findNotificationProcessor(): File {
        return sequenceOf(
            File("src/main/java/cc/chenhe/qqnotifyevo/core/NotificationProcessor.kt"),
            File("app/src/main/java/cc/chenhe/qqnotifyevo/core/NotificationProcessor.kt"),
        ).firstOrNull(File::isFile)
            ?: error("NotificationProcessor.kt not found")
    }
}
