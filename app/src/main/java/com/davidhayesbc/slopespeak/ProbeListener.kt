package com.davidhayesbc.slopespeak

import android.app.Notification
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import android.os.Build
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class ProbeListener : NotificationListenerService() {
    override fun onListenerConnected() { ProbeState.listenerConnected = true }
    override fun onListenerDisconnected() {
        ProbeState.listenerConnected = false
        ReaderState.stop?.invoke("Notification access disconnected")
        ReaderState.clearRecent()
    }
    override fun onDestroy() {
        onListenerDisconnected()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (sbn == null || !ProbeState.listenerConnected) return
        if (sbn.packageName == packageName) {
            if (sbn.id == PROBE_ID) {
                ProbeState.probeReceived++
            }
            return
        }
        if (Build.VERSION.SDK_INT < 36) return

        val mountainSource = MountainSource.fromPackage(sbn.packageName)
        if (mountainSource != null) {
            receiveMountain(sbn, rankingMap, mountainSource)
            return
        }
        val source = MessageSource.fromPackage(sbn.packageName) ?: return
        if (!ReaderState.armed || !RuleStore.valid) return
        ReaderState.recordMessagePost(source)
        if (!ReaderState.realEnabled) return ReaderState.suppressed("Ride starting; waiting for headset route", source)
        val app = RuleStore.apps[source] ?: return ReaderState.suppressed("App settings unavailable", source)
        if (!app.enabled) return ReaderState.suppressed("App ignored", source)
        if (sbn.user != Process.myUserHandle()) return ReaderState.suppressed("Other profile ignored", source)
        val n = sbn.notification
        MessagePostGate.reject(n.category, n.visibility == Notification.VISIBILITY_SECRET,
            n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            n.flags and Notification.FLAG_ONGOING_EVENT != 0)?.let {
            return ReaderState.suppressed(it, source)
        }
        val rank = Ranking()
        if (rankingMap?.getRanking(sbn.key, rank) != true)
            return ReaderState.suppressed("Notification ranking unavailable", source)
        if (rank.importance < NotificationManager.IMPORTANCE_DEFAULT || !rank.matchesInterruptionFilter() ||
            rank.lockscreenVisibilityOverride == Notification.VISIBILITY_SECRET)
            return ReaderState.suppressed("Silent, filtered or secret notification ignored", source)
        // Shortcut or conversation-specific channel only. Never use a generic channel or ambiguous title as identity.
        val shortcut = n.shortcutId?.takeIf { it.isNotBlank() }
        val channel = if (Build.VERSION.SDK_INT >= 30) rank.channel?.conversationId?.takeIf { it.isNotBlank() } else null
        val keys = listOfNotNull(shortcut?.let { "shortcut:$it" }, channel?.let { "conversation:$it" })
            .filter { it.length <= 512 }.map { ConversationKey(source, it) }
        val stable = ReaderRules.stableKey(keys, RuleStore.rules)
        if (keys.isEmpty()) ReaderState.unidentified++
        if (stable == null && keys.isNotEmpty())
            return ReaderState.suppressed("Conflicting conversation identities", source)
        // A generic app-only brief alert is safe only if this source has no overrides.
        // The notification key is ephemeral dedupe identity, never a conversation tag.
        val key = stable ?: if (ReaderRules.unidentifiedBriefAllowed(app, RuleStore.rules, source) &&
            sbn.key.length <= 500) ConversationKey(source, "event:" + sbn.key)
            else return ReaderState.suppressed("No stable conversation ID exposed", source)
        val rule = ReaderRules.resolve(app, RuleStore.rules, RuleStore.tags, key, ReaderState.mode)
            ?: return ReaderState.suppressed("Conversation rule ignored", source)
        if (sbn.postTime <= ReaderState.enabledAt) return ReaderState.suppressed("Notification predates active rules", source)
        // Only the newest explicit MessagingStyle child, after the effective policy allows it.
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
            ?: return ReaderState.suppressed("No explicit MessagingStyle payload", source)
        val message = style.messages.lastOrNull() ?: return ReaderState.suppressed("No explicit MessagingStyle payload", source)
        if (message.dataMimeType != null || message.timestamp <= ReaderState.enabledAt)
            return ReaderState.suppressed("Old or media-only message ignored", source)
        val person = message.person ?: return ReaderState.suppressed("Outgoing or unidentified message ignored", source)
        if (person.key != null && person.key == style.user.key ||
            person.name?.toString() == style.user.name?.toString())
            return ReaderState.suppressed("Own message ignored", source)
        val phrase = ReaderRules.phrase(rule, person.name?.toString(), message.text?.toString())
            ?: return ReaderState.suppressed("Sensitive or unavailable text ignored", source)
        // Only a fresh eligible message may contribute a title; never retain the body.
        val now = System.currentTimeMillis()
        if (message.timestamp > now || now - message.timestamp > 30_000L)
            return ReaderState.suppressed("Message timestamp not fresh", source)
        if (stable != null) ReaderRules.safeAlias(style.conversationTitle?.toString() ?: person.name?.toString())?.let {
            ReaderState.observe(Candidate(key, it))
        }
        ReaderState.messageEligible++
        ReaderState.receiveMessage?.invoke(key, message.timestamp, phrase, sbn.key)
    }
    /** Mountain notifications are a distinct, opt-in pipeline; no generic message fallback. */
    private fun receiveMountain(sbn: StatusBarNotification, rankingMap: RankingMap?, source: MountainSource) {
        if (Build.VERSION.SDK_INT < 36) return
        if (!ReaderState.armed || !RuleStore.valid) return
        ReaderState.mountainReceived++
        if (!ReaderState.realEnabled) return ReaderState.suppressed("Ride starting; waiting for headset route")
        val policy = RuleStore.mountain
        if (!policy.enabled(source, ReaderState.mode)) return ReaderState.suppressed("Mountain source or mode disabled")
        if (sbn.user != Process.myUserHandle()) return ReaderState.suppressed("Other profile ignored")
        val n = sbn.notification
        if (n.visibility == Notification.VISIBILITY_SECRET ||
            n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0)
            return ReaderState.suppressed("Secret, summary or ongoing notification ignored")
        if (n.category !in listOf(null, Notification.CATEGORY_STATUS, Notification.CATEGORY_EVENT, Notification.CATEGORY_MESSAGE))
            return ReaderState.suppressed("Not a supported mountain notification category")
        val rank = Ranking()
        if (rankingMap?.getRanking(sbn.key, rank) != true)
            return ReaderState.suppressed("Notification ranking unavailable")
        if (rank.importance < NotificationManager.IMPORTANCE_DEFAULT || !rank.matchesInterruptionFilter() ||
            rank.lockscreenVisibilityOverride == Notification.VISIBILITY_SECRET)
            return ReaderState.suppressed("Silent, filtered or secret notification ignored")
        val now = System.currentTimeMillis()
        val time = if (n.`when` > 0) minOf(n.`when`, sbn.postTime) else sbn.postTime
        if (sbn.postTime <= ReaderState.enabledAt || sbn.postTime > now || n.`when` > now ||
            time <= ReaderState.enabledAt || now - time > 30_000L)
            return ReaderState.suppressed("Mountain notification timestamp not fresh")
        // Parse only the currently exposed title and full text. Never infer hidden fields.
        val extras = n.extras ?: return ReaderState.suppressed("Mountain notification has no visible text")
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val body = MountainRules.visibleBody(text, big)
            ?: return ReaderState.suppressed("Sensitive, unavailable or inconsistent mountain text ignored")
        val alert = MountainRules.classify(source, title, body)
            ?: return ReaderState.suppressed("Mountain alert format unrecognized")
        // A selected lift's muted status still matters for a later reopening.
        if (!MountainRules.observes(policy, alert, ReaderState.mode))
            return ReaderState.suppressed("Mountain lift or category filtered")
        ReaderState.receiveMountain?.invoke(alert, time, sbn.key)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && ReaderState.realEnabled &&
            (MessageSource.fromPackage(sbn.packageName) != null || MountainSource.fromPackage(sbn.packageName) != null))
            ReaderState.cancelNotification?.invoke(sbn.key)
    }
    companion object { const val PROBE_ID = 7102 }
}
