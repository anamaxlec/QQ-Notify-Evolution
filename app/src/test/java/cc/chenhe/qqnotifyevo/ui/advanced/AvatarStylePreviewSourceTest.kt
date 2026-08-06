package cc.chenhe.qqnotifyevo.ui.advanced

import io.kotest.matchers.equals.shouldBeEqual
import org.junit.Test
import java.io.File

class AvatarStylePreviewSourceTest {
    @Test
    fun avatarStyleSelectionDialogProvidesAVisualPreviewForEveryStyle() {
        val source = findAdvancedOptionsScreen().readText()

        source.contains("itemContent =").shouldBeEqual(true)
        source.contains("AvatarStylePreview").shouldBeEqual(true)
        listOf("Soft", "Ink", "Aurora", "Tile", "Outline", "M3e", "NoAvatar")
            .forEach { style ->
                source.contains("AvatarStyle.$style").shouldBeEqual(true)
            }
    }

    private fun findAdvancedOptionsScreen(): File {
        return sequenceOf(
            File("src/main/java/cc/chenhe/qqnotifyevo/ui/advanced/AdvancedOptionsScreen.kt"),
            File("app/src/main/java/cc/chenhe/qqnotifyevo/ui/advanced/AdvancedOptionsScreen.kt"),
        ).firstOrNull(File::isFile)
            ?: error("AdvancedOptionsScreen.kt not found")
    }
}
