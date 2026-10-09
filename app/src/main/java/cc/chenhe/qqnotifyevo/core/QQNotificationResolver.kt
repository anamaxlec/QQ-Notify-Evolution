package cc.chenhe.qqnotifyevo.core

import cc.chenhe.qqnotifyevo.utils.Tag
import java.util.regex.Pattern

/**
 * For com.tencent.mobileqq 9.3.30 (NT 架构, 2026-08 实测)
 *
 * 实测确认（模拟器 adb dumpsys --noredact）：
 * - 单条私聊: title=昵称 / ticker=`昵称: 内容` / text=内容 —— 与旧版相同
 * - 同人多条: title=`昵称(N条新消息)` / ticker=`昵称(N条新消息): 内容` —— 与旧版相同
 * - 群聊: title=群名 / ticker=`群名: [特别关心]昵称: 内容` —— 与旧版相同
 * - 多联系人消息: QQ 9.3.30 不再合并为一条（每会话独立通知），合并分支仅作兕底
 * - 通知分组: QQ 使用系统 AUTOGROUP_SUMMARY (g:Aggregate_AlertingSection)，模块取消原始通知后组摘要自动消失
 * - largeIcon: QQ NT 直接提供发送者头像 BITMAP（模块 AvatarManager 直接复用）
 */
class QQNotificationResolver : NotificationResolver {
    companion object {
        // Q空间动态
        // --------------- 说说评论/点赞
        // title: QQ空间动态(共1条未读)
        // ticker: XXX评论了你 | XXX赞了你的说说
        // content: XXX评论了你 | XXX赞了你的说说

        // --------------- 特别关心动态通知
        // title: QQ空间动态
        // ticker: 【特别关心】昵称：动态内容
        // content: 【特别关心】昵称：动态内容

        // 注意：与我相关动态、特别关心动态是两个独立的通知，不会互相覆盖。

        /**
         * 匹配 QQ 空间 Title.
         *
         * Group: 1新消息数目
         */
        private val qzoneTitlePattern: Pattern =
            Pattern.compile("^QQ空间动态(?:\\(共(\\d+)条未读\\))?$")


        // 隐藏消息详情
        // title: QQ
        // ticker: QQ: 你收到了x条新消息
        // text: 你收到了x条新消息

        /**
         * 匹配隐藏通知详情时的 Ticker.
         *
         * Group: 1新消息数目
         */
        private val hideMsgPattern: Pattern = Pattern.compile("^(?:QQ[:：]\\s*)?你收到了(\\d+)条新消息$")

        // 群聊消息
        // ------------- 单个消息
        // title: 群名
        // ticker: 群名: [特别关心]昵称: 消息内容
        // text: [特别关心]昵称: 消息内容
        // ------------- 多个消息
        // title: 群名(x条新消息)
        // ticker: 群名(x条新消息): [特别关心]昵称: 消息内容
        // text: [特别关心]昵称: 消息内容
        // QQHD v5.8.8.3445 中群里特别关心前缀为 特别关注。

        /**
         * 匹配群聊消息 Content.
         *
         * QQHD v5.8.8.3445 中群里特别关心前缀为 特别关注。
         */
        private val groupMsgContentPattern =
            """^(?<sp>\[特别关心])?(?<name>.+?)(?::\s+|：\s*)(?<msg>[\s\S]+)$""".toRegex()

        // 私聊消息
        // title: [特别关心]昵称 | [特别关心]昵称(x条新消息)
        // ticker: [特别关心]昵称: 消息内容 | [特别关心]昵称(x条新消息): 消息内容
        // text: 消息内容

        /**
         * 匹配私聊消息 Ticker.
         *
         * Group: nickname-昵称, num-消息个数, msg-消息内容
         */
        private val msgPattern =
            """^(?<sp>\[特别关心])?(?<nickname>.+?)(\((?<num>\d+)条新消息\))?: (?<msg>[\s\S]+)$""".toRegex()

        private val chatTitlePattern =
            """^(?<sp>\[特别关心])?(?<name>.+?)(?:\s*[（(](?<num>\d+)条新消息[）)])?$""".toRegex()

        // 关联QQ消息
        // title:
        //      - 只有一条消息: 关联QQ号
        //      - 一人发来多条消息: 关联QQ号 ({x}条新消息)
        //      - 多人发来消息: QQ
        // ticker:  关联QQ号-{发送者昵称}:{消息内容}
        // content:
        //      - 一人发来消息: {发送者昵称}:{消息内容}
        //      - 多人发来消息: 有 {x} 个联系人给你发过来{y}条新消息

        /**
         * 匹配关联 QQ 消息 ticker.
         *
         * Group: 1发送者昵称, 2消息内容
         */
        private val bindingQQMsgTickerPattern: Pattern =
            Pattern.compile("^关联QQ号-(.+?):([\\s\\S]+)$")

        /**
         * 匹配关联 QQ 消息 content. 用于提取未读消息个数。
         *
         * Group: 1未读消息个数
         */
        private val bindingQQMsgContextPattern: Pattern =
            Pattern.compile("^有 \\d+ 个联系人给你发过来(\\d+)条新消息$")

        /**
         * 匹配关联 QQ 消息 title. 用于提取未读消息个数。
         *
         * Group: 1未读消息个数
         */
        private val bindingQQMsgTitlePattern: Pattern =
            Pattern.compile("^关联QQ号 \\((\\d+)条新消息\\)$")
    }

