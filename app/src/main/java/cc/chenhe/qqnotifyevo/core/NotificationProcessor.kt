package cc.chenhe.qqnotifyevo.core

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.Typeface
import android.service.notification.StatusBarNotification
import android.service.notification.NotificationListenerService
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.datastore.preferences.core.edit
import cc.chenhe.qqnotifyevo.R
import cc.chenhe.qqnotifyevo.ui.MainActivity
import cc.chenhe.qqnotifyevo.utils.*
import cc.chenhe.qqnotifyevo.utils.SpecialGroupChannel.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.util.*
import kotlin.math.roundToInt

abstract class NotificationProcessor(context: Context, scope: CoroutineScope) {

    companion object {
        private const val TAG = "NotificationProcessor"

        /**
         * 用于在优化后的通知中保留原始来源标记。通过 [Notification.extras] 提取。
         *
         * 值为 [String] 类型，关联于 [Tag].
         */
        const val NOTIFICATION_EXTRA_TAG = "qqevo.tag"
        const val NOTIFICATION_EXTRA_CONVERSATION = "qqevo.conversation"

        fun getTagFromPackageName(packageName: String): Tag {
            return when (packageName) {
                "com.tencent.mobileqq" -> Tag.QQ
                "com.tencent.tim" -> Tag.TIM
                else -> Tag.UNKNOWN
            }
        }
    }

    protected val ctx: Context = context.applicationContext
    private var iconStyle: IconStyle = IconStyle.Auto
    private var groupNotificationStyle = GroupNotificationStyle.Native
    private var groupUnreadPosition = GroupUnreadPosition.BeforeTime
    private var preferencesLoaded = false
    private var nicknameFormat: String = PREFERENCE_NICKNAME_FORMAT_DEFAULT
    private var groupAvatarStyle: AvatarStyle = PREFERENCE_GROUP_AVATAR_STYLE_DEFAULT
    private var formatNickname: Boolean = PREFERENCE_FORMAT_NICKNAME_DEFAULT
    private var showSpecialPrefix: Boolean = PREFERENCE_SHOW_SPECIAL_PREFIX_DEFAULT
    private var specialGroupChannel: SpecialGroupChannel = PREFERENCE_SPECIAL_GROUP_CHANNEL_DEFAULT

    private val qzoneSpecialTitle = context.getString(R.string.notify_qzone_special_title)

    private val qqHistory = ArrayList<Conversation>()
    private val timHistory = ArrayList<Conversation>()

    private val avatarManager =
        AvatarManager.get(getAvatarDiskCacheDir(ctx), getAvatarCachePeriod(context))
    private val resolver: NotificationResolver = DelegateNotificationResolver()

    init {
        scope.launch {
            context.dataStore.data.collect { pref ->
                val newStyle = GroupNotificationStyle.fromValue(pref[PREFERENCE_GROUP_NOTIFICATION_STYLE])
                val newPosition = GroupUnreadPosition.fromValue(pref[PREFERENCE_GROUP_UNREAD_POSITION])
                val newIconStyle = IconStyle.fromValue(pref[PREFERENCE_ICON])
                val iconChanged = preferencesLoaded && newIconStyle != iconStyle
                val styleChanged = preferencesLoaded &&
                    (newStyle != groupNotificationStyle ||
                        newStyle == GroupNotificationStyle.Custom && newPosition != groupUnreadPosition)
                groupNotificationStyle = newStyle
                groupUnreadPosition = newPosition
                iconStyle = newIconStyle
                nicknameFormat =
                    pref[PREFERENCE_NICKNAME_FORMAT] ?: PREFERENCE_NICKNAME_FORMAT_DEFAULT
                formatNickname =
                    pref[PREFERENCE_FORMAT_NICKNAME] ?: PREFERENCE_FORMAT_NICKNAME_DEFAULT
                groupAvatarStyle = AvatarStyle.fromValue(pref[PREFERENCE_GROUP_AVATAR_STYLE])
                showSpecialPrefix =
                    pref[PREFERENCE_SHOW_SPECIAL_PREFIX] ?: PREFERENCE_SHOW_SPECIAL_PREFIX_DEFAULT
                specialGroupChannel =
                    SpecialGroupChannel.fromValue(pref[PREFERENCE_SPECIAL_GROUP_CHANNEL])
                avatarManager.period = AvatarCacheAge.fromValue(pref[PREFERENCE_AVATAR_CACHE_AGE]).v
                preferencesLoaded = true
                if (styleChanged || iconChanged) onNotificationStyleChanged(groupsOnly = !iconChanged)
            }
        }
    }

