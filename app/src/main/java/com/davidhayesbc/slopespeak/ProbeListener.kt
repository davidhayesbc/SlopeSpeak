package com.davidhayesbc.slopespeak

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** M0 only observes our own synthetic fixture. No real notifications are parsed or retained. */
class ProbeListener : NotificationListenerService() {
    override fun onListenerConnected() { ProbeState.listenerConnected = true }
    override fun onListenerDisconnected() { ProbeState.listenerConnected = false }
    override fun onDestroy() {
        ProbeState.listenerConnected = false
        super.onDestroy()
    }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName == packageName && sbn.id == PROBE_ID && ProbeState.listenerConnected) {
            ProbeState.probeReceived++
        }
    }
    companion object { const val PROBE_ID = 7102 }
}
