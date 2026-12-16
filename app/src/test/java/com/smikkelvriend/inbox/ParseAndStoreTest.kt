package com.smikkelvriend.inbox

import android.app.Notification
import android.content.Context
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import com.smikkelvriend.inbox.data.Source
import com.smikkelvriend.inbox.data.Store
import com.smikkelvriend.inbox.listen.Parsed
import com.smikkelvriend.inbox.listen.Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bootst meldingen van echte apps na en controleert wat er in de inbox komt. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class ParseAndStoreTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val me = Person.Builder().setName("Jij").setKey("me").build()

    @Before fun setUp() {
        Store.init(ctx)
        Store.deleteAll()
    }

    private fun replyAction(): NotificationCompat.Action {
        val pi = android.app.PendingIntent.getBroadcast(ctx, 0, android.content.Intent("x"), android.app.PendingIntent.FLAG_MUTABLE)
        return NotificationCompat.Action.Builder(0, "Reply", pi)
            .addRemoteInput(RemoteInput.Builder("reply_text").setLabel("Reply").build()).build()
    }

    private fun sbn(pkg: String, n: Notification, id: Int = 1, time: Long = System.currentTimeMillis()) =
        StatusBarNotification(pkg, pkg, id, null, 1000, 0, 0, n, Process.myUserHandle(), time)

    private fun chat(pkg: String, contact: String, vararg msgs: Triple<String, Long, Boolean>, group: String? = null,
                     reply: Boolean = true): Notification {
        val style = NotificationCompat.MessagingStyle(me)
        if (group != null) style.setConversationTitle(group).setGroupConversation(true)
        msgs.forEach { (text, t, mine) ->
            style.addMessage(text, t, if (mine) null else Person.Builder().setName(if (group != null) text.substringBefore(":") else contact).build())
        }
        return NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(group ?: contact).setContentText(msgs.last().first)
            .setStyle(style).apply { if (reply) addAction(replyAction()) }.build()
    }

    private fun save(p: Parsed) = Store.save(p.conversationId, p.pkg, p.source, p.title, p.isGroup, null, p.messages)

    @Test fun whatsappMessagesAreStoredOnceEvenWhenRepeated() {
        val t = 1_700_000_000_000
        val first = Parser.parse(ctx, sbn("com.whatsapp", chat("com.whatsapp", "Jan", Triple("Hoi", t, false))))!!
        assertEquals(Source.WHATSAPP, first.source)
        assertEquals("Jan", first.title)
        assertNotNull(first.reply)
        assertEquals(1, save(first).size)

        // WhatsApp zet bij het tweede bericht het eerste opnieuw in de melding.
        val second = Parser.parse(ctx, sbn("com.whatsapp", chat("com.whatsapp", "Jan",
            Triple("Hoi", t, false), Triple("Hoe gaat het?", t + 5000, false))))!!
        assertEquals(first.conversationId, second.conversationId)
        assertEquals(listOf("Hoe gaat het?"), save(second).map { it.text })

        // Dezelfde melding nog een keer (bijv. na herstart van de luisteraar): niets nieuws.
        assertTrue(save(second).isEmpty())

        val msgs = Store.messages(first.conversationId)
        assertEquals(listOf("Hoi", "Hoe gaat het?"), msgs.map { it.text })
        val conv = Store.conversation(first.conversationId)!!
        assertEquals(2, conv.unread)
        assertEquals("Hoe gaat het?", conv.lastText)
    }

    @Test fun ownReplyIsNotDuplicated() {
        val t = System.currentTimeMillis() - 60_000
        val p = Parser.parse(ctx, sbn("org.thoughtcrime.securesms", chat("org.thoughtcrime.securesms", "Sanne", Triple("Eten?", t, false))))!!
        assertEquals(Source.SIGNAL, p.source)
        save(p)
        Store.saveSent(p.conversationId, "Ja, om 6 uur")
        // De app zet je antwoord daarna zelf ook in de melding.
        val echo = Parser.parse(ctx, sbn("org.thoughtcrime.securesms", chat("org.thoughtcrime.securesms", "Sanne",
            Triple("Eten?", t, false), Triple("Ja, om 6 uur", System.currentTimeMillis() + 800, true))))!!
        assertTrue(save(echo).isEmpty())
        val msgs = Store.messages(p.conversationId)
        assertEquals(listOf("Eten?", "Ja, om 6 uur"), msgs.map { it.text })
        assertEquals(listOf(false, true), msgs.map { it.fromMe })
    }

    @Test fun groupChatKeepsSenders() {
        val t = 1_700_000_000_000
        val p = Parser.parse(ctx, sbn("com.whatsapp", chat("com.whatsapp", "", Triple("Piet: kom je?", t, false),
            Triple("Kees: ik ben er", t + 1, false), group = "Voetbal")))!!
        assertTrue(p.isGroup)
        assertEquals("Voetbal", p.title)
        save(p)
        assertEquals(listOf("Piet", "Kees"), Store.messages(p.conversationId).map { it.sender })
    }

    @Test fun plainSmsNotificationWithoutHistory() {
        val n = NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("+31 6 12345678").setContentText("Je code is 1234").build()
        val p = Parser.parse(ctx, sbn("com.google.android.apps.messaging", n, time = 1000))!!
        assertEquals(Source.SMS, p.source)
        assertNull(p.reply)
        assertEquals(1, save(p).size)
        // Dezelfde melding opnieuw gepost met een andere tijd: geen tweede bericht.
        val again = Parser.parse(ctx, sbn("com.google.android.apps.messaging", n, time = 9000))!!
        assertTrue(save(again).isEmpty())
        assertEquals(1, Store.messages(p.conversationId).size)
    }

    @Test fun ignoresSummariesOngoingAndOtherApps() {
        val summary = NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("WhatsApp").setContentText("5 berichten uit 2 chats").setGroup("g").setGroupSummary(true).build()
        assertNull(Parser.parse(ctx, sbn("com.whatsapp", summary)))

        val ongoing = NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("WhatsApp Web").setContentText("actief").setOngoing(true).build()
        assertNull(Parser.parse(ctx, sbn("com.whatsapp", ongoing)))

        val noise = NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("WhatsApp").setContentText("Checking for new messages").build()
        assertNull(Parser.parse(ctx, sbn("com.whatsapp", noise)))

        val like = NotificationCompat.Builder(ctx, "c").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Instagram").setContentText("sanne vindt je foto leuk").setCategory(NotificationCompat.CATEGORY_SOCIAL).build()
        assertNull(Parser.parse(ctx, sbn("com.instagram.android", like)))

        val other = chat("com.spotify.music", "Spotify", Triple("Nieuw album", 1L, false))
        assertNull(Parser.parse(ctx, sbn("com.spotify.music", other)))
    }

    @Test fun conversationsAreSeparatedPerApp() {
        val t = 1_700_000_000_000
        val wa = Parser.parse(ctx, sbn("com.whatsapp", chat("com.whatsapp", "Jan", Triple("Hoi", t, false))))!!
        val ig = Parser.parse(ctx, sbn("com.instagram.android", chat("com.instagram.android", "Jan", Triple("Hoi", t, false))))!!
        assertFalse(wa.conversationId == ig.conversationId)
        save(wa); save(ig)
        assertEquals(2, Store.conversations().size)
        Store.markRead(wa.conversationId)
        assertEquals(1, Store.unreadTotal())
        Store.deleteConversation(ig.conversationId)
        assertEquals(1, Store.conversations().size)
    }
}