    /**
     * 清空此来源所有会话（包括 QQ 空间）历史记录。
     *
     * @param tag 来源标记。
     */
    fun clearHistory(tag: Tag) {
        Timber.tag(TAG).v("Clear history. tag=$tag")
        getHistoryMessage(tag).clear()
    }

    /**
     * 清空此来源特别关心 QQ 空间动态推送历史记录。不清除与我相关的动态或其他聊天消息。
     *
     * @param tag 来源标记。
     */
    private fun clearQzoneSpecialHistory(tag: Tag) {
        Timber.tag(TAG).d("Clear QZone history. tag=$tag")
        getHistoryMessage(tag).removeIf {
            it.kind == ConversationKind.QZONE_SPECIAL
        }
    }

    /**
     * 检测到合并消息的回调。
     *
     * 合并消息：有 x 个联系人给你发过来y条新消息
     *
     * @param isBindingMsg 是否来自关联 QQ 的消息。
     */
    protected open fun onMultiMessageDetected(isBindingMsg: Boolean) {}

    protected open fun onNotificationStyleChanged(groupsOnly: Boolean) {}

    /**
     * 创建优化后的QQ空间通知。
     *
     * @param tag 来源应用标记。
     * @param conversation 需要展示的内容。
     * @param original 原始通知。
     *
     * @return 优化后的通知。
     */
    protected abstract fun renewQzoneNotification(
        context: Context,
        tag: Tag,
        conversation: Conversation,
        sbn: StatusBarNotification,
        original: Notification
    ): Notification

    /**
     * 创建优化后的会话消息通知。
     *
     * @param tag 来源应用标记。
     * @param channel 隶属的通知渠道。
     * @param conversation 需要展示的内容。
     * @param original 原始通知。
     *
     * @return 优化后的通知。
     */
    protected abstract fun renewConversionNotification(
        context: Context,
        tag: Tag,
        channel: NotifyChannel,
        conversation: Conversation,
        sbn: StatusBarNotification,
        original: Notification
    ): Notification


