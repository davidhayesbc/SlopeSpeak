package com.davidhayesbc.slopespeak

import java.security.MessageDigest
import java.util.Locale

/** Legacy notification source identities are retained for domain fixtures and saved-data compatibility; the Android listener only uses the direct provider now. */
enum class MountainSource(val label: String, val pkg: String?) {
    Epic("My Epic", "com.vailresorts.epicmix"),
    PeakLive("Peak Live", "io.gonative.android.eobkdz"),
    Direct("WB live lift feed", null);
    companion object {
        fun fromPackage(pkg: String) = entries.firstOrNull { it.pkg != null && it.pkg == pkg }
    }
}

enum class AlpineLift(val label: String, vararg val aliases: String) {
    Peak("Peak Express", "peak express"),
    Harmony("Harmony 6 Express", "harmony 6 express", "harmony express"),
    Symphony("Symphony Express", "symphony express"),
    Tbars("Whistler T-bars", "whistler t-bars", "whistler t bars", "whistler t-bar"),
    Glacier("Glacier Express", "glacier express"),
    Seventh("Seventh Heaven", "seventh heaven express", "seventh heaven", "7th heaven express", "7th heaven"),
    Crystal("Crystal Ridge Express", "crystal ridge express", "crystal express"),
    Showcase("Showcase", "showcase quad", "showcase t-bar", "showcase");
}
enum class LiftStatus(val label: String) { Open("Open / reopened"), Closed("Closed"), Hold("Hold / delay") }
enum class OperationsKind(val label: String) { Operations("Mountain operations"), Zone("Alpine zones") }

data class MountainPolicy(
    val modes: Map<MountainSource, RuleMode> = MountainSource.entries.associateWith { RuleMode.Off },
    val lifts: Set<AlpineLift> = AlpineLift.entries.toSet(),
    val statuses: Set<LiftStatus> = LiftStatus.entries.toSet(),
    val operations: Set<OperationsKind> = OperationsKind.entries.toSet(),
    val pollInterval: LiftPollInterval = LiftPollInterval.Standard
) {
    fun enabled(source: MountainSource, mode: Mode): Boolean = when (modes[source] ?: RuleMode.Off) {
        RuleMode.Off -> false
        RuleMode.Both -> true
        RuleMode.Work -> mode == Mode.Work
        RuleMode.Leisure -> mode == Mode.Leisure
    }
}

sealed interface MountainAlert {
    val source: MountainSource
    val phrase: String
    data class Lift(override val source: MountainSource, val lift: AlpineLift, val status: LiftStatus) : MountainAlert {
        override val phrase: String get() = "${if (source == MountainSource.Direct) "Whistler Blackcomb" else source.label} reports ${lift.label} " + when (status) {
            LiftStatus.Open -> "open"
            LiftStatus.Closed -> "closed"
            LiftStatus.Hold -> "on hold"
        }
    }
    data class Operations(override val source: MountainSource, val kind: OperationsKind, val text: String) : MountainAlert {
        override val phrase: String get() = "${source.label}, ${kind.label}: $text"
    }
}

/**
 * Conservative notification adapter. A posted notification is not an independent
 * observation of live status. Unknown layouts are ignored until validated on a phone.
 * No account, lesson, marketing or app-wide fallback. Lift names and status must
 * be an exact, explicit report; do not interpret future, negative or mixed statements.
 */
