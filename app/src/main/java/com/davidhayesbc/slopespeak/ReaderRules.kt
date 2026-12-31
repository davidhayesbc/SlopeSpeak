package com.davidhayesbc.slopespeak

enum class MessageSource(val label: String, val pkg: String) {
    WhatsApp("WhatsApp", "com.whatsapp"),
    WhatsAppBusiness("WhatsApp Business", "com.whatsapp.w4b"),
    Messenger("Messenger", "com.facebook.orca"),
    Messages("SMS / RCS", "com.google.android.apps.messaging");
    companion object {
        fun fromPackage(pkg: String) = entries.firstOrNull { it.pkg == pkg }
    }
}

enum class RuleMode(val label: String) { Off("Off"), Both("Both modes"), Work("Work only"), Leisure("Leisure only") }
enum class ReadStyle(val label: String) { Brief("Brief alert"), Sender("Sender only"), Message("Short message") }

data class ConversationKey(val source: MessageSource, val id: String)
data class ConversationRule(
    val key: ConversationKey, val alias: String,
    val mode: RuleMode = RuleMode.Off, val style: ReadStyle = ReadStyle.Brief
)

object ReaderRules {
    /** Exactly one selected conversation; duplicate/conflicting configuration fails closed. */
    fun allowed(rules: List<ConversationRule>, key: ConversationKey, mode: Mode): ConversationRule? =
        rules.filter { it.key == key }.singleOrNull()?.takeIf {
            when (it.mode) {
                RuleMode.Both -> true
                RuleMode.Work -> mode == Mode.Work
                RuleMode.Leisure -> mode == Mode.Leisure
                RuleMode.Off -> false
            }
        }

    private val secret = Regex(
        """(?i)(\b(?:otp|verification|passcode|password|security code|one.time|authentication|2fa|pin|login code|sign.in code)\b|\d(?:[\s-]*\d){3,}|https?://|www\.)"""
    )
    private val placeholder = Regex(
        """(?i)^(?:\[?redacted\]?|content hidden|notification hidden|notification content hidden|sensitive notification content hidden|sensitive content hidden|new message|\d+ new messages?|message received|unlock to view)$"""
    )
    private fun safe(value: String) = value.trim().replace(Regex("""\s+"""), " ")
    /** No numeric codes, links, placeholders or missing content; never reconstruct hidden text. */
    fun phrase(rule: ConversationRule, sender: String?, body: String?): String? {
        val text = safe(body ?: return null)
        val person = safe(sender ?: return null)
        if (text.isBlank() || person.isBlank() || placeholder.matches(text) ||
            secret.containsMatchIn(text) || secret.containsMatchIn(person)) return null
        return when (rule.style) {
            ReadStyle.Brief -> "${rule.key.source.label}: new message"
            ReadStyle.Sender -> "${rule.key.source.label}: ${person.take(35)}"
            ReadStyle.Message -> "${person.take(25)}: ${text.take(78)}"
        }
    }
}

/** Timestamp de-dup gate. No raw body or contact metadata is stored here. */
class FreshEvents(private val maxEntries: Int = 128, private val maxAgeMs: Long = 30_000) {
    private val latest = linkedMapOf<ConversationKey, Long>()
    fun accept(key: ConversationKey, timestamp: Long, armedAt: Long, now: Long): Boolean {
        if (timestamp <= armedAt || timestamp > now || now - timestamp > maxAgeMs ||
            timestamp <= (latest[key] ?: Long.MIN_VALUE)) return false
        // Fail closed if a session sees too many distinct conversations.
        if (key !in latest && latest.size >= maxEntries) return false
        latest[key] = timestamp
        return true
    }
    fun clear() = latest.clear()
}