    /**
     * 解析原始通知，返回优化后的通知。
     *
     * @param packageName 来源应用包名。
     * @param sbn 原始通知。
     * @return 优化后的通知。若未匹配到已知模式或消息内容被隐藏则返回 `null`.
     */
    fun resolveNotification(
        context: Context,
        packageName: String,
        sbn: StatusBarNotification
    ): Notification? {
        val original = sbn.notification ?: return null
        if (original.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT or
                    Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            original.category == Notification.CATEGORY_CALL
        ) return null
        val tag = getTagFromPackageName(packageName)
        if (tag == Tag.UNKNOWN) {
            return null
        }

        return when (val r = resolver.resolveNotification(packageName, tag, sbn)) {
            is QQNotification.BindingAccountMessage -> {
                val conversation = addMessage(
                    tag = r.tag,
                    kind = ConversationKind.BINDING,
                    sbn = sbn,
                    name = context.getString(R.string.notify_binding_msg_title, r.sender),
                    content = r.message,
                    group = null,
                    special = false,
                    unreadCount = r.num.takeIf { it > 1 },
                )
                Timber.tag(TAG).d("[Binding] Sender: ${r.sender}; Text: ${r.message}")
                val channel = NotifyChannel.FRIEND
                renewConversionNotification(context, r.tag, channel, conversation, sbn, original)
            }

            is QQNotification.GroupMessage -> {
                val conversation = addMessage(
                    tag = r.tag,
                    kind = ConversationKind.GROUP,
                    sbn = sbn,
                    name = r.nickname,
                    content = r.message,
                    group = r.groupName,
                    special = r.special,
                    unreadCount = r.unreadCount,
                    messages = r.messages,
                )
                Timber.tag(TAG)
                    .d("[${if (r.special) "GroupS" else "Group"}] Name: ${r.nickname}; Group: ${r.groupName}; Text: ${r.message}")
                val channel = if (r.special) {
                    when (specialGroupChannel) {
                        Group -> NotifyChannel.GROUP
                        Special -> NotifyChannel.FRIEND_SPECIAL
                    }
                } else {
                    NotifyChannel.GROUP
                }
                renewConversionNotification(context, r.tag, channel, conversation, sbn, original)
            }

            is QQNotification.HiddenMessage -> {
                Timber.tag(TAG).v("Hidden message content, skip")
                null
            }

            is QQNotification.PrivateMessage -> {
                val conversation = addMessage(
                    tag = r.tag,
                    kind = ConversationKind.PRIVATE,
                    sbn = sbn,
                    name = r.nickname,
                    content = r.message,
                    group = null,
                    special = r.special,
                    unreadCount = r.unreadCount,
                    messages = r.messages,
                )
                val prefix = if (r.special) "[FriendS]" else "[Friend]"
                Timber.tag(TAG).d("$prefix Name: ${r.nickname}; Text: ${r.message}")
                val channel = if (r.special) {
                    NotifyChannel.FRIEND_SPECIAL
                } else {
                    NotifyChannel.FRIEND
                }
                renewConversionNotification(context, r.tag, channel, conversation, sbn, original)
            }

            is QQNotification.QZoneMessage -> {
                val conversation = addMessage(
                    tag = r.tag,
                    kind = ConversationKind.QZONE,
                    sbn = sbn,
                    name = context.getString(R.string.notify_qzone_title),
                    content = r.content,
                    group = null,
                    special = false,
                    unreadCount = r.num,
                )
                Timber.tag(TAG).d("[QZone] content: ${r.content}")
                renewQzoneNotification(context, r.tag, conversation, sbn, original)
            }

            is QQNotification.QZoneSpecialPost -> {
                val conversation = addMessage(
                    tag = r.tag,
                    kind = ConversationKind.QZONE_SPECIAL,
                    sbn = sbn,
                    name = qzoneSpecialTitle,
                    content = r.content,
                    group = null,
                    special = false
                )
                // 由于特别关心动态推送的通知没有显示未读消息个数，所以这里无法提取并删除多余的历史消息。
                // Workaround: 在通知删除回调下来匹配并清空特别关心动态历史记录。
                Timber.tag(TAG).d("[QZoneSpecial] content: ${r.content}")
                renewQzoneNotification(context, r.tag, conversation, sbn, original)
            }

            null -> {
                Timber.tag(TAG).w("[None] Not match any pattern")
                null
            }
        }

    }


    open fun onNotificationRemoved(sbn: StatusBarNotification, reason: Int) {
        if (sbn.packageName != ctx.packageName) return
        val tag = Tag.entries.firstOrNull {
            it.name == sbn.notification.extras.getString(NOTIFICATION_EXTRA_TAG)
        } ?: return
        if (tag == Tag.UNKNOWN) return
        val title = sbn.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        Timber.tag(TAG).v("onNotificationRemoved: Tag=$tag, Reason=$reason, Title=$title")
        if (reason == NotificationListenerService.REASON_CLICK ||
            reason == NotificationListenerService.REASON_CANCEL ||
            reason == NotificationListenerService.REASON_CANCEL_ALL ||
            reason == NotificationListenerService.REASON_GROUP_SUMMARY_CANCELED
        ) {
            val key = sbn.notification.extras.getString(NOTIFICATION_EXTRA_CONVERSATION)
            getHistoryMessage(tag).removeIf { it.key == key }
            if (key == null && title == qzoneSpecialTitle) clearQzoneSpecialHistory(tag)
        }
        // 清除关联的 long live shortcut
        // 因为 QQ 的限制，shortcut 并不能直接跳转对话框，仅用于满足 Android 11 「会话」通知的要求
        // 所以保留它没有任何意义
        sbn.notification.shortcutId?.also { shortcutId ->
            if (shortcutId.isNotEmpty()) {
                ShortcutManagerCompat.removeLongLivedShortcuts(ctx, listOf(shortcutId))
            }
        }
    }

    /** 保留圆形头像的透明边缘，交给原生消息通知渲染。 */
    private fun getNotifyLargeIcon(context: Context, notification: Notification): Bitmap? {
        return try {
            notification.getLargeIcon()?.loadDrawable(context)?.toBitmap()
        } catch (e: RuntimeException) {
            Timber.tag(TAG).w(e, "Cannot load notification avatar")
            null
        }
    }

