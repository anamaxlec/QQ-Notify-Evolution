package cc.chenhe.qqnotifyevo.core

import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test
import java.io.File

class NotificationRemoteViewsLayoutTest {
    @Test
    fun groupExpandedLayoutDoesNotUseGenericView() {
        val layout = findGroupExpandedLayout().readText()

        Regex("<\\s*View(?:\\s|>)").containsMatchIn(layout).shouldBeEqual(false)
    }

    @Test
    fun groupAvatarIsOwnedByTheCustomHeader() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:id=\"@+id/group_avatar\"").shouldBeEqual(true)
    }

    @Test
    fun groupCollapsedLayoutHasAGroupAvatarSlot() {
        val layout = findGroupCollapsedLayout().readText()

        layout.contains("android:id=\"@+id/collapsed_group_avatar\"").shouldBeEqual(true)
        Regex("<\\s*View(?:\\s|>)").containsMatchIn(layout).shouldBeEqual(false)
    }

    @Test
    fun groupExpandedLayoutHasNoMessageDivider() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("row_divider").shouldBeEqual(false)
    }

    @Test
    fun messageAvatarsStayInsideTheCustomContentBounds() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:layout_marginStart=\"-16dp\"").shouldBeEqual(false)
    }

    @Test
    fun groupExpandedLayoutUsesACompactVerticalRhythm() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:paddingTop=\"2dp\"").shouldBeEqual(false)
        layout.contains("android:minHeight=\"38dp\"").shouldBeEqual(false)
        layout.contains("android:layout_width=\"40dp\"").shouldBeEqual(true)
        layout.contains("android:layout_height=\"40dp\"").shouldBeEqual(true)
    }

    @Test
    fun groupExpandedHeaderDoesNotLetTheAvatarCreateExtraVerticalGap() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("<FrameLayout").shouldBeEqual(true)
        layout.contains("android:layout_width=\"40dp\"").shouldBeEqual(true)
        layout.contains("android:layout_height=\"40dp\"").shouldBeEqual(true)
        layout.contains("android:layout_marginTop=\"4dp\"").shouldBeEqual(true)
        layout.contains("android:layout_marginTop=\"-2dp\"").shouldBeEqual(false)
        layout.contains("android:translationY=\"-4dp\"").shouldBeEqual(false)
        layout.contains("android:paddingBottom=\"4dp\"").shouldBeEqual(false)
    }

    @Test
    fun groupCollapsedLayoutUsesNativeTypography() {
        val layout = findGroupCollapsedLayout().readText()

        val title = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_title\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("collapsed_title not found")
        title.contains("android:textSize=\"14sp\"").shouldBeEqual(true)
        title.contains("android:fontFamily=\"variable-title-small-emphasized\"")
            .shouldBeEqual(true)
        title.contains("android:textStyle=\"bold\"").shouldBeEqual(true)

        layout.contains("android:id=\"@+id/collapsed_count\"").shouldBeEqual(true)
        layout.contains("android:id=\"@+id/collapsed_time\"").shouldBeEqual(true)
        layout.contains("android:id=\"@+id/collapsed_text\"").shouldBeEqual(true)
        layout.contains("android:fontFamily=\"variable-body-small\"").shouldBeEqual(true)
        layout.contains("android:textSize=\"11sp\"").shouldBeEqual(true)
        layout.contains("android:textColor=\"@color/notification_text_secondary\"")
            .shouldBeEqual(true)
        layout.contains("android:paddingEnd=\"8dp\"").shouldBeEqual(true)

        val message = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_text\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("collapsed_text not found")
        message.contains("android:textSize=\"13sp\"").shouldBeEqual(true)
    }

    @Test
    fun groupCollapsedMetaStaysNextToTheTitle() {
        val layout = findGroupCollapsedLayout().readText()
        val title = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_title\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("collapsed_title not found")

        title.contains("android:layout_width=\"wrap_content\"").shouldBeEqual(true)
        title.contains("android:layout_weight=\"1\"").shouldBeEqual(false)
    }

    @Test
    fun groupCollapsedMetadataHasReadableSpacing() {
        val layout = findGroupCollapsedLayout().readText()
        val count = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_count\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("collapsed_count not found")
        val time = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_time\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("collapsed_time not found")

        count.contains("android:layout_marginStart=\"6dp\"").shouldBeEqual(true)
        time.contains("android:layout_marginStart=\"4dp\"").shouldBeEqual(true)
    }

    @Test
    fun groupCollapsedCountUsesACompactBadge() {
        val layout = findGroupCollapsedLayout().readText()
        val count = Regex(
            "<TextView\\s+android:id=\"@\\+id/collapsed_count\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("collapsed_count not found")

        count.contains("android:background=\"@drawable/bg_notification_count_badge\"")
            .shouldBeEqual(true)
        count.contains("android:gravity=\"center\"").shouldBeEqual(true)
        count.contains("android:minWidth=\"18dp\"").shouldBeEqual(true)
        count.contains("android:minHeight=\"18dp\"").shouldBeEqual(true)
        count.contains("android:textColor=\"@color/notification_count_badge_text\"")
            .shouldBeEqual(true)
        count.contains("android:visibility=\"gone\"").shouldBeEqual(true)
    }

    @Test
    fun groupCollapsedAvatarMatchesNativeSizeAndAlignment() {
        val layout = findGroupCollapsedLayout().readText()
        val avatar = Regex(
            "<ImageView\\s+android:id=\"@\\+id/collapsed_group_avatar\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("collapsed_group_avatar not found")

        avatar.contains("android:layout_width=\"44dp\"").shouldBeEqual(true)
        avatar.contains("android:layout_height=\"44dp\"").shouldBeEqual(true)
        avatar.contains("android:layout_marginEnd=\"0dp\"").shouldBeEqual(true)
        avatar.contains("android:padding=\"4dp\"").shouldBeEqual(true)
    }

    @Test
    fun groupExpandedAvatarUsesBalancedEndInset() {
        val layout = findGroupExpandedLayout().readText()
        val avatar = Regex(
            "<ImageView\\s+android:id=\"@\\+id/group_avatar\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("group_avatar not found")

        avatar.contains("android:layout_marginEnd=\"4dp\"").shouldBeEqual(true)
    }

    @Test
    fun groupExpandedTitleClearsTheAvatarColumn() {
        val layout = findGroupExpandedLayout().readText()
        val title = Regex(
            "<TextView\\s+android:id=\"@\\+id/row_title\"[\\s\\S]*?/>",
        ).find(layout)?.value ?: error("row_title not found")

        title.contains("android:paddingEnd=\"48dp\"").shouldBeEqual(true)
    }

    @Test
    fun memberAvatarSlotsAreGoneByDefault() {
        val layout = findGroupExpandedLayout().readText()

        Regex(
            "<ImageView\\s+android:id=\"@\\+id/row_avatar_[1-4]\"[\\s\\S]*?android:visibility=\"gone\""
        ).findAll(layout).count().shouldBeEqual(4)
        Regex(
            "<TextView\\s+android:id=\"@\\+id/row_sender_[1-4]\"[\\s\\S]*?android:visibility=\"gone\""
        ).findAll(layout).count().shouldBeEqual(4)
    }

    @Test
    fun groupExpandedTextUsesTightFontMetrics() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:includeFontPadding=\"false\"").shouldBeEqual(true)
    }

    @Test
    fun expandedSenderIdIsReadableAtMessageScale() {
        val layout = findGroupExpandedLayout().readText()
        val sender = Regex(
            "<TextView\\s+android:id=\"@\\+id/row_sender_1\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("row_sender_1 not found")

        sender.contains("android:fontFamily=\"variable-title-small-emphasized\"")
            .shouldBeEqual(true)
        sender.contains("android:textSize=\"13sp\"").shouldBeEqual(true)
        sender.contains("android:textStyle=\"bold\"").shouldBeEqual(true)
        sender.contains("android:lineHeight=\"15sp\"").shouldBeEqual(true)
        sender.contains("android:textColor=\"@color/notification_text_primary\"")
            .shouldBeEqual(true)
    }

    @Test
    fun expandedGroupTypographyMatchesNativeScale() {
        val layout = findGroupExpandedLayout().readText()

        val title = Regex(
            "<TextView\\s+android:id=\"@\\+id/row_title\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("row_title not found")
        title.contains("android:textSize=\"14sp\"").shouldBeEqual(true)
        title.contains("android:fontFamily=\"variable-title-small-emphasized\"")
            .shouldBeEqual(true)
        title.contains("android:textStyle=\"bold\"").shouldBeEqual(true)

        val message = Regex(
            "<TextView\\s+android:id=\"@\\+id/row_text_1\"[\\s\\S]*?/>"
        ).find(layout)?.value ?: error("row_text_1 not found")
        message.contains("android:textSize=\"13sp\"").shouldBeEqual(true)
        message.contains("android:fontFamily=\"variable-body-medium\"")
            .shouldBeEqual(true)
        message.contains("android:lineHeight=\"15sp\"").shouldBeEqual(true)
        message.contains("android:layout_marginTop=\"1dp\"").shouldBeEqual(true)
    }

    @Test
    fun expandedRowsDoNotReserveAnArtificialMinimumHeight() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:minHeight=\"32dp\"").shouldBeEqual(false)
        layout.contains("android:lineHeight=\"15sp\"").shouldBeEqual(true)
    }

    @Test
    fun expandedHistoryMarkerUsesTheMessageColumn() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("android:id=\"@+id/row_overflow\"").shouldBeEqual(true)
        layout.contains("android:paddingStart=\"38dp\"").shouldBeEqual(false)
        layout.contains("android:gravity=\"start\"").shouldBeEqual(true)
    }

    @Test
    fun expandedHeaderDoesNotRepeatTheRecentMessageCount() {
        val layout = findGroupExpandedLayout().readText()

        layout.contains("@+id/row_meta").shouldBeEqual(false)
    }

    @Test
    fun groupNotificationColorsProvideDayAndNightVariants() {
        val collapsed = findGroupCollapsedLayout().readText()
        val expanded = findGroupExpandedLayout().readText()
        val layouts = collapsed + expanded
        val dayColorsFile = findResourceFile("values/colors.xml")
        val nightColorsFile = findResourceFile("values-night/colors.xml")
        val badgeDrawable = findResourceFile("drawable/bg_notification_count_badge.xml")

        dayColorsFile.isFile.shouldBeEqual(true)
        nightColorsFile.isFile.shouldBeEqual(true)
        badgeDrawable.isFile.shouldBeEqual(true)

        val dayColors = dayColorsFile.takeIf(File::isFile)?.readText().orEmpty()
        val nightColors = nightColorsFile.takeIf(File::isFile)?.readText().orEmpty()
        val colorNames = listOf(
            "notification_text_primary",
            "notification_text_secondary",
            "notification_count_badge_background",
            "notification_count_badge_text",
        )
        colorNames.forEach { name ->
            dayColors.contains("name=\"$name\"").shouldBeEqual(true)
            nightColors.contains("name=\"$name\"").shouldBeEqual(true)
        }

        layouts.contains("android:textColor=\"@color/notification_text_primary\"")
            .shouldBeEqual(true)
        layouts.contains("android:textColor=\"@color/notification_text_secondary\"")
            .shouldBeEqual(true)
        layouts.contains("#DE000000").shouldBeEqual(false)
        layouts.contains("#8A000000").shouldBeEqual(false)
        badgeDrawable.readText()
            .contains("android:color=\"@color/notification_count_badge_background\"")
            .shouldBeEqual(true)
    }

    private fun findGroupExpandedLayout(): File {
        return sequenceOf(
            File("src/main/res/layout/notification_group_expanded.xml"),
            File("app/src/main/res/layout/notification_group_expanded.xml"),
        ).firstOrNull(File::isFile)
            ?: error("notification_group_expanded.xml not found")
    }

    private fun findGroupCollapsedLayout(): File {
        return sequenceOf(
            File("src/main/res/layout/notification_group_collapsed.xml"),
            File("app/src/main/res/layout/notification_group_collapsed.xml"),
        ).firstOrNull(File::isFile)
            ?: error("notification_group_collapsed.xml not found")
    }

    private fun findResourceFile(relativePath: String): File {
        return sequenceOf(
            File("src/main/res/$relativePath"),
            File("app/src/main/res/$relativePath"),
        ).firstOrNull { it.isFile || it.parentFile?.isDirectory == true }
            ?: File("app/src/main/res/$relativePath")
    }

}