object MountainRules {
    private fun normalized(value: String) = value.lowercase(Locale.ROOT).trim()
        .replace(Regex("""\s+"""), " ").replace(Regex("""[.!]+$"""), "")
    private val wb = Regex("""(?i)\b(?:whistler(?: blackcomb)?|blackcomb|wbops|wb ops)\b""")
    private val titlePrefixes = listOf("whistler blackcomb", "whistler", "blackcomb", "wbops", "wb ops")
    private val genericTitles = setOf("peak live", "whistler peak live", "my epic", "lift alert",
        "lift update", "lift status", "mountain alert", "mountain update", "mountain operations",
        "operations update", "alpine zone alert", "alpine zone update", "")
    private val operationTitles = mapOf("wbops" to OperationsKind.Operations, "wb ops" to OperationsKind.Operations,
        "mountain operations" to OperationsKind.Operations, "operations update" to OperationsKind.Operations,
        "whistler blackcomb operations" to OperationsKind.Operations, "whistler blackcomb mountain operations" to OperationsKind.Operations,
        "alpine zone alert" to OperationsKind.Zone, "alpine zone update" to OperationsKind.Zone)
    private val privateOrPromo = Regex("""(?i)\b(?:account|lesson|booking|payment|purchase|order|ticket|epic pass|discount|offer|sale|reservation|check.in|marketing|sign.in|password|code)\b""")
    private val liftLike = Regex("""(?i)\b(?:lift|lifts|express|chair|gondola|t.bar|t.bars|quad)\b""")
    private val statusPatterns = mapOf(
        LiftStatus.Open to "(?:(?:is |has )?(?:now )?(?:open|opened|reopened)|is now open)",
        LiftStatus.Closed to "(?:(?:is |has )?(?:now )?closed)",
        LiftStatus.Hold to "(?:(?:is )?(?:now )?(?:on hold|delayed|on standby|on wind hold|on weather hold))"
    )
    private fun withoutPrefix(value: String): String {
        for (prefix in titlePrefixes) {
            if (value == prefix) return ""
            val re = Regex("^" + Regex.escape(prefix) + """\s*[:|–—-]\s*""")
            if (re.containsMatchIn(value)) return value.replaceFirst(re, "")
        }
        return value
    }
    private fun exactLift(value: String): Pair<AlpineLift, LiftStatus>? {
        val input = withoutPrefix(normalized(value))
        return AlpineLift.entries.firstNotNullOfOrNull { lift ->
            statusPatterns.entries.firstOrNull { (_, status) ->
                lift.aliases.any { alias -> Regex("^" + Regex.escape(alias) + """\s*[:–—-]?\s+""" + status + "$").matches(input) }
            }?.let { lift to it.key }
        }
    }
    private fun containsKnownLift(value: String): Boolean = AlpineLift.entries.any { lift ->
        lift.aliases.any { alias -> Regex("""\b""" + Regex.escape(alias) + """\b""").containsMatchIn(value) }
    }
    /** Expanded text may extend a compact preview, but must not contradict it.
     * Missing/redacted compact fields are never reconstructed from hidden content. */
    fun visibleBody(compact: String?, expanded: String?): String? {
        if (compact == null || compact.length > 512 || ReaderRules.safeAlias(compact) == null) return null
        if (expanded == null) return compact
        if (expanded.length > 512 || ReaderRules.safeAlias(expanded) == null) return null
        val short = compact.trim()
        val full = expanded.trim()
        if (short == full) return full
        val prefix = when {
            short.endsWith("…") -> short.dropLast(1).trimEnd()
            short.endsWith("...") -> short.dropLast(3).trimEnd()
            else -> return null
        }
        if (prefix.length >= 8 && full.startsWith(prefix)) return full
        return null
    }
    fun classify(source: MountainSource, title: String?, body: String?): MountainAlert? {
        if (source.pkg == null) return null // Direct sources never originate in notifications.
        // Reject hidden, empty, credential-like and oversized payloads before parsing.
        if (title == null || body == null || title.length > 160 || body.length > 512) return null
        if (ReaderRules.safeAlias(title) == null || ReaderRules.safeAlias(body) == null) return null
        if (privateOrPromo.containsMatchIn(title) || privateOrPromo.containsMatchIn(body)) return null
        // My Epic serves many resorts; require explicit Whistler/Blackcomb context.
        if (source == MountainSource.Epic && !wb.containsMatchIn(title) && !wb.containsMatchIn(body)) return null
        val t = normalized(title)
        val b = normalized(body)
        val strippedTitle = withoutPrefix(t)
        val exactBody = exactLift(b)
        val exactTitle = exactLift(t)
        val combined = exactLift("$t $b")
        val lift = when {
            exactTitle != null && exactBody == exactTitle -> exactTitle
            exactTitle != null -> null // Never trust a title if body is ambiguous/conflicting.
            exactBody != null && (strippedTitle in genericTitles || t in operationTitles) -> exactBody
            combined != null -> combined
            else -> null
        }
        if (lift != null) return MountainAlert.Lift(source, lift.first, lift.second)
        // Do not allow a rejected/unselected lift update to fall through to ops.
        val joined = "$t $b"
        if (containsKnownLift(joined) || liftLike.containsMatchIn(joined)) return null
        val kind = operationTitles[t] ?: operationTitles[strippedTitle] ?: return null
        val clean = body.trim().replace(Regex("""\s+"""), " ")
        // Relay the source's short complete text, never truncate a fact or read long unvalidated messages.
        if (clean.length > 78) return null
        return MountainAlert.Operations(source, kind, clean)
    }
    /** Selected lift states are observed even when their announcements are muted. */
    fun observes(policy: MountainPolicy, alert: MountainAlert, mode: Mode): Boolean =
        policy.enabled(alert.source, mode) && when (alert) {
            is MountainAlert.Lift -> alert.lift in policy.lifts
            is MountainAlert.Operations -> alert.kind in policy.operations
        }

