package com.davidhayesbc.slopespeak

import java.util.Locale

data class VoiceOption(val name: String, val languageTag: String, val quality: Int,
                       val network: Boolean, val installed: Boolean) {
    val locale: Locale get() = Locale.forLanguageTag(languageTag)
}
data class VoiceChoice(val option: VoiceOption, val label: String)

/** Pure selection model. Android engine voices are providers, not trusted network services. */
object VoiceCatalog {
    fun choices(options: List<VoiceOption>, deviceLocale: Locale): List<VoiceChoice> {
        val eligible = options.filter { it.name.isNotBlank() && it.locale.language == "en" && !it.network && it.installed }
            .distinctBy { it.name }
            .sortedWith(compareByDescending<VoiceOption> { it.locale.country == deviceLocale.country }
                .thenByDescending { it.quality }.thenBy { it.name })
        val counts = mutableMapOf<String, Int>()
        return eligible.map { option ->
            val accent = option.locale.getDisplayName(Locale.ENGLISH).ifBlank { "English" }
            val index = (counts[accent] ?: 0) + 1
            counts[accent] = index
            VoiceChoice(option, "$accent - Voice $index")
        }
    }
    fun ordered(options: List<VoiceChoice>, preferredName: String?): List<VoiceChoice> {
        val preferred = options.firstOrNull { it.option.name == preferredName }
        return if (preferred == null) options else listOf(preferred) + options.filter { it != preferred }
    }
}