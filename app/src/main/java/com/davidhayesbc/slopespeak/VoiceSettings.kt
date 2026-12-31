package com.davidhayesbc.slopespeak

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

object VoiceSettings {
    private fun prefs(context: Context) = context.getSharedPreferences("speech_settings", Context.MODE_PRIVATE)
    fun preferred(context: Context): String? = prefs(context).getString("voice_name", null)
    fun label(context: Context): String = prefs(context).getString("voice_label", null) ?: "Automatic"
    fun select(context: Context, choice: VoiceChoice?) {
        val edit = prefs(context).edit()
        if (choice == null) edit.remove("voice_name").remove("voice_label")
        else edit.putString("voice_name", choice.option.name).putString("voice_label", choice.label)
        edit.apply()
    }
    private fun option(voice: Voice): VoiceOption = VoiceOption(voice.name, voice.locale.toLanguageTag(), voice.quality,
        voice.isNetworkConnectionRequired, !voice.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
    fun choices(tts: TextToSpeech): List<VoiceChoice> =
        VoiceCatalog.choices(tts.voices.orEmpty().map(::option), Locale.getDefault())

    /** Only use installed, non-network English voices; gracefully fall back if the chosen voice disappears. */
    fun activate(tts: TextToSpeech, preferred: String?): String? {
        val voices = tts.voices.orEmpty()
        val choices = VoiceCatalog.choices(voices.map(::option), Locale.getDefault())
        for (choice in VoiceCatalog.ordered(choices, preferred)) {
            val voice = voices.firstOrNull { it.name == choice.option.name && option(it) == choice.option } ?: continue
            if (tts.setVoice(voice) == TextToSpeech.SUCCESS) {
                return if (preferred != null && preferred != choice.option.name)
                    "Selected voice unavailable; offline fallback: ${choice.label}"
                else "Offline voice: ${choice.label}"
            }
        }
        return null
    }
}