    private fun getMessageIcon(message: NotificationMessage): Bitmap? = try {
        message.icon?.loadDrawable(ctx)?.toBitmap()
    } catch (e: RuntimeException) {
        Timber.tag(TAG).w(e, "Cannot load sender avatar")
        null
    }

    /**
     * 按所选样式生成首字头像，用于消息列表中缺失真实头像的发送者。
     */
    private fun generateInitialAvatar(
        name: CharSequence,
        style: AvatarStyle = AvatarStyle.Soft
    ): Bitmap {
        if (style == AvatarStyle.NoAvatar) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // 低饱和调色板按昵称 hash 取色，保证同一发送者在不同通知中保持一致。
        val softPalette = intArrayOf(
            0xFFEF9A9A.toInt(), 0xFFF48FB1.toInt(), 0xFFCE93D8.toInt(), 0xFFB39DDB.toInt(),
            0xFF9FA8DA.toInt(), 0xFF90CAF9.toInt(), 0xFF81D4FA.toInt(), 0xFF80DEEA.toInt(),
            0xFF80CBC4.toInt(), 0xFFA5D6A7.toInt(), 0xFFC5E1A5.toInt(), 0xFFE6EE9C.toInt(),
            0xFFFFF59D.toInt(), 0xFFFFE082.toInt(), 0xFFFFCC80.toInt(), 0xFFFFAB91.toInt()
        )
        val inkPalette = intArrayOf(
            0xFF29434E.toInt(), 0xFF37474F.toInt(), 0xFF3E4C59.toInt(), 0xFF455A64.toInt(),
            0xFF374151.toInt(), 0xFF3B4058.toInt(), 0xFF3D405B.toInt(), 0xFF334155.toInt()
        )
        val m3ePalette = intArrayOf(
            0xFFD7F0ED.toInt(), 0xFFEADFF2.toInt(), 0xFFFBE3D7.toInt(), 0xFFE5F1D8.toInt()
        )
        val auroraAccentPalette = intArrayOf(
            0xFF8FC8F7.toInt(), 0xFFB9DD8E.toInt(), 0xFFD08BDC.toInt(), 0xFFFFCA78.toInt(),
            0xFF83CEC7.toInt(), 0xFFE5AA86.toInt(), 0xFFA8C98D.toInt(), 0xFFB79BCE.toInt()
        )
        val index = Math.floorMod(name.hashCode(), softPalette.size)
        val color = softPalette[index]
        val bounds = RectF(6f, 6f, size - 6f, size - 6f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        var textColor = 0xFF37474F.toInt()
        when (style) {
            AvatarStyle.Soft -> {
                bgPaint.color = color
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
            }

            AvatarStyle.Ink -> {
                bgPaint.color = inkPalette[index % inkPalette.size]
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
                textColor = Color.WHITE
            }

            AvatarStyle.Aurora -> {
                bgPaint.shader = LinearGradient(
                    0f,
                    0f,
                    size.toFloat(),
                    size.toFloat(),
                    color,
                    auroraAccentPalette[index % auroraAccentPalette.size],
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
                bgPaint.shader = null
            }

            AvatarStyle.Tile -> {
                bgPaint.color = color
                canvas.drawRoundRect(bounds, 22f, 22f, bgPaint)
            }

            AvatarStyle.Outline -> {
                bgPaint.color = 0xFFF8FAFA.toInt()
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint)
                bgPaint.color = color
                bgPaint.style = Paint.Style.STROKE
                bgPaint.strokeWidth = 5f
                canvas.drawCircle(size / 2f, size / 2f, size / 2f - 3f, bgPaint)
                textColor = 0xFF2D858B.toInt()
                bgPaint.style = Paint.Style.FILL
            }

            AvatarStyle.M3e -> {
                bgPaint.color = m3ePalette[index % m3ePalette.size]
                val path = Path().apply {
                    addRoundRect(
                        bounds,
                        floatArrayOf(28f, 20f, 18f, 28f, 24f, 16f, 18f, 26f),
                        Path.Direction.CW
                    )
                }
                canvas.drawPath(path, bgPaint)
                textColor = 0xFF16494C.toInt()
            }

            AvatarStyle.NoAvatar -> error("NoAvatar does not render an initial avatar")
        }
        val initial = name.firstOrNull { !it.isWhitespace() }?.toString() ?: "?"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = textColor
            textSize = size * 0.5f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val baseline = size / 2f - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(initial, size / 2f, baseline, textPaint)
        return bmp
    }

    /**
     * 创建新样式的通知。
     *
     * @param tag       来源标记。
     * @param channel   通知渠道。
     * @param style     通知样式。
     * @param largeIcon 大图标。
     * @param original  原始通知。
     */
    private fun createNotification(
        context: Context,
        tag: Tag,
        channel: NotifyChannel,
        style: NotificationCompat.Style?,
        largeIcon: Bitmap?,
        original: Notification,
        subtext: String? = null,
        title: String? = null, text: String? = null, ticker: String? = null,
        customBigView: RemoteViews? = null, customContentView: RemoteViews? = null,
        shortcutInfo: ShortcutInfoCompat? = null,
        conversationKey: String? = null,
        unreadCount: Int = 0,
    ): Notification {
        val channelId = getChannelId(channel)

        // 不设置 accent color：三星横幅/部分 ROM 对带 color 的通知渲染异常（透明度/着色差异）

        @Suppress("DEPRECATION")
        val builder = NotificationCompat.Builder(context, channelId)
            .setAutoCancel(true)
            // 自绘内容自带时间，原生样式仍由系统显示时间。
            .setShowWhen(customContentView == null)
            // 消息历史的时间可能很早；通知发布时间沿用原通知，避免补发历史被系统拒收。
            .setWhen(original.`when`.takeIf { it > 0 } ?: System.currentTimeMillis())
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(original.visibility)
            .setPriority(Notification.PRIORITY_HIGH)
            .setLights(original.ledARGB, original.ledOnMS, original.ledOffMS)
            .setLargeIcon(largeIcon)
            .setNumber(unreadCount)
            .setChannelId(channelId)

        if (subtext != null)
            builder.setSubText(subtext)
        if (title != null)
            builder.setContentTitle(title)
        if (text != null)
            builder.setContentText(text)
        if (ticker != null)
            builder.setTicker(ticker)
        if (customBigView != null)
            builder.setCustomBigContentView(customBigView)
        if (customContentView != null)
            builder.setCustomContentView(customContentView)

        setIcon(builder, tag, channel == NotifyChannel.QZONE)

        return buildNotification(builder, shortcutInfo).apply {
            extras.putString(NOTIFICATION_EXTRA_TAG, tag.name)
            extras.putString(NOTIFICATION_EXTRA_CONVERSATION, conversationKey)
        }
    }

    protected open fun buildNotification(
        builder: NotificationCompat.Builder,
        shortcutInfo: ShortcutInfoCompat?
    ): Notification {
        return builder.build()
    }

    protected fun createQZoneNotification(
        context: Context, tag: Tag, conversation: Conversation,
        original: Notification
    ): Notification {
        val style = NotificationCompat.MessagingStyle(
            Person.Builder()
                .setName(context.getString(R.string.notify_qzone_title)).build()
        )
        conversation.messages.forEach { msg ->
            style.addMessage(msg)
        }
        val num = conversation.unreadCount
        val subtext =
            if (num > 1) context.getString(R.string.notify_subtext_qzone_num, num) else null
        Timber.tag(TAG).v("Create QZone notification for $num messages.")
        return createNotification(
            context, tag, NotifyChannel.QZONE, style,
            avatarManager.getAvatar(conversation.key), original, subtext,
            conversationKey = conversation.key,
            unreadCount = num,
        )
    }


    /**
     * 创建会话消息通知。
     *
     * @param tag      来源标记。
     * @param original 原始通知。
     */
    @SuppressLint("BinaryOperationInTimber")
    protected fun createConversationNotification(
        context: Context, tag: Tag, channel: NotifyChannel,
        conversation: Conversation, original: Notification
    ): Notification {
        val lastMsg = conversation.messages.lastOrNull()
        val isGroup = conversation.isGroup
        val num = conversation.unreadCount
        val conversationAvatar = avatarManager.getAvatar(conversation.key)
            ?: generateInitialAvatar(conversation.name,
                if (isGroup) groupAvatarStyle.groupAvatarStyle() else AvatarStyle.Soft)
        val style: NotificationCompat.Style
        var title: String? = null
        var contentText: String? = null
        var customBigView: RemoteViews? = null
        var customContentView: RemoteViews? = null
        val useCustomView = isGroup && groupNotificationStyle == GroupNotificationStyle.Custom
        if (useCustomView) {
            style = NotificationCompat.DecoratedCustomViewStyle()
            title = conversation.name
            contentText = lastMsg?.let { formatMessageLine(it, true) }
            customContentView = lastMsg?.let {
                buildGroupCollapsedView(context, conversation, it, conversationAvatar)
            }
            customBigView = buildGroupExpandedView(context, conversation)
        } else {
            // 群聊和私聊的布局、背景和头像位置由 SystemUI 绘制。
            val messagingStyle =
                NotificationCompat.MessagingStyle(
                    Person.Builder().setName(context.getString(R.string.notify_messaging_user)).build()
                ).setConversationTitle(if (isGroup) conversation.name else null)
                    .setGroupConversation(isGroup)
            val window = groupMessageWindow(conversation.messages, MAX_HISTORY_MESSAGES)
            window.visibleMessages.forEach { messagingStyle.addMessage(it) }
            style = messagingStyle
        }
        val subtext =
            if (!useCustomView && num > 1) context.getString(R.string.notify_subtext_message_num, num) else null
        Timber.tag(TAG).v("Create conversation notification for $num messages.")

        val shortcut = ShortcutInfoCompat.Builder(context, conversation.key)
            .setIsConversation()
            .setLongLived(true)
            .setPersons(conversation.messages.map { it.person }.toSet().toTypedArray())
            .setShortLabel(conversation.name)
            .setLongLabel(conversation.name)
            .setIcon(IconCompat.createWithBitmap(conversationAvatar))
            .setIntent(
                context.packageManager.getLaunchIntentForPackage(tag.pkg)
                    ?: Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                    }
            )
            .build()
        return createNotification(
            context, tag, channel, style,
            // 自绘展开在三星会为右侧大图标预留宽度；原生消息通知由系统安排头像。
            if (useCustomView) null else conversationAvatar,
            original, subtext,
            title = title, text = contentText,
            customBigView = customBigView,
            customContentView = customContentView,
            // 自绘保留标准通知容器；仅原生 MessagingStyle 启用系统会话布局。
            shortcutInfo = if (useCustomView) null else shortcut,
            conversationKey = conversation.key,
            unreadCount = num,
        )
    }

