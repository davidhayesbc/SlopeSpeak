package com.davidhayesbc.slopespeak

import android.app.Notification
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat

/** Package-only discovery; no message text, sender, conversation ID or history is retained. */
object SourceDiscovery {
    var installed by mutableStateOf<List<MessageSource>>(emptyList())
        private set
    var observed by mutableStateOf<List<MessageSource>>(emptyList())
        private set

    @Suppress("DEPRECATION")
    fun refreshInstalled(context: Context) {
        val pm = context.packageManager
        // Manifest declares only known message packages, never QUERY_ALL_PACKAGES.
        val defaultSms = runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()
            ?.let { pkg -> MessageSource.forPackage(pkg, displayLabel(context, pkg)) }
        installed = (MessageSource.catalog + listOfNotNull(defaultSms)).distinctBy { it.pkg }.filter { source ->
            runCatching { pm.getApplicationInfo(source.pkg, 0).enabled }.getOrDefault(false)
        }
    }

    @Suppress("DEPRECATION")
    private fun displayLabel(context: Context, pkg: String): String? = runCatching {
        context.packageManager.getApplicationInfo(pkg, 0).loadLabel(context.packageManager).toString()
    }.getOrNull()

    /** Called only for a structurally eligible notification from the active user's
     * verified ride. Unknown sources remain ignored until explicitly enabled. */
    fun observe(context: Context, pkg: String, notification: Notification) {
        if (observed.any { it.pkg == pkg } || !isConversation(notification)) return
        val source = MessageSource.forPackage(pkg, displayLabel(context, pkg)) ?: return
        if (source !in observed) observed = (observed + source).takeLast(48)
    }

    internal fun isConversation(n: Notification): Boolean {
        if (MessagePostGate.reject(n.category, n.visibility == Notification.VISIBILITY_SECRET,
                n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                n.flags and Notification.FLAG_ONGOING_EVENT != 0) != null) return false
        return runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)?.messages?.isNotEmpty() == true
        }.getOrDefault(false)
    }

    /** Configured sources stay visible even if temporarily unavailable or uninstalled. */
    fun visible(configured: Set<MessageSource>): List<MessageSource> =
        (installed + observed + configured).distinctBy { it.pkg }
}