    fun allowed(policy: MountainPolicy, alert: MountainAlert, mode: Mode): Boolean =
        observes(policy, alert, mode) && (alert !is MountainAlert.Lift || alert.status in policy.statuses)
}

/** RAM-only per-ride dedupe. Same lift/status across sources is one announcement.
 * A fresh different explicit status is eligible; outdated/repeated reports are not.
 * Operations fingerprints are content hashes, not stored text, and bounded. */
class FreshMountainAlerts(private val maxAgeMs: Long = 30_000, private val maxOperations: Int = 128) {
    private val last = mutableMapOf<AlpineLift, Pair<Long, LiftStatus>>()
    private val operations = mutableSetOf<String>()
    fun accept(alert: MountainAlert, time: Long, armedAt: Long, now: Long): Boolean {
        if (time <= armedAt || time > now || now - time > maxAgeMs) return false
        return when (alert) {
            is MountainAlert.Lift -> {
                val prior = last[alert.lift]
                if (prior != null && time <= prior.first) false
                else {
                    last[alert.lift] = time to alert.status
                    prior?.second != alert.status
                }
            }
            is MountainAlert.Operations -> {
                val hash = MessageDigest.getInstance("SHA-256")
                    .digest((alert.kind.name + ":" + alert.text.lowercase(Locale.ROOT)).toByteArray())
                    .joinToString("") { "%02x".format(it) }
                operations.size < maxOperations && operations.add(hash)
            }
        }
    }
    /**
     * Observe the eligible explicit report before applying the speech-state filter.
     * A muted transition invalidates older speech for its lift but never queues itself.
     * Both callbacks run only after source, mode, lift/category and freshness checks.
     */
    fun receive(policy: MountainPolicy, alert: MountainAlert, mode: Mode, time: Long, armedAt: Long,
        now: Long, supersede: (AlpineLift) -> Unit, announce: () -> Unit): MountainDelivery {
        if (!MountainRules.observes(policy, alert, mode)) return MountainDelivery.Filtered
        if (!accept(alert, time, armedAt, now)) return MountainDelivery.DuplicateOrStale
        if (alert is MountainAlert.Lift) supersede(alert.lift)
        if (!MountainRules.allowed(policy, alert, mode)) return MountainDelivery.SilentTransition
        announce()
        return MountainDelivery.Announce
    }

    fun clear() { last.clear(); operations.clear() }
}

enum class MountainDelivery { Filtered, DuplicateOrStale, SilentTransition, Announce }