    private fun buildGroupCollapsedView(
        context: Context,
        conversation: Conversation,
        latestMessage: Message,
        avatar: Bitmap,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.notification_group_collapsed).apply {
        setTextViewText(R.id.collapsed_title, conversation.name)
        setTextViewText(R.id.collapsed_text, formatMessageLine(latestMessage, true))
        setImageViewBitmap(R.id.collapsed_group_avatar, avatar)
        bindGroupMetadata(context, conversation, latestMessage.time)
    }

    private fun RemoteViews.bindGroupMetadata(context: Context, conversation: Conversation, time: Long) {
        setTextViewText(R.id.group_time, android.text.format.DateFormat.getTimeFormat(context).format(Date(time)))
        val count = conversation.unreadCount
        val beforeTime = groupUnreadPosition == GroupUnreadPosition.BeforeTime
        setViewVisibility(R.id.group_count_before_time, if (count > 1 && beforeTime) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.group_count_after_time, if (count > 1 && !beforeTime) View.VISIBLE else View.GONE)
        for (viewId in intArrayOf(R.id.group_count_before_time, R.id.group_count_after_time)) {
            setTextViewText(viewId, if (count > 999) "999+" else count.toString())
            setContentDescription(viewId, context.getString(R.string.notify_subtext_message_num, count))
        }
    }



