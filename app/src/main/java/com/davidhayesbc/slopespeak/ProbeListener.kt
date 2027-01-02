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
        val groupTitle = if (stable != null && style.isGroupConversation)
            ReaderRules.safeAlias(style.conversationTitle?.toString()) else null
        val phrase = ReaderRules.phrase(rule, person.name?.toString(), message.text?.toString(),
            groupTitle = groupTitle, announceGroup = app.announceGroup)
            ?: return ReaderState.suppressed("Sensitive or unavailable text ignored", source)
        // Only a fresh eligible message may contribute a title; never retain the body.
        val now = System.currentTimeMillis()
        if (message.timestamp > now || now - message.timestamp > 30_000L)
            return ReaderState.suppressed("Message timestamp not fresh", source)
        if (stable != null) {
            val alias = if (style.isGroupConversation) groupTitle else ReaderRules.safeAlias(person.name?.toString())
            alias?.let { ReaderState.observe(Candidate(key, it, isGroup = style.isGroupConversation)) }
        }
        ReaderState.messageEligible++
        ReaderState.receiveMessage?.invoke(key, message.timestamp, phrase, sbn.key)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && ReaderState.realEnabled &&
            MessageSource.fromPackage(sbn.packageName) != null)
            ReaderState.cancelNotification?.invoke(sbn.key)
    }
    companion object { const val PROBE_ID = 7102 }
}
