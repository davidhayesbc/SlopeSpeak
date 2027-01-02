package com.davidhayesbc.slopespeak

/** Source identity is the exact Android package, never a mutable display label. */
class MessageSource private constructor(val name: String, val label: String, val pkg: String) {
    override fun equals(other: Any?) = other is MessageSource && pkg == other.pkg
    override fun hashCode() = pkg.hashCode()
    override fun toString() = label

    companion object {
        val WhatsApp = MessageSource("WhatsApp", "WhatsApp", "com.whatsapp")
        val WhatsAppBusiness = MessageSource("WhatsAppBusiness", "WhatsApp Business", "com.whatsapp.w4b")
        val Messenger = MessageSource("Messenger", "Messenger", "com.facebook.orca")
        val Messages = MessageSource("Messages", "SMS / RCS", "com.google.android.apps.messaging")
        // These four preserve the previous reader's defaults and persisted IDs.
        val entries = listOf(WhatsApp, WhatsAppBusiness, Messenger, Messages)
        private fun known(pkg: String, label: String) = MessageSource(pkg, label, pkg)
        val catalog = entries + listOf(
            known("org.thoughtcrime.securesms", "Signal"),
            known("org.telegram.messenger", "Telegram"),
            known("org.telegram.messenger.web", "Telegram (direct)"),
            known("org.thunderdog.challegram", "Telegram X"),
            known("com.Slack", "Slack"),
            known("com.microsoft.teams", "Microsoft Teams"),
            known("com.discord", "Discord"),
            known("com.google.android.apps.dynamite", "Google Chat"),
            known("com.instagram.android", "Instagram"),
            known("com.snap.android", "Snapchat"),
            known("jp.naver.line.android", "LINE"),
            known("com.viber.voip", "Viber"),
            known("com.tencent.mm", "WeChat"),
            known("ch.threema.app", "Threema"),
            known("im.vector.app", "Element"),
            known("io.element.android.x", "Element X"),
            known("com.samsung.android.messaging", "Samsung Messages")
        )
        private val validPackage = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        fun fromPackage(pkg: String) = catalog.firstOrNull { it.pkg == pkg }
        fun forPackage(pkg: String, label: String? = null): MessageSource? {
            if (pkg.length > 255 || !validPackage.matches(pkg)) return null
            return fromPackage(pkg) ?: MessageSource(pkg, ReaderRules.safeAlias(label) ?: ReaderRules.safeAlias(pkg) ?: "Messaging app", pkg)
        }
        fun fromStorage(name: String, label: String? = null): MessageSource? =
            entries.firstOrNull { it.name == name } ?: forPackage(name, label)
    }
}

enum class RuleMode(val label: String) { Off("Off"), Both("Both modes"), Work("Work only"), Leisure("Leisure only") }
enum class ReadStyle(val label: String) { Brief("Brief alert"), Sender("Sender only"), Message("Short message") }

data class ConversationKey(val source: MessageSource, val id: String)
data class ConversationRule(
    val key: ConversationKey, val alias: String,
    val mode: RuleMode = RuleMode.Off, val style: ReadStyle = ReadStyle.Brief,
    val tag: ConversationTag? = null, val isGroup: Boolean = false
)

enum class ConversationTag(val label: String) { Work("Work"), Important("Important"), Muted("Muted") }

data class AppPolicy(val enabled: Boolean = true, val style: ReadStyle = ReadStyle.Brief,
    val announceGroup: Boolean = false)
fun defaultAppPolicy(source: MessageSource) = AppPolicy(enabled = source in MessageSource.entries, announceGroup =
    source == MessageSource.WhatsApp || source == MessageSource.WhatsAppBusiness)
data class TagPolicy(val mode: RuleMode, val style: ReadStyle? = null)

fun defaultTagPolicy(tag: ConversationTag): TagPolicy = when (tag) {
    ConversationTag.Work -> TagPolicy(RuleMode.Work)
    ConversationTag.Important -> TagPolicy(RuleMode.Both)
    ConversationTag.Muted -> TagPolicy(RuleMode.Off)
}
object ReaderRules {
    /** An unidentified event is only eligible for a generic brief alert if no
     * conversation restriction in this source could be bypassed. Never tag it. */
    fun unidentifiedBriefAllowed(app: AppPolicy, rules: List<ConversationRule>, source: MessageSource) =
        app.enabled && app.style == ReadStyle.Brief && rules.none { it.key.source == source }