    /** 使用原生通知的文字样式和发送者分组，按可用高度保留最新消息。 */
    private fun buildGroupExpandedView(
        context: Context,
        conversation: Conversation
    ): RemoteViews {
        val metrics = context.resources.displayMetrics
        fun dp(value: Int) = (value * metrics.density).roundToInt()
        // 标准通知内容区两侧的图标、边距占位；宽屏取较窄的测量宽度，避免低估换行。
        val width = (metrics.widthPixels - dp(104)).coerceIn(dp(80), dp(360))
        // 部分系统仅给自绘展开内容 252dp，先测量以免最下面的新消息被截掉。
        val maxHeight = dp(252)
        val groupSpacing = if (android.os.Build.VERSION.SDK_INT >= 36) 14 else 6
        var messages = groupMessageWindow(conversation.messages, 6).visibleMessages
        while (true) {
            val rv = RemoteViews(context.packageName, R.layout.notification_group_expanded)
            rv.setTextViewText(R.id.row_title, conversation.name)
            conversation.messages.lastOrNull()?.let { rv.bindGroupMetadata(context, conversation, it.time) }
            rv.removeAllViews(R.id.row_messages)
            var previousSender: CharSequence? = null
            messages.forEachIndexed { index, message ->
                val sender = formatDisplayName(message, true)
                val startsGroup = sender != previousSender
                val row = RemoteViews(context.packageName, R.layout.notification_group_message)
                row.setTextViewText(R.id.row_sender, sender)
                row.setTextViewText(R.id.row_text, message.content)
                row.setViewVisibility(R.id.row_sender, if (startsGroup) View.VISIBLE else View.GONE)
                row.setViewPadding(R.id.row_message, 0,
                    dp(if (index == 0) 0 else if (startsGroup) groupSpacing else 2), 0, 0)
                rv.addView(R.id.row_messages, row)
                previousSender = sender
            }
            val view = rv.apply(context, null)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            if (view.measuredHeight <= maxHeight || messages.size == 1) return rv
            messages = messages.drop(1)
        }
    }

