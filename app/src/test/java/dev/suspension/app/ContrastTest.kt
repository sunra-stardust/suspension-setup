package dev.suspension.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.suspension.app.ui.theme.DarkAppColors
import dev.suspension.app.ui.theme.LightAppColors
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** WCAG AA (4.5:1) for text: the app is read outdoors in sunlight. */
class ContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `text is readable on every surface in both themes`() {
        for ((theme, c) in mapOf("light" to LightAppColors, "dark" to DarkAppColors)) {
            for ((name, text) in mapOf("ink" to c.ink, "dim" to c.dim)) {
                for ((on, surface) in mapOf("bg" to c.bg, "surface" to c.surface, "hit" to c.hit)) {
                    assertTrue(contrast(text, surface) >= 4.5f, "$theme: $name on $on is ${contrast(text, surface)}")
                }
            }
        }
    }
}
