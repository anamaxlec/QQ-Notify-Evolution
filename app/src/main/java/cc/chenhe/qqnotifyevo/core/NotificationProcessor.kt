package cc.chenhe.qqnotifyevo.core

import android.annotation.SuppressLint
import android.app.Notification
import android.view.View
import android.widget.RemoteViews
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.service.notification.StatusBarNotification
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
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

abstract class NotificationProcessor(context: Context, scope: CoroutineScope) {

    companion object {
        private const val TAG = "NotificationProcessor"

        /**
         * 用于在优化后的通知中保留原始来源标记。通过 [Notification.extras] 提取。
         *
         * 值为 [String] 类型，关联于 [Tag].
         */
        const val NOTIFICATION_EXTRA_TAG = "qqevo.tag"

        private const val CONVERSATION_NAME_QZONE = "QZone"
        private const val CONVERSATION_NAME_QZONE_SPECIAL = "QZoneSpecial" // 特别关心空间动态推送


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
    private var nicknameFormat: String = PREFERENCE_NICKNAME_FORMAT_DEFAULT
    private var formatNickname: Boolean = PREFERENCE_FORMAT_NICKNAME_DEFAULT
    private var groupAvatarStyle: AvatarStyle = PREFERENCE_GROUP_AVATAR_STYLE_DEFAULT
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
                iconStyle = IconStyle.fromValue(pref[PREFERENCE_ICON])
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
            it.name == qzoneSpecialTitle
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
        val tag = getTagFromPackageName(packageName)
        if (tag == Tag.UNKNOWN) {
            return null
        }

        return when (val r = resolver.resolveNotification(packageName, tag, sbn)) {
            is QQNotification.BindingAccountMessage -> {
                val conversation = addMessage(
                    tag = r.tag,
                    name = context.getString(R.string.notify_binding_msg_title, r.sender),
                    content = r.message,
                    group = null,
                    icon = getNotifyLargeIcon(context, original),
                    contentIntent = original.contentIntent,
                    deleteIntent = original.deleteIntent,
                    special = false,
                )
                deleteOldMessage(conversation, r.num)
                Timber.tag(TAG).d("[Binding] Sender: ${r.sender}; Text: ${r.message}")
                val channel = NotifyChannel.FRIEND
                renewConversionNotification(context, r.tag, channel, conversation, sbn, original)
            }

            is QQNotification.GroupMessage -> {
                getNotifyAvatar(context, original)?.also {
                    // 群头像保留原始透明区域；不能复用用于三星横幅的白底大图标。
                    // 多条新消息时原始通知仍携带群头像，必须同步保存给 shortcut 使用。
                    avatarManager.saveAvatar(r.groupName.hashCode(), it, force = true)
                }
                val conversation = addMessage(
                    tag = r.tag,
                    name = r.nickname,
                    content = r.message,
                    group = r.groupName,
                    // 消息行头像：按设置生成首字头像；纯文字样式不附带头像。
                    icon = if (groupAvatarStyle == AvatarStyle.NoAvatar) {
                        null
                    } else {
                        generateInitialAvatar(r.nickname, groupAvatarStyle)
                    },
                    contentIntent = original.contentIntent,
                    deleteIntent = original.deleteIntent,
                    special = r.special,
                )
                if (r.num > 1) {
                    deleteOldMessage(conversation, r.num)
                }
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
                if (r.num == 1) {
                    // 单个消息
                    getNotifyLargeIcon(context, original)?.also {
                        avatarManager.saveAvatar(r.nickname.hashCode(), it)
                    }
                }
                val conversation = addMessage(
                    tag = r.tag,
                    name = r.nickname,
                    content = r.message,
                    group = null,
                    // 消息行头像：优先使用 QQ 提供的发送者头像，无则生成彩色首字头像
                    icon = avatarManager.getAvatar(r.nickname.hashCode())
                        ?: generateInitialAvatar(r.nickname),
                    contentIntent = original.contentIntent,
                    deleteIntent = original.deleteIntent,
                    special = r.special,
                )
                if (r.num > 1) {
                    deleteOldMessage(conversation, r.num)
                }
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
                getNotifyLargeIcon(context, original)?.also {
                    avatarManager.saveAvatar(CONVERSATION_NAME_QZONE.hashCode(), it)
                }
                val conversation = addMessage(
                    tag = r.tag,
                    name = context.getString(R.string.notify_qzone_title),
                    content = r.content,
                    group = null,
                    icon = avatarManager.getAvatar(CONVERSATION_NAME_QZONE.hashCode()),
                    contentIntent = original.contentIntent,
                    deleteIntent = original.deleteIntent,
                    special = false
                )
                deleteOldMessage(conversation, r.num)
                Timber.tag(TAG).d("[QZone] content: ${r.content}")
                renewQzoneNotification(context, r.tag, conversation, sbn, original)
            }

            is QQNotification.QZoneSpecialPost -> {
                getNotifyLargeIcon(context, original)?.also {
                    avatarManager.saveAvatar(CONVERSATION_NAME_QZONE_SPECIAL.hashCode(), it)
                }
                val conversation = addMessage(
                    tag = r.tag,
                    name = qzoneSpecialTitle,
                    content = r.content,
                    group = null,
                    icon = avatarManager.getAvatar(CONVERSATION_NAME_QZONE_SPECIAL.hashCode()),
                    contentIntent = original.contentIntent,
                    deleteIntent = original.deleteIntent,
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


    fun onNotificationRemoved(sbn: StatusBarNotification, reason: Int) {
        val tag =
            Tag.valueOf(sbn.notification.extras.getString(NOTIFICATION_EXTRA_TAG, Tag.UNKNOWN.name))
        if (tag == Tag.UNKNOWN) return
        val title = sbn.notification.extras.getString(Notification.EXTRA_TITLE)
        Timber.tag(TAG).v("onNotificationRemoved: Tag=$tag, Reason=$reason, Title=$title")
        if (title == qzoneSpecialTitle) {
            // 清除 QQ 空间特别关心动态推送历史记录
            clearQzoneSpecialHistory(tag)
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

    /**
     * 获取通知的大图标，并将透明区域填充为不透明背景。
     * QQ 的头像是圆形透明 PNG，直接使用会导致三星等 ROM 的通知卡片呈半透明效果。
     */
    private fun getNotifyLargeIcon(context: Context, notification: Notification): Bitmap? {
        val bmp = getNotifyAvatar(context, notification) ?: return null
        // 若图片带透明通道，填充白色背景转为不透明
        if (bmp.hasAlpha()) {
            val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bmp, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
            return out
        }
        return bmp
    }

    /** 获取 QQ 提供的原始头像，供自定义 RemoteViews 使用。 */
    private fun getNotifyAvatar(context: Context, notification: Notification): Bitmap? {
        return notification.getLargeIcon()?.loadDrawable(context)?.toBitmap()
    }

    /**
     * 生成消息列表首字头像。形状、对比度和配色由设置决定，所有样式都保持同一首字规则。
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
        title: String? = null, text: CharSequence? = null, ticker: String? = null,
        customContentView: RemoteViews? = null,
        customBigView: RemoteViews? = null,
        shortcutInfo: ShortcutInfoCompat? = null,
        whenMillis: Long? = null
    ): Notification {
        val channelId = getChannelId(channel)

        // 不设置 accent color：三星横幅/部分 ROM 对带 color 的通知渲染异常（透明度/着色差异）

        @Suppress("DEPRECATION")
        val builder = NotificationCompat.Builder(context, channelId)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setWhen(whenMillis ?: System.currentTimeMillis())
            .setStyle(style)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_HIGH)
            .setLights(original.ledARGB, original.ledOnMS, original.ledOffMS)
            .setLargeIcon(largeIcon)
            .setChannelId(channelId)

        if (subtext != null)
            builder.setSubText(subtext)
        if (title != null)
            builder.setContentTitle(title)
        if (text != null)
            builder.setContentText(text)
        if (ticker != null)
            builder.setTicker(ticker)
        if (customContentView != null)
            builder.setCustomContentView(customContentView)
        if (customBigView != null)
            builder.setCustomBigContentView(customBigView)

        setIcon(builder, tag, channel == NotifyChannel.QZONE)

        return buildNotification(builder, shortcutInfo).apply {
            extras.putString(NOTIFICATION_EXTRA_TAG, tag.name)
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
        val num = conversation.messages.size
        val subtext =
            if (num > 1) context.getString(R.string.notify_subtext_qzone_num, num) else null
        Timber.tag(TAG).v("Create QZone notification for $num messages.")
        return createNotification(
            context, tag, NotifyChannel.QZONE, style,
            avatarManager.getAvatar(CONVERSATION_NAME_QZONE.hashCode()), original, subtext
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
        val isGroup = conversation.isGroup
        val groupWindow = if (isGroup) {
            groupMessageWindow(conversation.messages, MAX_GROUP_EXPANDED_MESSAGES)
        } else {
            null
        }
        // 收起态和展开态共用同一个窗口，保证收起看到的最新消息仍对应展开列表末行。
        val lastMsg = groupWindow?.latestMessage ?: conversation.messages.lastOrNull()
        val style: NotificationCompat.Style
        var title: String? = null
        var contentText: CharSequence? = null
        var customCollapsedView: RemoteViews? = null
        var customBigView: RemoteViews? = null
        if (isGroup) {
            // 收起态使用原生同款字号和字段；不能传 largeIcon，否则展开态正文会被 SystemUI 限宽。
            style = NotificationCompat.DecoratedCustomViewStyle()
            title = conversation.name
            contentText = lastMsg?.let { formatMessageLine(it, true) }
            customCollapsedView = lastMsg?.let {
                buildGroupCollapsedView(context, conversation, it)
            }
            customBigView = groupWindow?.let {
                buildGroupExpandedView(context, conversation, it)
            }
        } else {
            // 私聊：MessagingStyle（发送者头像由 QQ 提供，手机端/手环均正常）
            val messagingStyle =
                NotificationCompat.MessagingStyle(Person.Builder().setName(conversation.name).build())
            conversation.messages.forEach { messagingStyle.addMessage(it) }
            style = messagingStyle
        }
        val num = conversation.messages.size
        val subtext =
            if (num > 1) context.getString(R.string.notify_subtext_message_num, num) else null
        Timber.tag(TAG).v("Create conversation notification for $num messages.")

        val shortcut = ShortcutInfoCompat.Builder(context, conversation.name)
            .setIsConversation()
            .setLongLived(true)
            .setPersons(conversation.messages.map { it.person }.toSet().toTypedArray())
            .setShortLabel(conversation.name)
            .setLongLabel(conversation.name)
            .setIcon(
                conversationAvatar(conversation)?.let { IconCompat.createWithBitmap(it) }
            )
            .setIntent(
                context.packageManager.getLaunchIntentForPackage(tag.pkg)
                    ?: Intent(context, MainActivity::class.java).apply {
                        action = Intent.ACTION_MAIN
                    }
            )
            .build()
        runCatching {
            ShortcutManagerCompat.pushDynamicShortcut(context, shortcut)
        }.onFailure {
            Timber.tag(TAG).w(it, "Failed to publish conversation shortcut: ${conversation.name}")
        }
        return createNotification(
            context, tag, channel, style,
            // 群头像由收起/展开的自定义视图各自绘制，避免 largeIcon 让展开正文变窄。
            largeIcon = if (isGroup) null else avatarManager.getAvatar(conversation.name.hashCode()),
            original = original,
            subtext = subtext,
            title = title, text = contentText,
            customContentView = customCollapsedView,
            customBigView = customBigView,
            shortcutInfo = shortcut,
            whenMillis = lastMsg?.time
        )
    }



    /** 构建收起态兼容视图：沿用 SystemUI 原生字号，同时保留群头像。 */
    private fun buildGroupCollapsedView(
        context: Context,
        conversation: Conversation,
        latestMessage: Message
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.notification_group_collapsed)
        rv.setTextViewText(R.id.collapsed_title, conversation.name)
        rv.setTextViewText(
            R.id.collapsed_text,
            formatMessageLine(latestMessage, true)
        )
        if (conversation.messages.size > 1) {
            rv.setTextViewText(
                R.id.collapsed_count,
                conversation.messages.size.toString()
            )
            rv.setViewVisibility(R.id.collapsed_count, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.collapsed_count, View.GONE)
        }
        val receivedTime = DateFormat.getTimeFormat(context)
            .format(Date(latestMessage.time))
        rv.setTextViewText(
            R.id.collapsed_time,
            receivedTime
        )
        rv.setImageViewBitmap(
            R.id.collapsed_group_avatar,
            conversationAvatar(conversation)
        )
        return rv
    }


    /**
     * 构建群聊展开视图：群名 + 最近消息列表。
     * 按正常聊天顺序排列消息，最新消息在底部；同一发送者的连续消息隐藏重复昵称。
     */
    private fun buildGroupExpandedView(
        context: Context,
        conversation: Conversation,
        window: GroupMessageWindow<Message>
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.notification_group_expanded)
        rv.setTextViewText(R.id.row_title, conversation.name)
        // 无成员头像模式仍保留群头像；没有真实缓存时用可渲染的样式兜底。
        rv.setImageViewBitmap(
            R.id.group_avatar,
            conversationAvatar(conversation)
        )
        rv.setViewVisibility(R.id.group_avatar, View.VISIBLE)
        val senderIds = intArrayOf(
            R.id.row_sender_1, R.id.row_sender_2, R.id.row_sender_3,
            R.id.row_sender_4
        )
        val textIds = intArrayOf(
            R.id.row_text_1, R.id.row_text_2, R.id.row_text_3,
            R.id.row_text_4
        )
        val avatarIds = intArrayOf(
            R.id.row_avatar_1, R.id.row_avatar_2, R.id.row_avatar_3,
            R.id.row_avatar_4
        )
        val rowIds = intArrayOf(
            R.id.row_1, R.id.row_2, R.id.row_3, R.id.row_4
        )
        var lastSender: CharSequence? = null
        for (i in senderIds.indices) {
            if (i < window.visibleMessages.size) {
                val m = window.visibleMessages[i]
                val sender = formatDisplayName(m, true)
                rv.setViewVisibility(rowIds[i], View.VISIBLE)
                rv.setViewVisibility(avatarIds[i], View.GONE)
                rv.setTextViewText(textIds[i], m.content)
                rv.setTextViewText(senderIds[i], sender)
                val rowTopPaddingDp = when {
                    i == 0 -> 2
                    sender == lastSender -> 2
                    else -> 4
                }
                val rowTopPadding = dpToPx(context, rowTopPaddingDp)
                // 首行与右上角群头像共享垂直区域，预留头像宽度和间隔，避免长文本被覆盖。
                val rowEndPadding = if (i == 0) dpToPx(context, 48) else 0
                rv.setViewPadding(rowIds[i], 0, rowTopPadding, rowEndPadding, 0)
                if (sender == lastSender) {
                    // 每条消息是竖排布局，INVISIBLE 会保留昵称行高度并制造大段空白。
                    rv.setViewVisibility(senderIds[i], View.GONE)
                } else {
                    rv.setViewVisibility(senderIds[i], View.VISIBLE)
                }
                lastSender = sender
            } else {
                rv.setViewVisibility(rowIds[i], View.GONE)
            }
        }
        if (window.omittedCount > 0) {
            rv.setTextViewText(
                R.id.row_overflow,
                context.getString(R.string.notify_group_history_more, window.omittedCount)
            )
            rv.setViewVisibility(R.id.row_overflow, View.VISIBLE)
        } else {
            rv.setViewVisibility(R.id.row_overflow, View.GONE)
        }
        rv.setViewPadding(R.id.row_overflow, 0, 0, 0, 0)
        return rv
    }

    private fun dpToPx(context: Context, dp: Int): Int {
        return (dp * context.resources.displayMetrics.density + 0.5f).toInt()
    }

    private fun conversationAvatar(conversation: Conversation): Bitmap? {
        return avatarManager.getAvatar(conversation.name.hashCode())
            ?: if (conversation.isGroup) {
                generateInitialAvatar(conversation.name, groupAvatarStyle.groupAvatarStyle())
            } else {
                null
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

    /** 将消息格式化为「昵称: 内容」单行文本，折叠态不额外加粗发送者。 */
    private fun formatMessageLine(message: Message, isGroup: Boolean): CharSequence {
        val sender = formatDisplayName(message, isGroup).toString()
        return "$sender: ${message.content}"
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

    /**
     * 加入历史消息记录。
     *
     * @param name 发送者昵称。
     * @param content 消息内容。
     * @param group 群组名。`null` 表示非群组消息。
     * @param special 是否来自特别关心或特别关注。
     */
    private fun addMessage(
        tag: Tag, name: String, content: String, group: String?, icon: Bitmap?,
        contentIntent: PendingIntent, deleteIntent: PendingIntent, special: Boolean
    ): Conversation {
        var conversation: Conversation? = null
        // 以会话名为标准寻找已存在的会话
        for (item in getHistoryMessage(tag)) {
            if (group != null) {
                if (item.isGroup && item.name == group) {
                    conversation = item
                    break
                }
            } else {
                if (!item.isGroup && item.name == name) {
                    conversation = item
                    break
                }
            }
        }
        if (conversation == null) {
            // 创建新会话
            conversation = Conversation(group != null, group ?: name, contentIntent, deleteIntent)
            getHistoryMessage(tag).add(conversation)
        }
        conversation.messages.add(Message(name, icon, content, special))
        return conversation
    }

    /**
     * 删除旧的消息，直到剩余消息个数 <= [maxMessageNum].
     *
     * @param conversation 要清理消息的会话。
     * @param maxMessageNum 最多允许的消息个数，若小于1则忽略。
     */
    private fun deleteOldMessage(conversation: Conversation, maxMessageNum: Int) {
        if (maxMessageNum < 1)
            return
        if (conversation.messages.size <= maxMessageNum)
            return
        Timber.tag(TAG)
            .d("Delete old messages. conversation: ${conversation.name}, max: $maxMessageNum")
        while (conversation.messages.size > maxMessageNum) {
            conversation.messages.removeAt(0)
        }
    }

    protected data class Conversation(
        val isGroup: Boolean,
        val name: String,
        var contentIntent: PendingIntent,
        var deleteIntent: PendingIntent
    ) {
        val messages = ArrayList<Message>()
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
        val special: Boolean
    ) {
        val person: Person = Person.Builder()
            .setIcon(icon?.let { IconCompat.createWithBitmap(it) })
            .setName(name)
            .build()
        val time = System.currentTimeMillis()
    }
}