    /**
     * 格式化消息发送者昵称（含昵称格式化与特别关心前缀）。
     */
    private fun formatDisplayName(message: Message, isGroup: Boolean): CharSequence {
        var name = message.person.name!!
        name = formatNicknameIfNeeded(name)
        if (message.special && showSpecialPrefix) {
            name = (if (isGroup) ctx.getString(R.string.special_group_prefix)
            else ctx.getString(R.string.special_prefix)) + name
        }
        return name
    }

    /**
     * 将消息格式化为「昵称:内容」单行文本（含昵称格式化与特别关心前缀）。
     */
    private fun formatMessageLine(message: Message, isGroup: Boolean): String {
        return "${formatDisplayName(message, isGroup)}:${message.content}"
    }

    private fun NotificationCompat.MessagingStyle.addMessage(message: Message) {
        var name = message.person.name!!

        name = formatNicknameIfNeeded(name)

        if (message.special && showSpecialPrefix) {
            // 添加特别关心或关注前缀
            name = if (isGroupConversation)
                ctx.getString(R.string.special_group_prefix) + name
            else
                ctx.getString(R.string.special_prefix) + name
        }

        val person = if (name == message.person.name) {
            message.person
        } else {
            message.person.clone(name)
        }
        addMessage(message.content, message.time, person)
    }

    private fun formatNicknameIfNeeded(name: CharSequence): CharSequence {
        if (!formatNickname) {
            return name
        }
        val newName = nicknameFormat.replace("\$n", name.toString())
        if (newName == nicknameFormat) {
            Timber.tag(TAG).e("Invalid nickname format, reset it. format=$nicknameFormat")
            runBlocking {
                ctx.dataStore.edit {
                    it[PREFERENCE_NICKNAME_FORMAT] = PREFERENCE_NICKNAME_FORMAT_DEFAULT
                }
            }
            return name
        }
        return newName
    }

    private fun Person.clone(newName: CharSequence? = null): Person {
        return Person.Builder()
            .setBot(this.isBot)
            .setIcon(this.icon)
            .setImportant(this.isImportant)
            .setKey(this.key)
            .setName(newName ?: this.name)
            .setUri(this.uri)
            .build()
    }

    private fun setIcon(
        builder: NotificationCompat.Builder,
        tag: Tag,
        isQzone: Boolean
    ) {
        if (isQzone) {
            builder.setSmallIcon(R.drawable.ic_notify_qzone)
            return
        }
        when (iconStyle) {
            IconStyle.Auto -> when (tag) {
                Tag.QQ -> R.drawable.ic_notify_qq
                Tag.TIM -> R.drawable.ic_notify_tim
                else -> R.drawable.ic_notify_qq
            }

            IconStyle.QQ -> R.drawable.ic_notify_qq
            IconStyle.TIM -> R.drawable.ic_notify_tim
            IconStyle.QQFilled -> R.drawable.ic_notify_qq_filled
        }.let { iconRes -> builder.setSmallIcon(iconRes) }
    }


