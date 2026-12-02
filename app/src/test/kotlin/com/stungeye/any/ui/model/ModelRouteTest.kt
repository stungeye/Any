package com.stungeye.any.ui.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stungeye.any.testing.FakeLlm
import com.stungeye.any.testing.testProvider
import com.stungeye.any.ui.theme.AnyTheme
import com.stungeye.llm.SavedModelId
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelRouteTest {

    @get:Rule val composeTestRule = createComposeRule()

    private val llm = FakeLlm().apply { add(testProvider()) }
    private var closed = 0

    @Test
    fun modelRoute_afterSaving_closesOnce() {
        composeTestRule.setContent { NewModelRoute() }
        field("Name").performTextInput("Fast")
        field("Model ID").performScrollTo().performTextInput("gemini-flash")

        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, closed)
        assertEquals(listOf("Fast"), llm.snapshot.value.models.map { it.name })
    }

    @Test
    fun modelRoute_whileEditing_staysOpen() {
        composeTestRule.setContent { NewModelRoute() }

        field("Name").performTextInput("Fast")
        composeTestRule.waitForIdle()

        assertEquals(0, closed)
    }

    @Composable
    private fun NewModelRoute() {
        val viewModel = remember {
            ModelViewModel(SavedModelId.random(), isNew = true, llm.settings)
        }
        AnyTheme { ModelRoute(viewModel, onClose = { closed++ }) }
    }

    private fun field(label: String) = composeTestRule.onNode(hasText(label) and hasSetTextAction())
}
