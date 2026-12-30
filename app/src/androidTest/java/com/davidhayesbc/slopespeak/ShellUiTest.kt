package com.davidhayesbc.slopespeak

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class ShellUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun shellStartsSafeAndCanNavigate() {
        rule.onNodeWithText("Announcements off").assertIsDisplayed()
        rule.onNodeWithText("Arm reader").assertIsNotEnabled()
        rule.onNodeWithText("Work", substring = false).performClick()
        rule.onNodeWithText("Mode preview: Work").assertIsDisplayed()
        rule.onNodeWithText("Rules", substring = false).performClick()
        rule.onNodeWithText("WhatsApp").assertIsDisplayed()
        rule.onNodeWithText("Diagnostics", substring = false).performClick()
        rule.onNodeWithText("Notification access").assertIsDisplayed()
        rule.onNodeWithText("Not requested").assertIsDisplayed()
        rule.onNodeWithText("Home", substring = false).performClick()
        rule.onNodeWithText("Mode preview: Work").assertIsDisplayed()
        rule.onNodeWithText("Arm reader").assertIsNotEnabled()
    }
}