    /**
     * 获取历史消息。
     */
    protected fun getHistoryMessage(tag: Tag): ArrayList<Conversation> {
        return when (tag) {
            Tag.TIM -> timHistory
            Tag.QQ -> qqHistory
            else -> throw RuntimeException("Unknown tag: $tag.")
        }
    }

    private fun groupMessageAvatar(name: CharSequence, original: Bitmap? = null): Bitmap? =
        if (groupAvatarStyle == AvatarStyle.NoAvatar) null
        else original ?: generateInitialAvatar(name, groupAvatarStyle)

    /** 同一联系人可使用不同的原始通知 ID，接管时按来源、用户和会话标识合并。 */
    private fun addMessage(
        tag: Tag,
        kind: ConversationKind,
        sbn: StatusBarNotification,
        name: String,
        content: String,
        group: String?,
        special: Boolean,
        unreadCount: Int? = null,
        messages: List<NotificationMessage> = emptyList(),
    ): Conversation {
        val original = sbn.notification
        @Suppress("DEPRECATION")
        val userId = sbn.userId
        val key = conversationNotificationTag(tag, userId, kind, group ?: name, original.shortcutId)
        val history = getHistoryMessage(tag)
        val conversation = history.firstOrNull { it.key == key }
            ?: Conversation(kind, key, group ?: name, original.contentIntent, original.deleteIntent)
                .also { history.add(it) }
        conversation.name = group ?: name
        conversation.contentIntent = original.contentIntent
        conversation.deleteIntent = original.deleteIntent

        val notificationAvatar = if (kind == ConversationKind.PRIVATE) {
            messages.lastOrNull()?.let { getMessageIcon(it) } ?: getNotifyLargeIcon(ctx, original)
        } else getNotifyLargeIcon(ctx, original)
        notificationAvatar?.also { avatarManager.saveAvatar(key, it, force = kind == ConversationKind.GROUP) }
        val conversationAvatar = notificationAvatar ?: avatarManager.getAvatar(key, conversation.name)

        val incoming = if (messages.isEmpty()) {
            listOf(Message(
                name,
                if (kind == ConversationKind.GROUP) groupMessageAvatar(name)
                else conversationAvatar ?: if (kind == ConversationKind.PRIVATE)
                    generateInitialAvatar(name) else null,
                content, special, sbn.postTime,
            ))
        } else messages.map { message ->
            val sender = message.sender.removePrefix("[特别关心]")
            Message(
                sender,
                if (kind == ConversationKind.GROUP) groupMessageAvatar(sender, getMessageIcon(message))
                else getMessageIcon(message) ?: conversationAvatar ?: generateInitialAvatar(sender),
                message.text,
                if (kind == ConversationKind.GROUP) message.sender.startsWith("[特别关心]") ||
                    (message === messages.last() && special) else special,
                message.time,
            )
        }
        val merged = mergeMessageHistory(
            conversation.messages, incoming, unreadCount,
            previousUnreadCount = conversation.unreadCount,
            hasStableMessageTimes = messages.isNotEmpty(),
            sameContent = { old, new -> old.name == new.name && old.content == new.content },
            sameMessage = { old, new -> old.name == new.name && old.content == new.content && old.time == new.time },
        )
        conversation.messages.clear()
        conversation.messages.addAll(merged)
        conversation.unreadCount = unreadCount?.takeIf { it > 0 } ?: merged.size
        return conversation
    }

    protected data class Conversation(
        val kind: ConversationKind,
        val key: String,
        var name: String,
        var contentIntent: PendingIntent?,
        var deleteIntent: PendingIntent?,
    ) {
        val isGroup: Boolean get() = kind == ConversationKind.GROUP
        val messages = ArrayList<Message>()
        var unreadCount = 0
    }

    /**
     * @param name 发送者昵称。
     * @param icon 头像。
     * @param content 消息内容。
     * @param special 是否来自特别关心或特别关注。仅在聊天消息中有效。
     */
    protected data class Message(
        val name: String,
        val icon: Bitmap?,
        val content: String,
        val special: Boolean,
        val time: Long,
    ) {
        val person: Person = Person.Builder()
            .setIcon(icon?.let { IconCompat.createWithBitmap(it) })
            .setName(name)
            .setKey(name)
            .build()
    }
}
