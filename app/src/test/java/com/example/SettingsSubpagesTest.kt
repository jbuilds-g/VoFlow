package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h640dp")
class SettingsSubpagesTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun radioRowsAndWallpaperSwitchWorkAtTwoHundredPercentFontScale() {
        RuntimeEnvironment.setFontScale(2f)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithContentDescription("Settings").performClick()
            compose.onNodeWithText("Dictation").performScrollTo().performClick()
            compose.onNodeWithText("Quick").performScrollTo().performClick().assertIsSelected()
            compose.onNodeWithText("Private mode").performScrollTo().assertIsOff().performClick().assertIsOn()
            val verbatim = compose.onNodeWithText("Verbatim")
            verbatim.performScrollTo().assertIsDisplayed().performClick().assertIsSelected()

            compose.onNodeWithContentDescription("Back").performClick()
            compose.onNodeWithText("Appearance").performScrollTo().performClick()
            val dark = compose.onNodeWithText("Dark")
            dark.performScrollTo().assertIsDisplayed().performClick().assertIsSelected()

            val wallpaper = compose.onNodeWithText("Wallpaper colors")
            wallpaper.performScrollTo().assertIsDisplayed().assertIsOn()
            wallpaper.performClick().assertIsOff()
        }
    }
}
