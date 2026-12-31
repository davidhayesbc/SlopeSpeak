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
                ReaderState.receiveProbe?.invoke(sbn.tag)
            }
            return
        }
        if (Build.VERSION.SDK_INT < 36) return

        if (!ReaderState.realEnabled || !RuleStore.valid) return
        val source = MessageSource.fromPackage(sbn.packageName) ?: return
        val app = RuleStore.apps[source] ?: return
        if (!app.enabled) return
        if (sbn.user != Process.myUserHandle()) return
        val n = sbn.notification
        if (n.category != Notification.CATEGORY_MESSAGE || n.visibility == Notification.VISIBILITY_SECRET ||
            n.flags and (Notification.FLAG_GROUP_SUMMARY or Notification.FLAG_ONGOING_EVENT) != 0) return
        val rank = Ranking()
        if (rankingMap?.getRanking(sbn.key, rank) != true ||
            rank.importance < NotificationManager.IMPORTANCE_DEFAULT ||
            !rank.matchesInterruptionFilter() ||
            rank.lockscreenVisibilityOverride == Notification.VISIBILITY_SECRET) return
        // Shortcut or conversation-specific channel only. Never use a generic channel or ambiguous title as identity.
        val shortcut = n.shortcutId?.takeIf { it.isNotBlank() }
        val channel = if (Build.VERSION.SDK_INT >= 30) rank.channel?.conversationId?.takeIf { it.isNotBlank() } else null
        val keys = listOfNotNull(shortcut?.let { "shortcut:$it" }, channel?.let { "conversation:$it" })
            .filter { it.length <= 512 }.map { ConversationKey(source, it) }
        val stable = ReaderRules.stableKey(keys, RuleStore.rules)
        if (stable == null && keys.isNotEmpty())
            return ReaderState.suppressed("Conflicting conversation identities")
        // A generic app-only brief alert is safe only if this source has no overrides.
        // The notification key is ephemeral dedupe identity, never a conversation tag.
        val key = stable ?: if (ReaderRules.unidentifiedBriefAllowed(app, RuleStore.rules, source) &&
            sbn.key.length <= 500) ConversationKey(source, "event:" + sbn.key)
            else return ReaderState.suppressed("No stable conversation ID exposed")
        val rule = ReaderRules.resolve(app, RuleStore.rules, RuleStore.tags, key, ReaderState.mode)
            ?: return ReaderState.suppressed("Conversation rule ignored")
        if (sbn.postTime <= ReaderState.enabledAt) return
        // Only the newest explicit MessagingStyle child, after the effective policy allows it.
        val style = runCatching { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) }.getOrNull()
            ?: return ReaderState.suppressed("No readable message payload")
        val message = style.messages.lastOrNull() ?: return ReaderState.suppressed("No readable message payload")
        if (message.dataMimeType != null || message.timestamp <= ReaderState.enabledAt)
            return ReaderState.suppressed("Old or media-only message ignored")
        val person = message.person ?: return ReaderState.suppressed("Outgoing or unidentified message ignored")
        if (person.key != null && person.key == style.user.key ||
            person.name?.toString() == style.user.name?.toString())
            return ReaderState.suppressed("Own message ignored")
        val phrase = ReaderRules.phrase(rule, person.name?.toString(), message.text?.toString())
            ?: return ReaderState.suppressed("Sensitive or unavailable text ignored")
        // Only a fresh eligible message may contribute a title; never retain the body.
        val now = System.currentTimeMillis()
        if (message.timestamp > now || now - message.timestamp > 30_000L) return
        if (stable == null) ReaderState.unidentified++
        else ReaderRules.safeAlias(style.conversationTitle?.toString() ?: person.name?.toString())?.let {
            ReaderState.observe(Candidate(key, it))
        }
        ReaderState.receiveMessage?.invoke(key, message.timestamp, phrase, sbn.key)
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && ReaderState.realEnabled &&
            MessageSource.fromPackage(sbn.packageName) != null)
            ReaderState.cancelNotification?.invoke(sbn.key)
    }
    companion object { const val PROBE_ID = 7102 }
}
