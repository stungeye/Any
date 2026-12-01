package com.stungeye.any

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class DebugBuildTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun debugBuild_hasItsOwnApplicationId() {
        assertEquals("com.stungeye.any.debug", context.packageName)
    }

    @Test
    fun debugBuild_hasItsOwnLauncherLabel() {
        val label = context.applicationInfo.loadLabel(context.packageManager).toString()

        assertEquals("Any Debug", label)
    }
}
