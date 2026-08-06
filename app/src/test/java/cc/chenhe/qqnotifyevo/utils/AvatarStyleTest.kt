package cc.chenhe.qqnotifyevo.utils

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test

class AvatarStyleTest {
    @Test
    fun exposesAllSelectableAvatarStylesInPreviewOrder() {
        AvatarStyle.values().toList().shouldContainExactly(
            AvatarStyle.Soft,
            AvatarStyle.Ink,
            AvatarStyle.Aurora,
            AvatarStyle.Tile,
            AvatarStyle.Outline,
            AvatarStyle.M3e,
            AvatarStyle.NoAvatar,
        )
    }

    @Test
    fun unknownPreferenceFallsBackToSoftAndKnownValuesRoundTrip() {
        AvatarStyle.fromValue(null).shouldBeEqual(AvatarStyle.Soft)
        AvatarStyle.fromValue(-1).shouldBeEqual(AvatarStyle.Soft)
        AvatarStyle.fromValue(999).shouldBeEqual(AvatarStyle.Soft)

        AvatarStyle.values().forEach { style ->
            AvatarStyle.fromValue(style.v).shouldBeEqual(style)
        }
    }

    @Test
    fun noAvatarStyleKeepsAVisibleGroupAvatarWithM3eFallback() {
        AvatarStyle.NoAvatar.groupAvatarStyle().shouldBeEqual(AvatarStyle.M3e)
        AvatarStyle.Soft.groupAvatarStyle().shouldBeEqual(AvatarStyle.Soft)
    }
}
