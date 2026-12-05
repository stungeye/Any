package com.stungeye.any.ui.generate

import org.junit.Assert.assertEquals
import org.junit.Test

class MakeProgressTest {

    @Test
    fun time_showsMinutesAndTwoDigitSeconds() {
        assertEquals(
            listOf("0:00", "0:07", "1:05", "62:05"),
            listOf(0L, 7L, 65L, 3725L).map { MakeProgress(seconds = it).time },
        )
    }
}
