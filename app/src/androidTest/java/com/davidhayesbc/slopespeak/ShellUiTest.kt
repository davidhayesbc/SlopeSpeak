package com.davidhayesbc.slopespeak

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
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
        rule.onNodeWithText("Start ride").assertIsNotEnabled()
        rule.onNodeWithText("Work", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Mode: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Speech volume: 120%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Speech volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(50f) }
        rule.onNodeWithText("Speech volume: 50%").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Speech volume: 50%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Speech volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(300f) }
        rule.onNodeWithText("Speech volume: 300%").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Speech volume: 300%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Speech volume").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        rule.onNodeWithText("Speech volume: 120%").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Voice: Automatic").performScrollTo().performClick()
        rule.onNodeWithText("Choose offline voice").assertIsDisplayed()
        rule.onNodeWithText("Automatic", substring = false).assertIsDisplayed()
        rule.onNodeWithText("Done", substring = false).performClick()
        rule.onNodeWithText("Rules", substring = false).performClick()
        rule.onNodeWithText("WhatsApp").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Brief alert  ▾").assertCountEquals(4)
        rule.onAllNodesWithText("Brief alert  ▾")[0].performScrollTo().performClick()
        rule.onNodeWithText("Ignore", substring = false).performClick()
        rule.onNodeWithText("Ignore  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Ignore  ▾").performClick()
        rule.onNodeWithText("Brief alert", substring = false).performClick()
        rule.onNodeWithText("Chats", substring = false).performClick()
        rule.onNodeWithText("No conversations yet.", substring = true).performScrollTo().assertIsDisplayed()
        rule.runOnIdle {
            ReaderState.realEnabled = true
            ReaderState.observe(Candidate(ConversationKey(MessageSource.WhatsApp, "shortcut:synthetic-ui"), "Example group"))
            ReaderState.realEnabled = false
        }
        rule.onNodeWithText("Example group").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("App default  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Work", substring = false).performClick()
        rule.onNodeWithText("Work  ▾").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Work  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Work  ▾").performClick()
        rule.onNodeWithText("Muted", substring = false).performClick()
        rule.onNodeWithText("Muted  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Muted  ▾").performClick()
        rule.onNodeWithText("App default", substring = false).performClick()
        rule.onNodeWithText("Clear recent list").performScrollTo().performClick()
        rule.onNodeWithText("No conversations yet.", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Tags", substring = false).performClick()
        rule.onNodeWithText("Only in Work mode").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Never announces").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Mountain alerts", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("My Epic", substring = false).performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Off  ▾").assertCountEquals(3)
        rule.onAllNodesWithText("Off  ▾")[0].performScrollTo().performClick()
        rule.onNodeWithText("Work only", substring = false).performClick()
        rule.onNodeWithText("Work only  ▾").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { org.junit.Assert.assertEquals(RuleMode.Work, RuleStore.mountain.modes[MountainSource.Epic]) }
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Work only  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Clear all", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.mountain.lifts.isEmpty()) }
        rule.onNodeWithText("Select all", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(AlpineLift.entries.toSet(), RuleStore.mountain.lifts) }
        rule.onNodeWithText("Work only  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Off", substring = false).performClick()
        rule.onAllNodesWithText("Off  ▾").assertCountEquals(3)
        rule.onNodeWithText("WB live lift feed").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Off  ▾")[2].performScrollTo().performClick()
        rule.onNodeWithText("Work only", substring = false).performClick()
        rule.onNodeWithText("1 minute  ▾").performScrollTo().performClick()
        rule.onNodeWithText("60 minutes", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("60 minutes  ▾").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("60 minutes  ▾").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { org.junit.Assert.assertEquals(LiftPollInterval.Hour, RuleStore.mountain.pollInterval) }
        rule.onNodeWithText("Work only  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Off", substring = false).performClick()
        rule.onAllNodesWithText("Off  ▾").assertCountEquals(3)
        rule.onNodeWithText("Diagnostics", substring = false).performClick()
        rule.onNodeWithText("Copy diagnostics").assertIsDisplayed()
        rule.onNodeWithText("Notification access").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Not granted").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Send test notification").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Play sample").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("Home", substring = false).performClick()
        rule.onNodeWithText("Mode: Work").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Start ride").performScrollTo().assertIsNotEnabled()
    }
}
