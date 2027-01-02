package com.davidhayesbc.slopespeak

import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class MessagePostAndroidTest {
    @Test fun uncategorisedChatStillRequiresRealMessagingStyle() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val self = Person.Builder().setName("Self").setKey("synthetic-self").build()
        val sender = Person.Builder().setName("Example sender").setKey("synthetic-sender").build()
        val style = NotificationCompat.MessagingStyle(self)
            .setGroupConversation(true).setConversationTitle("Synthetic group").addMessage("Harmless test message", System.currentTimeMillis(), sender)
        val chat = NotificationCompat.Builder(context, "synthetic")
            .setSmallIcon(R.drawable.ic_slopespeak).setStyle(style).build()
        chat.category = null
        assertNull(MessagePostGate.reject(chat.category, false, false, false))
        assertEquals("Harmless test message", NotificationCompat.MessagingStyle
            .extractMessagingStyleFromNotification(chat)?.messages?.lastOrNull()?.text?.toString())
                val extracted = requireNotNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(chat))
        assertTrue(extracted.isGroupConversation)
        assertEquals("Synthetic group", extracted.conversationTitle?.toString())
        val plain = NotificationCompat.Builder(context, "synthetic")
            .setSmallIcon(R.drawable.ic_slopespeak).setContentText("Harmless service notice").build()
        assertNull(NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(plain))
        assertTrue(SourceDiscovery.isConversation(chat))
        assertFalse(SourceDiscovery.isConversation(plain))
        chat.visibility = android.app.Notification.VISIBILITY_SECRET
        assertFalse(SourceDiscovery.isConversation(chat))
        chat.visibility = android.app.Notification.VISIBILITY_PRIVATE
        chat.flags = chat.flags or android.app.Notification.FLAG_GROUP_SUMMARY
        assertFalse(SourceDiscovery.isConversation(chat))
        chat.flags = chat.flags and android.app.Notification.FLAG_GROUP_SUMMARY.inv()
        chat.flags = chat.flags or android.app.Notification.FLAG_ONGOING_EVENT
        assertFalse(SourceDiscovery.isConversation(chat))
    }
}