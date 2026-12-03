package com.stungeye.any.ui.app

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class PageThemesTest {

    @Test
    fun pageThemeOf_namesEachColourByItsMaterialRole() {
        val colours =
            lightColorScheme(
                    primary = Color(0xFF6750A4),
                    onSurfaceVariant = Color(0xFF49454F),
                    surfaceContainerHighest = Color(0xFFE6E0E9),
                )
                .let { pageThemeOf(it, dark = false).colours }

        assertEquals(0xFF6750A4.toInt(), colours["primary"])
        assertEquals(0xFF49454F.toInt(), colours["on-surface-variant"])
        assertEquals(0xFFE6E0E9.toInt(), colours["surface-container-highest"])
    }

    @Test
    fun pageThemeOf_keepsLightOrDark() {
        assertEquals(true, pageThemeOf(lightColorScheme(), dark = true).dark)
    }
}
