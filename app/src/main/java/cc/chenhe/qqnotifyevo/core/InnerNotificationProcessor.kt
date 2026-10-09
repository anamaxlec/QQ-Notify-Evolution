package cc.chenhe.qqnotifyevo.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import cc.chenhe.qqnotifyevo.utils.NotifyChannel
import cc.chenhe.qqnotifyevo.utils.Tag
import cc.chenhe.qqnotifyevo.utils.hasPermission
import kotlinx.coroutines.CoroutineScope
import timber.log.Timber

/**
 * 配合 [cc.chenhe.qqnotifyevo.service.NotificationMonitorService] 使用的通知处理器，将直接发送新的通知并将原生通知移除。
 *
 * 使用会话 tag 发布通知，同一个聊天更新同一张通知，成功发布后才取消原始通知。
 */
class InnerNotificationProcessor(
    private val commander: Commander,
    context: Context,
    scope: CoroutineScope,
) : NotificationProcessor(context, scope) {

    companion object {
        private const val TAG = "InnerNotifyProcessor"
    }

    interface Commander {
        fun cancelNotification(key: String)
    }

    private data class PostedConversation(
        val source: Tag,
        val channel: NotifyChannel,
        val conversation: Conversation,
        val original: Notification,
    )

    private val postedConversations = linkedMapOf<String, PostedConversation>()

    /**
     * 清空对应来源的通知与历史记录，内部调用了单参 [clearHistory].
     */
    fun clearHistory(context: Context, tag: Tag) {
        clearHistory(tag)
        val keys = postedConversations.filterValues { it.source == tag }.keys.toList()
        Timber.tag(TAG).v("Clear all evolutionary notifications.")
        NotificationManagerCompat.from(context).apply {
            keys.forEach { key ->
                postedConversations.remove(key)
                cancel(key, 0)
            }
        }
    }

    private fun sendNotification(context: Context, key: String, notification: Notification): Boolean {
        @SuppressLint("MissingPermission")
        return try {
            val manager = NotificationManagerCompat.from(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !context.hasPermission(Manifest.permission.POST_NOTIFICATIONS) ||
                !manager.areNotificationsEnabled()
            ) return false
            val channel = manager.getNotificationChannel(notification.channelId) ?: return false
            if (channel.importance == NotificationManager.IMPORTANCE_NONE) return false
            manager.notify(key, 0, notification)
            true
        } catch (e: RuntimeException) {
            Timber.tag(TAG).w(e, "Cannot post enhanced notification; keep the original")
            false
        }
    }

    override fun renewQzoneNotification(
        context: Context, tag: Tag, conversation: Conversation,
        sbn: StatusBarNotification, original: Notification
    ): Notification {

        val notification = createQZoneNotification(context, tag, conversation, original).apply {
            contentIntent = conversation.contentIntent
            deleteIntent = conversation.deleteIntent
        }
        if (sendNotification(context, conversation.key, notification)) {
            postedConversations[conversation.key] = PostedConversation(tag, NotifyChannel.QZONE, conversation, original)
            commander.cancelNotification(sbn.key)
        }

        return notification
    }

    override fun renewConversionNotification(
        context: Context,
        tag: Tag,
        channel: NotifyChannel,
        conversation: Conversation,
        sbn: StatusBarNotification,
        original: Notification
    ): Notification {
        // 群聊即使选择“特别关心”渠道，也仍然需要正常发布。
        val notification = createConversationNotification(context, tag, channel, conversation, original).apply {
            contentIntent = conversation.contentIntent
            deleteIntent = conversation.deleteIntent
        }
        if (sendNotification(context, conversation.key, notification)) {
            postedConversations[conversation.key] = PostedConversation(tag, channel, conversation, original)
            commander.cancelNotification(sbn.key)
        }
        return notification
    }

    override fun buildNotification(
        builder: NotificationCompat.Builder,
        shortcutInfo: ShortcutInfoCompat?
    ): Notification {
        // 原生会话需要已发布的长期 shortcut；自绘不会传入，避免套用会话容器。
        if (shortcutInfo != null) {
            try {
                if (ShortcutManagerCompat.pushDynamicShortcut(ctx, shortcutInfo)) {
                    builder.setShortcutInfo(shortcutInfo)
                }
            } catch (e: RuntimeException) {
                Timber.tag(TAG).w(e, "Cannot publish conversation shortcut")
            }
        }
        return builder.build()
    }

    override fun onNotificationStyleChanged(groupsOnly: Boolean) {
        postedConversations.values.toList().filter {
            it.channel != NotifyChannel.QZONE && (!groupsOnly || it.conversation.isGroup)
        }.forEach { posted ->
            val notification = createConversationNotification(
                ctx, posted.source, posted.channel, posted.conversation, posted.original
            ).apply {
                contentIntent = posted.conversation.contentIntent
                deleteIntent = posted.conversation.deleteIntent
                flags = flags or Notification.FLAG_ONLY_ALERT_ONCE
            }
            sendNotification(ctx, posted.conversation.key, notification)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, reason: Int) {
        super.onNotificationRemoved(sbn, reason)
        if (sbn.packageName != ctx.packageName) return
        val key = sbn.notification.extras.getString(NOTIFICATION_EXTRA_CONVERSATION) ?: return
        val posted = postedConversations[key] ?: return
        if (getHistoryMessage(posted.source).none { it.key == key }) postedConversations.remove(key)
    }
}
