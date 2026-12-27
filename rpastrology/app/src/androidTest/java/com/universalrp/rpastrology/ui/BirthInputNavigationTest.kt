package com.universalrp.rpastrology.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

/**
 * Regression test (owner 0.7.0 crash report): tapping the Horoscope
 * dock button on the Live Sky must open the Birth Input screen
 * without crashing. The sky is the default launch screen, so this
 * reproduces the exact navigation path reported from device.
 */
class BirthInputNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun horoscopeButtonOpensBirthInputWithoutCrash() {
        // Sky dock button (English on the emulator's default locale).
        composeRule.onNodeWithText("Horoscope").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        // Birth Input screen marker: section header + Calculate button
        // (scrollable content — header is near the top, below Live RP card).
        composeRule.onNodeWithText("Birth details", substring = true).assertExists()
        composeRule.onNodeWithText("Calculate", substring = true).assertExists()
    }
}
