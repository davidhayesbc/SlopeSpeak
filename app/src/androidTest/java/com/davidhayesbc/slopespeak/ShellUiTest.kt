package com.davidhayesbc.slopespeak

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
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
        // The CI emulator need not have commercial messaging apps installed.
        // Exercise the actual metadata-only discovery function with harmless synthetic input.
        rule.runOnIdle {
            val context = rule.activity
            val self = androidx.core.app.Person.Builder().setName("Self").setKey("self").build()
            val sender = androidx.core.app.Person.Builder().setName("Example").setKey("sender").build()
            val notification = androidx.core.app.NotificationCompat.Builder(context, "synthetic")
                .setSmallIcon(R.drawable.ic_slopespeak)
                .setStyle(androidx.core.app.NotificationCompat.MessagingStyle(self)
                    .addMessage("Harmless test", System.currentTimeMillis(), sender)).build()
            MessageSource.entries.forEach { SourceDiscovery.observe(context, it.pkg, notification) }
            SourceDiscovery.observe(context, "com.example.syntheticmessages", notification)
        }
        rule.onNodeWithText("Rules", substring = false).performClick()
        rule.onNodeWithText("WhatsApp").performScrollTo().assertIsDisplayed()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.apps.getValue(MessageSource.WhatsApp).announceGroup) }
        rule.onNodeWithContentDescription("Announce group name for WhatsApp", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertFalse(RuleStore.apps.getValue(MessageSource.WhatsApp).announceGroup) }
        rule.activityRule.scenario.recreate()
        rule.runOnIdle { org.junit.Assert.assertFalse(RuleStore.apps.getValue(MessageSource.WhatsApp).announceGroup) }
        rule.onNodeWithContentDescription("Announce group name for WhatsApp", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.apps.getValue(MessageSource.WhatsApp).announceGroup) }
        rule.onNodeWithContentDescription("Reading policy for WhatsApp", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Ignore", substring = false).performClick()
        rule.runOnIdle { org.junit.Assert.assertFalse(RuleStore.policy(MessageSource.WhatsApp).enabled) }
        rule.onNodeWithContentDescription("Reading policy for WhatsApp", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Brief alert", substring = false).performClick()
        val other = requireNotNull(MessageSource.forPackage("com.example.syntheticmessages"))
        rule.runOnIdle { org.junit.Assert.assertFalse(RuleStore.policy(other).enabled) }
        rule.onNodeWithContentDescription("Reading policy for com.example.syntheticmessages", substring = false)
            .performScrollTo().performClick()
        rule.onNodeWithText("Short message", substring = false).performClick()
        rule.runOnIdle {
            org.junit.Assert.assertTrue(RuleStore.policy(other).enabled)
            org.junit.Assert.assertEquals(ReadStyle.Message, RuleStore.policy(other).style)
            val saved = rule.activity.getSharedPreferences("reader_rules", android.content.Context.MODE_PRIVATE)
            val decoded = RuleStore.readApps(org.json.JSONObject(saved.getString("apps", "{}") ?: "{}"))
            org.junit.Assert.assertEquals(ReadStyle.Message, decoded.getValue(other).style)
            org.junit.Assert.assertTrue(decoded.getValue(other).enabled)
            org.junit.Assert.assertTrue(decoded.getValue(MessageSource.WhatsApp).announceGroup)
        }
        rule.activityRule.scenario.recreate()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.policy(other).enabled) }
        rule.onNodeWithContentDescription("Reading policy for com.example.syntheticmessages", substring = false)
            .performScrollTo().performClick()
        rule.onNodeWithText("Ignore", substring = false).performClick()
        rule.runOnIdle { org.junit.Assert.assertFalse(RuleStore.policy(other).enabled) }
        rule.onNodeWithText("Chats", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("No conversations yet.", substring = true).performScrollTo().assertIsDisplayed()
        rule.runOnIdle {
            ReaderState.realEnabled = true
            ReaderState.observe(Candidate(ConversationKey(MessageSource.WhatsApp, "shortcut:synthetic-ui"), "Example group", isGroup = true))
            ReaderState.observe(Candidate(ConversationKey(MessageSource.WhatsApp, "shortcut:synthetic-person"), "Example person"))
            ReaderState.realEnabled = false
        }
        rule.onNodeWithContentDescription("Find group or chat").performScrollTo().performTextInput("no-match")
        rule.onNodeWithText("No matching chats.").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("Find group or chat").performTextClearance()
        rule.onNodeWithText("Groups only").performScrollTo().performClick()
        rule.onNodeWithText("Example person").assertDoesNotExist()
        rule.onNodeWithText("Example group").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("App default  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Work", substring = false).performClick()
        rule.onNodeWithText("Work  ▾").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.rules.single { it.key.id == "shortcut:synthetic-ui" }.isGroup) }
        rule.onNodeWithText("Work  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Work  ▾").performClick()
        rule.onNodeWithText("Muted", substring = false).performClick()
        rule.onNodeWithText("Muted  ▾").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Muted  ▾").performClick()
        rule.onNodeWithText("App default", substring = false).performClick()
        rule.onNodeWithText("Clear recent list").performScrollTo().performClick()
        rule.onNodeWithText("No conversations yet.", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Tags", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("Only in Work mode").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Never announces").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Mountain alerts", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("My Epic").assertDoesNotExist()
        rule.onNodeWithText("Peak Live").assertDoesNotExist()
        rule.onNodeWithText("WB live lift feed").performScrollTo().assertIsDisplayed()
        rule.onAllNodesWithText("Off  ▾").assertCountEquals(1)
        rule.onNodeWithText("Off  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Work only", substring = false).performClick()
        rule.onNodeWithText("1 minute  ▾").performScrollTo().performClick()
        rule.onNodeWithText("60 minutes", substring = false).performScrollTo().performClick()
        rule.onNodeWithText("60 minutes  ▾").performScrollTo().assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("60 minutes  ▾").performScrollTo().assertIsDisplayed()
        rule.runOnIdle {
            org.junit.Assert.assertEquals(LiftPollInterval.Hour, RuleStore.mountain.pollInterval)
            org.junit.Assert.assertEquals(RuleMode.Work, RuleStore.mountain.modes[MountainSource.Direct])
            org.junit.Assert.assertFalse(RuleStore.mountain.enabled(MountainSource.Epic, Mode.Work))
            org.junit.Assert.assertFalse(RuleStore.mountain.enabled(MountainSource.PeakLive, Mode.Work))
        }
        rule.onNodeWithText("Clear all", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertTrue(RuleStore.mountain.lifts.isEmpty()) }
        rule.onNodeWithText("Select all", substring = false).performScrollTo().performClick()
        rule.runOnIdle { org.junit.Assert.assertEquals(AlpineLift.entries.toSet(), RuleStore.mountain.lifts) }
        rule.onNodeWithText("Work only  ▾").performScrollTo().performClick()
        rule.onNodeWithText("Off", substring = false).performClick()
        rule.onAllNodesWithText("Off  ▾").assertCountEquals(1)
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
