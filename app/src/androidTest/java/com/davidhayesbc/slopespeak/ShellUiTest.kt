package com.davidhayesbc.slopespeak

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Rule
import org.junit.Test

class ShellUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun previewStartsSafeAndCanNavigate() {
        rule.onNodeWithText("Announcements off").assertIsDisplayed()
        rule.onNodeWithText("Arm reader").assertIsNotEnabled()
        rule.onNodeWithText("Work", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Mode: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Speech volume: 100%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Speech volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        rule.onNodeWithText("Speech volume: 50%").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Speech volume: 50%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Speech volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        rule.onNodeWithText("Speech volume: 100%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Test headset now").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Rules", substring = false).performClick()
        rule.onNodeWithText("WhatsApp").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Diagnostics", substring = false).performClick()
        rule.onNodeWithText("Notification access").assertIsDisplayed()
        rule.onNodeWithText("Not granted").assertIsDisplayed()
        rule.onNodeWithText("Send test notification").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Home", substring = false).performClick()
        rule.onNodeWithText("Mode: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Arm reader").performScrollTo().assertIsNotEnabled()
    }
}