    override fun resolveNotification(
        tag: Tag,
        title: String?,
        content: String?,
        ticker: String?
    ): QQNotification? {
        if (title.isNullOrEmpty() || content.isNullOrEmpty()) {
            return null
        }
        if (title == "QQ" && (isHidden(ticker) || isHidden(content))) {
            return QQNotification.HiddenMessage(tag)
        }
        tryResolveQZone(tag, title, content, ticker)?.also { return it }

        if (ticker != null) {
            // 关联账号的 ticker 同样含有冒号，必须先于普通聊天匹配。
            tryResolveBindingMsg(tag, title, content, ticker)?.also { return it }
            tryResolveGroupMsg(tag, title, content, ticker)?.also { return it }
        }
        tryResolvePrivateMsg(tag, title, content, ticker)?.also { return it }

        return null
    }

    private fun isHidden(ticker: String?): Boolean {
        return ticker != null && hideMsgPattern.matcher(ticker).matches()
    }

    private fun tryResolveQZone(
        tag: Tag,
        title: String,
        content: String,
        ticker: String?
    ): QQNotification? {
        if (!isQZone(title)) {
            return null
        }
        if ((ticker ?: content).startsWith("【特别关心】")) {
            // 特别关心动态推送
            return QQNotification.QZoneSpecialPost(tag, content)
        }
        val num = matchQZoneNum(title)
        if (num != null) {
            // 普通空间通知
            return QQNotification.QZoneMessage(tag, content, num)
        }
        return null
    }

    private fun isQZone(title: String?): Boolean {
        return title?.let { qzoneTitlePattern.matcher(it).matches() } ?: false
    }

    /**
     * 提取空间未读消息个数。
     *
     * @return 动态未读消息个数。提取失败返回 `null`。
     */
    private fun matchQZoneNum(title: String): Int? {
        val matcher = qzoneTitlePattern.matcher(title)
        if (matcher.matches()) {
            return matcher.group(1)?.toIntOrNull()
        }
        return null
    }

    private fun tryResolveGroupMsg(tag: Tag, title: String, content: String, ticker: String): QQNotification? {
        if (content.isEmpty() || ticker.isEmpty()) {
            return null
        }
        val titleGroups = chatTitlePattern.matchEntire(title)?.groups ?: return null
        val groupName = titleGroups["name"]?.value ?: return null
        // 用完整标题切掉 ticker 头部，避免带冒号的群名和临时私聊被拆成不同会话。
        val tickerContent = listOf(title, groupName).firstNotNullOfOrNull { header ->
            if (!ticker.startsWith(header)) return@firstNotNullOfOrNull null
            val rest = ticker.removePrefix(header)
            if (rest.firstOrNull() == ':' || rest.firstOrNull() == '：') {
                rest.drop(1).trimStart()
            } else null
        } ?: return null
        val tickerGroups = groupMsgContentPattern.matchEntire(tickerContent)?.groups ?: return null
        val contentGroups =
            groupMsgContentPattern.matchEntire(content)?.groups ?: return null
        val name = contentGroups["name"]?.value ?: return null
        if (tickerGroups["name"]?.value != name) return null
        val num = titleGroups["num"]?.value?.toIntOrNull()
        val text = contentGroups["msg"]?.value ?: return null
        val special = contentGroups["sp"]?.value != null

        return QQNotification.GroupMessage(
            tag = tag,
            groupName = groupName,
            nickname = name,
            message = text,
            special = special,
            num = num ?: 1,
            unreadCount = num,
        )
    }

    private fun tryResolvePrivateMsg(tag: Tag, title: String, content: String, ticker: String?): QQNotification? {
        if (content.isEmpty() || isQZone(title) || title.startsWith("关联QQ号")) {
            return null
        }
        val titleGroups = chatTitlePattern.matchEntire(title)?.groups ?: return null
        val tickerGroups = ticker?.let { msgPattern.matchEntire(it)?.groups }
        if (title == "QQ" && tickerGroups?.get("msg")?.value != content) return null
        // 显示名称以 title 为准；临时会话的 ticker 可能附带群来源信息。
        val special = titleGroups["sp"] != null || tickerGroups?.get("sp") != null
        val name = (if (title == "QQ") tickerGroups?.get("nickname") else titleGroups["name"])?.value ?: return null
        val num = (if (title == "QQ") tickerGroups?.get("num") else titleGroups["num"])?.value?.toIntOrNull()

        return QQNotification.PrivateMessage(
            tag = tag,
            nickname = name,
            message = content,
            special = special,
            num = num ?: 1,
            unreadCount = num,
        )
    }

    private fun tryResolveBindingMsg(
        tag: Tag,
        title: String,
        content: String,
        ticker: String
    ): QQNotification? {
        val matcher = bindingQQMsgTickerPattern.matcher(ticker)
        if (!matcher.matches()) {
            return null
        }

        val sender = matcher.group(1) ?: return null
        val text = matcher.group(2) ?: return null
        val num = matchBindingMsgNum(title, content)
        return QQNotification.BindingAccountMessage(tag, sender, text, num)
    }

    /**
     * 提取关联账号的未读消息个数。
     */
    private fun matchBindingMsgNum(title: String?, content: String?): Int {
        if (title == null || content == null) return 1
        if (title == "QQ") {
            bindingQQMsgContextPattern.matcher(content).also { matcher ->
                if (matcher.matches()) {
                    return matcher.group(1)?.toInt() ?: 1
                }
            }
        } else {
            bindingQQMsgTitlePattern.matcher(title).also { matcher ->
                if (matcher.matches()) {
                    return matcher.group(1)?.toInt() ?: 1
                }
            }
        }
        return 1
    }
}