    /** If Android supplies both identity forms, honor an existing exact rule on either.
     * Conflicting independently configured identities fail closed. */
    fun stableKey(keys: List<ConversationKey>, rules: List<ConversationRule>): ConversationKey? {
        val known = keys.filter { key -> rules.any { it.key == key } }.distinct()
        return if (known.size > 1) null else known.singleOrNull() ?: keys.firstOrNull()
    }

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

    /**
     * Source Off is a hard stop. An exact legacy/custom rule or tag always
     * overrides the source default; a denied match never falls through.
     * Work and Muted tags cannot accidentally be broadened by tag policies.
     */
    fun resolve(
        app: AppPolicy, rules: List<ConversationRule>, tags: Map<ConversationTag, TagPolicy>,
        key: ConversationKey, mode: Mode
    ): ConversationRule? {
        if (!app.enabled) return null
        val matches = rules.filter { it.key == key }
        if (matches.size > 1) return null
        val existing = matches.singleOrNull()
        val effective = if (existing == null) {
            ConversationRule(key, "", RuleMode.Both, app.style)
        } else if (existing.tag != null) {
            val tag = existing.tag
            val policy = tags[tag] ?: defaultTagPolicy(tag)
            val tagMode = when (tag) {
                ConversationTag.Muted -> RuleMode.Off
                ConversationTag.Work -> RuleMode.Work
                ConversationTag.Important -> policy.mode
            }
            existing.copy(mode = tagMode, style = policy.style ?: app.style)
        } else existing
        return allowed(listOf(effective), key, mode)
    }
    private val secret = Regex(
        """(?i)(\b(?:otp|verification|passcode|password|security code|one.time|authentication|2fa|pin|login code|sign.in code)\b|\d(?:[\s-]*\d){3,}|https?://|www\.)"""
    )
    private val placeholder = Regex(
        """(?i)^(?:\[?redacted\]?|content hidden|notification hidden|notification content hidden|sensitive notification content hidden|sensitive content hidden|new message|\d+ new messages?|message received|unlock to view)$"""
    )
    private fun safe(value: String) = value.trim().replace(Regex("""\s+"""), " ")
    fun safeAlias(value: String?): String? = value?.let { safe(it) }?.takeIf {
        it.isNotBlank() && !placeholder.matches(it) && !secret.containsMatchIn(it)
    }?.take(80)
    /** No numeric codes, links, placeholders or missing content; never reconstruct hidden text. */
    fun phrase(rule: ConversationRule, sender: String?, body: String?, groupTitle: String? = null,
        announceGroup: Boolean = false): String? {
        val text = safe(body ?: return null)
        val rawPerson = safe(sender ?: return null)
        // WhatsApp prefixes unsaved sender display names with '~'. Remove it
        // only from the spoken sender label, not group names, text or identities.
        val person = when (rule.key.source) {
            MessageSource.WhatsApp, MessageSource.WhatsAppBusiness ->
                rawPerson.trimStart { it == '~' || it.isWhitespace() }
            else -> rawPerson
        }
        if (text.isBlank() || person.isBlank() || placeholder.matches(text) ||
            secret.containsMatchIn(text) || secret.containsMatchIn(person)) return null
        // Caller supplies group context only for an explicitly titled, stable group conversation.
        // Brief alert stays app-only, and hidden/unsafe group names are omitted.
        val group = if (announceGroup) safeAlias(groupTitle)?.take(30)?.takeUnless { it.equals(person, true) } else null
        return when (rule.style) {
            ReadStyle.Brief -> "${rule.key.source.label}: new message"
            ReadStyle.Sender -> if (group == null) "${rule.key.source.label}: ${person.take(35)}"
                else "${rule.key.source.label}, $group: ${person.take(25)}"
            ReadStyle.Message -> if (group == null) "${person.take(25)}: ${text.take(78)}"
                else "$group, ${person.take(25)}: ${text.take((76 - group.length).coerceAtLeast(40))}"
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
