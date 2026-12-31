package com.davidhayesbc.slopespeak

import android.content.Context
import android.media.AudioDeviceInfo
import java.security.MessageDigest

/** Remember the explicitly selected headset for convenience, not as route authorization. */
object HeadsetSetup {
    private fun prefs(context: Context) = context.getSharedPreferences("headset_setup", Context.MODE_PRIVATE)
    /** Sole connected output first; with several, prefer only a remembered exact identity. */
    fun choose(connected: List<Int>, preferred: List<Int>): Int? =
        connected.singleOrNull() ?: preferred.filter { it in connected }.distinct().singleOrNull()
    fun fingerprint(device: AudioDeviceInfo): String? =
        runCatching { fingerprint(device.type, device.address) }.getOrNull()
    fun fingerprint(type: Int, address: String?): String? {
        val id = address?.trim()?.lowercase() ?: return null
        if (id.isBlank() || id == "00:00:00:00:00:00" || id == "02:00:00:00:00:00") return null
        return MessageDigest.getInstance("SHA-256").digest("$type:$id".toByteArray())
            .joinToString("") { "%02x".format(it) }
    }
    fun preferred(context: Context, device: AudioDeviceInfo): Boolean {
        val key = fingerprint(device) ?: return false
        return prefs(context).getString("preferred", null) == key
    }
    fun remember(context: Context, device: AudioDeviceInfo) {
        fingerprint(device)?.let { prefs(context).edit().putString("preferred", it).apply() }
    }
    fun forget(context: Context) { prefs(context).edit().remove("preferred").apply() }
}