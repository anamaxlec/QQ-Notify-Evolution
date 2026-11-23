package cc.chenhe.qqnotifyevo.core

import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class NotificationRemoteViewsLayoutTest {
    @Test
    fun groupExpandedLayoutDoesNotUseGenericView() {
        elements("notification_group_expanded").any { it.tagName == "View" }.shouldBeEqual(false)
    }

    @Test
    fun customExpandedHeaderLeavesAvatarPlacementToNativeMode() {
        elements("notification_group_expanded").any { it.tagName == "ImageView" }.shouldBeEqual(false)
    }

    @Test
    fun groupCollapsedLayoutHasAGroupAvatarSlot() {
        view("notification_group_collapsed", "collapsed_group_avatar").tagName.shouldBeEqual("ImageView")
        elements("notification_group_collapsed").any { it.tagName == "View" }.shouldBeEqual(false)
    }

    @Test
    fun groupExpandedLayoutHasNoMessageDivider() {
        elements("notification_group_expanded").any {
            it.getAttribute("android:id").contains("divider")
        }.shouldBeEqual(false)
    }

    @Test
    fun customMessagesStayInsideTheContentBounds() {
        elements("notification_group_message").any {
            it.getAttribute("android:layout_marginStart").startsWith("-")
        }.shouldBeEqual(false)
    }

    @Test
    fun customMessageRowsDoNotReserveAnArtificialMinimumHeight() {
        elements("notification_group_message").all { !it.hasAttribute("android:minHeight") }
            .shouldBeEqual(true)
    }

    @Test
    fun expandedHeaderHasNoAvatarCreatingExtraVerticalGap() {
        elements("notification_group_expanded").any {
            it.tagName == "FrameLayout" || it.hasAttribute("android:translationY")
        }.shouldBeEqual(false)
    }

    @Test
    fun groupCollapsedLayoutUsesNotificationTextAppearances() {
        attr("notification_group_collapsed", "collapsed_title", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification.Title")
        attr("notification_group_collapsed", "collapsed_text", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification")
        attr("notification_group_metadata", "group_time", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification.Info")
    }

    @Test
    fun groupTitleGetsRemainingWidthWithoutCountPrefix() {
        attr("notification_group_collapsed", "collapsed_title", "layout_width").shouldBeEqual("0dp")
        attr("notification_group_collapsed", "collapsed_title", "layout_weight").shouldBeEqual("1")
    }

    @Test
    fun customMetadataHasReadableSpacingAroundTime() {
        attr("notification_group_metadata", "group_count_before_time", "layout_marginEnd").shouldBeEqual("4dp")
        attr("notification_group_metadata", "group_count_after_time", "layout_marginStart").shouldBeEqual("4dp")
    }

    @Test
    fun customCountUsesCompactBadgesOnEitherSideOfTime() {
        for (id in listOf("group_count_before_time", "group_count_after_time")) {
            attr("notification_group_metadata", id, "background").shouldBeEqual("@drawable/bg_notification_count_badge")
            attr("notification_group_metadata", id, "gravity").shouldBeEqual("center")
            attr("notification_group_metadata", id, "textColor").shouldBeEqual("@color/notification_count_badge_text")
            attr("notification_group_metadata", id, "visibility").shouldBeEqual("gone")
        }
    }

    @Test
    fun collapsedAvatarHasAConsistentContainer() {
        attr("notification_group_collapsed", "collapsed_group_avatar", "layout_width").shouldBeEqual("40dp")
        attr("notification_group_collapsed", "collapsed_group_avatar", "layout_height").shouldBeEqual("40dp")
        attr("notification_group_collapsed", "collapsed_group_avatar", "layout_gravity").shouldBeEqual("center")
    }

    @Test
    fun customExpandedHeaderHasNoUnusedAvatarInset() {
        view("notification_group_expanded", "row_title").hasAttribute("android:paddingEnd").shouldBeEqual(false)
    }

    @Test
    fun expandedGroupTitleSharesTheHeaderWithMetadata() {
        attr("notification_group_expanded", "row_title", "layout_weight").shouldBeEqual("1")
        elements("notification_group_expanded").any {
            it.tagName == "include" && it.getAttribute("layout") == "@layout/notification_group_metadata"
        }.shouldBeEqual(true)
    }

    @Test
    fun customMemberRowsHaveNoHiddenAvatarPlaceholders() {
        elements("notification_group_message").any { it.tagName == "ImageView" }.shouldBeEqual(false)
        view("notification_group_message", "row_sender").tagName.shouldBeEqual("TextView")
    }

    @Test
    fun expandedMessageLineHeightMatchesNotificationBodyRhythm() {
        attr("notification_group_message", "row_text", "lineHeight").shouldBeEqual("20sp")
    }

    @Test
    fun expandedSenderUsesTheNotificationTitleAppearance() {
        attr("notification_group_message", "row_sender", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification.Title")
        attr("notification_group_message", "row_sender", "textColor")
            .shouldBeEqual("@color/notification_text_secondary")
    }

    @Test
    fun expandedGroupTypographyUsesNotificationAppearances() {
        attr("notification_group_expanded", "row_title", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification.Title")
        attr("notification_group_message", "row_text", "textAppearance")
            .shouldBeEqual("@style/TextAppearance.Compat.Notification")
    }

    @Test
    fun expandedMessageRowsAllowWrappingWithoutFixedHeight() {
        attr("notification_group_message", "row_text", "layout_height").shouldBeEqual("wrap_content")
        attr("notification_group_message", "row_text", "maxLines").shouldBeEqual("3")
    }

    @Test
    fun expandedHistoryWindowMeasuresBeforeDroppingOldestMessages() {
        val source = resource("../java/cc/chenhe/qqnotifyevo/core/NotificationProcessor.kt").readText()
        source.contains("view.measuredHeight <= maxHeight").shouldBeEqual(true)
        source.contains("messages = messages.drop(1)").shouldBeEqual(true)
    }

    @Test
    fun expandedHeaderDoesNotRepeatARecentMessageCount() {
        elements("notification_group_expanded").any {
            it.getAttribute("android:id") == "@+id/row_meta"
        }.shouldBeEqual(false)
    }

    @Test
    fun notificationTextAndBadgeColorsProvideDayAndNightVariants() {
        val names = listOf("notification_text_primary", "notification_text_secondary",
            "notification_count_badge_background", "notification_count_badge_text")
        for (path in listOf("values/colors.xml", "values-night/colors.xml")) {
            val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(resource(path))
            val colors = document.getElementsByTagName("color")
            val available = (0 until colors.length).map { (colors.item(it) as Element).getAttribute("name") }
            names.all { it in available }.shouldBeEqual(true)
        }
        attr("notification_group_metadata", "group_time", "textColor")
            .shouldBeEqual("@color/notification_text_secondary")
        resource("drawable/bg_notification_count_badge.xml").readText()
            .contains("@color/notification_count_badge_background").shouldBeEqual(true)
    }

    private fun attr(layout: String, id: String, name: String): String =
        view(layout, id).getAttribute("android:$name")

    private fun view(layout: String, id: String): Element = elements(layout)
        .first { it.getAttribute("android:id") == "@+id/$id" }

    private fun elements(layout: String): List<Element> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(resource("layout/$layout.xml"))
        val nodes = document.getElementsByTagName("*")
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun resource(path: String): File = sequenceOf(
        File("src/main/res/$path"), File("app/src/main/res/$path")
    ).first(File::isFile)
}
