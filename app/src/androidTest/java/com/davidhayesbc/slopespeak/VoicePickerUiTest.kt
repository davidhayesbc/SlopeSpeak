package com.davidhayesbc.slopespeak

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VoicePickerUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun auditionDoesNotRequireHeadsetOrNotificationPermissions() {
        val choices = mutableStateOf<List<VoiceChoice>?>(null)
        val playing = mutableStateOf(false)
        var taps = 0
        rule.setContent {
            MaterialTheme {
                VoicePickerDialog(choices.value, null, true, true, playing.value, "",
                    onChoose = {}, onSample = { taps++; playing.value = !playing.value }, onDismiss = {})
            }
        }
        rule.onNodeWithText("Play sample").assertIsNotEnabled()
        rule.runOnIdle {
            choices.value = listOf(VoiceChoice(VoiceOption("voice", "en-US", 300, false, true), "US voice"))
        }
        rule.onNodeWithText("Play sample").assertIsEnabled().performClick()
        rule.onNodeWithText("Stop sample").assertIsEnabled().performClick()
        rule.runOnIdle { assertEquals(2, taps) }
        rule.onNodeWithText("Play sample").assertIsEnabled()
        rule.runOnIdle { choices.value = emptyList() }
        rule.onNodeWithText("Play sample").assertIsNotEnabled()
    }
}
