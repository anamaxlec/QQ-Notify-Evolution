package cc.chenhe.qqnotifyevo.core

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import cc.chenhe.qqnotifyevo.BuildConfig
import cc.chenhe.qqnotifyevo.utils.Tag
import org.json.JSONObject
import timber.log.Timber

/**
 * 已知的 QQ 通知种类
 */
sealed class QQNotification {
    abstract val tag: Tag

    /** 隐藏了消息内容的通知 */
    data class HiddenMessage(override val tag: Tag) : QQNotification()

    /** QQ 空间特别关心动态推送 */
    data class QZoneSpecialPost(override val tag: Tag, val content: String) : QQNotification()

    /** QQ 空间动态：点赞评论等 */
    data class QZoneMessage(override val tag: Tag, val content: String, val num: Int) :
        QQNotification()

    /**
     * 群聊消息
     * @param nickname 消息发送者昵称，通常是在群聊中的昵称
     * @param special 特别关心
     */
    data class GroupMessage(
        override val tag: Tag,
        val groupName: String,
        val nickname: String,
        val message: String,
        val special: Boolean,
        val num: Int,
        val unreadCount: Int? = null,
        val messages: List<NotificationMessage> = emptyList(),
    ) : QQNotification()

    /**
     * 私聊消息
     * @param special 特别关心
     */
    data class PrivateMessage(
        override val tag: Tag,
        val nickname: String,
        val message: String,
        val special: Boolean,
        val num: Int,
        val unreadCount: Int? = null,
        val messages: List<NotificationMessage> = emptyList(),
    ) : QQNotification()

    /**
     * 来自关联账号的消息
     * @param sender 消息发送者昵称，不是被关联账号的昵称
     */
    data class BindingAccountMessage(
        override val tag: Tag,
        val sender: String,
        val message: String,
        val num: Int,
    ) : QQNotification()
}

data class NotificationMessage(
    val sender: String,
    val text: String,
    val time: Long,
    val icon: IconCompat? = null,
)

private const val TAG = "NotificationResolver"

/**
 * A resolver that can parse arbitrary notification from QQ (or TIM e.g.) into a known pattern.
 * Not responsible for managing history. In general, different implementations work for different
 * source APPs and versions.
 */
interface NotificationResolver {

    /**
     * Resolve the given notification into a known pattern.
     * @return resolved pattern, `null` if not matched.
     */
    fun resolveNotification(
        packageName: String,
        tag: Tag,
        sbn: StatusBarNotification
    ): QQNotification? {
        val original = sbn.notification ?: return null
        // 通知的文字字段为 CharSequence，新版客户端可能使用 SpannableString。
        val title = original.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val content = original.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: original.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: original.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.lastOrNull()?.toString()
        val ticker = original.tickerText?.toString()

        if (BuildConfig.DEBUG) {
            val jsonStr = JSONObject().apply {
                put("title", title)
                put("ticker", ticker)
                put("content", content)
            }.toString()
            Timber.tag(TAG).v(jsonStr)
        }

        Timber.tag(TAG).v("Title: $title; Ticker: $ticker; Content: $content")
        val resolved = resolveNotification(tag, title, content, ticker)
        if (resolved != null && resolved !is QQNotification.GroupMessage && resolved !is QQNotification.PrivateMessage) {
            return resolved
        }
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(original)
        if (style != null) {
            val messages = style.messages.mapNotNull { message ->
                val text = message.text?.toString()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                // sender 为空代表本用户发出的消息，不把回复误当成新收到的消息。
                val sender = message.person?.name?.toString() ?: return@mapNotNull null
                NotificationMessage(sender, text, message.timestamp, message.person?.icon)
            }
            resolveMessagingNotification(
                tag, style.conversationTitle?.toString() ?: title,
                style.isGroupConversation, messages, resolved
            )?.also { return it }
        }
        return resolved
    }

    /**
     * Resolve the given notification components into a known pattern.
     * @return resolved pattern, `null` if not matched.
     */
    fun resolveNotification(
        tag: Tag,
        title: String?,
        content: String?,
        ticker: String?,
    ): QQNotification?
}
