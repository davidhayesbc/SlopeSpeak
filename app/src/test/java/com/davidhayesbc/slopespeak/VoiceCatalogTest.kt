package com.davidhayesbc.slopespeak

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class VoiceCatalogTest {
    private val ca = VoiceOption("sample-ca", "en-CA", 300, false, true)
    private val uk = VoiceOption("sample-uk", "en-GB", 500, false, true)
    private val uk2 = VoiceOption("sample-uk2", "en-GB", 300, false, true)
    @Test fun onlyInstalledOfflineEnglishAndDeterministicLabels() {
        val options = listOf(ca, uk, uk2, ca.copy(name = "online", network = true),
            ca.copy(name = "missing", installed = false), ca.copy(name = "french", languageTag = "fr-CA"))
        val voices = VoiceCatalog.choices(options, Locale.CANADA)
        assertEquals(listOf(ca, uk, uk2), voices.map { it.option })
        assertEquals(3, voices.map { it.label }.distinct().size)
        assertEquals(voices, VoiceCatalog.choices(options.reversed(), Locale.CANADA))
    }
    @Test fun explicitPreferenceOrOfflineAutomaticFallback() {
        val choices = VoiceCatalog.choices(listOf(ca, uk, uk2), Locale.CANADA)
        assertEquals(ca, VoiceCatalog.ordered(choices, null).first().option)
        assertEquals(uk, VoiceCatalog.ordered(choices, uk.name).first().option)
        assertEquals(ca, VoiceCatalog.ordered(choices, "unavailable").first().option)
        assertTrue(VoiceCatalog.ordered(emptyList(), uk.name).isEmpty())
    }
}