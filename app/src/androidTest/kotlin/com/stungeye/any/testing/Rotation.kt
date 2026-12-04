package com.stungeye.any.testing

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ActivityScenario

/**
 * Runs [block] with the screen turned to landscape, then turns it back to portrait and lets the
 * phone choose again.
 */
fun <A : Activity> ComposeTestRule.inLandscape(scenario: ActivityScenario<A>, block: () -> Unit) {
    try {
        rotateTo(scenario, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE)
        block()
    } finally {
        rotateTo(scenario, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

private fun <A : Activity> ComposeTestRule.rotateTo(
    scenario: ActivityScenario<A>,
    orientation: Int,
) {
    scenario.onActivity { it.requestedOrientation = orientation }
    val wanted =
        if (orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
            Configuration.ORIENTATION_LANDSCAPE
        } else {
            Configuration.ORIENTATION_PORTRAIT
        }
    waitUntil(timeoutMillis = 10_000) {
        var orientationNow = 0
        scenario.onActivity { orientationNow = it.resources.configuration.orientation }
        orientationNow == wanted
    }
    waitForIdle()
}
