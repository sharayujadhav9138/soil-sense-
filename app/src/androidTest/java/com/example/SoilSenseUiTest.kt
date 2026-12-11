package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SoilSenseUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlineFarmModeFlowNavigatesToSetupAndDashboard() {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("continue_offline_button").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("setup_complete_button").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("nav_home").fetchSemanticsNodes().isNotEmpty()
        }

        if (composeRule.onAllNodesWithTag("continue_offline_button").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("continue_offline_button").performClick()
        }

        if (composeRule.onAllNodesWithTag("setup_complete_button").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("setup_full_name_input").performTextInput("Test Grower")
            composeRule.onNodeWithTag("setup_farm_name_input").performTextInput("Test Valley Farm")
            composeRule.onNodeWithTag("setup_complete_button").performClick()
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("nav_home").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_history").performClick()
        composeRule.onNodeWithTag("nav_tips").performClick()
        composeRule.onNodeWithTag("nav_profile").performClick()
    }
}
