package com.stungeye.any.ui.theme

import android.content.Context
import android.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class LaunchThemeTest {

    @Test
    @Config(qualifiers = "notnight")
    fun launchTheme_inLightMode_isLight() {
        assertTrue(isLaunchThemeLight())
    }

    @Test
    @Config(qualifiers = "night")
    fun launchTheme_inDarkMode_isDark() {
        assertFalse(isLaunchThemeLight())
    }

    private fun isLaunchThemeLight(): Boolean {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val attributes =
            ContextThemeWrapper(context, R.style.Theme_Any)
                .obtainStyledAttributes(intArrayOf(android.R.attr.isLightTheme))
        return try {
            attributes.getBoolean(0, false)
        } finally {
            attributes.recycle()
        }
    }
}
