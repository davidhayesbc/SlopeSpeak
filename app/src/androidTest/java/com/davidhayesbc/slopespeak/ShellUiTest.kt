package com.davidhayesbc.slopespeak

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class ShellUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun previewStartsSafeAndCanNavigate() {
        rule.onNodeWithText("Announcements off").assertIsDisplayed()
        rule.onNodeWithText("Arm reader").assertIsNotEnabled()
        rule.onNodeWithText("Work", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Mode preview: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Test headset now").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Rules", substring = false).performClick()
        rule.onNodeWithText("WhatsApp").assertIsDisplayed()
        rule.onNodeWithText("Diagnostics", substring = false).performClick()
        rule.onNodeWithText("Notification access").assertIsDisplayed()
        rule.onNodeWithText("Not granted").assertIsDisplayed()
        rule.onNodeWithText("Send test notification").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Home", substring = false).performClick()
        rule.onNodeWithText("Mode preview: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Arm reader").performScrollTo().assertIsNotEnabled()
    }
}
