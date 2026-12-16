package com.smikkelvriend.inbox.listen

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.toBitmap
import com.smikkelvriend.inbox.data.Incoming
import com.smikkelvriend.inbox.data.Source
import java.security.MessageDigest

/** Wat we uit één melding halen. */
data class Parsed(
    val conversationId: String,
    val pkg: String,
    val source: Source,
    val title: String,
    val isGroup: Boolean,
    val avatar: Bitmap?,
    val messages: List<Incoming>,
    val reply: NotificationCompat.Action?,
    val open: android.app.PendingIntent?,
)

object Parser {
    /** Teksten van meldingen die geen bericht zijn. */
    private val noise = listOf(
        "checking for new messages", "berichten controleren", "nieuwe berichten controleren",
        "whatsapp web is", "backup in progress", "back-up wordt", "is typing", "is aan het typen",
    )

    fun parse(context: Context, sbn: StatusBarNotification): Parsed? {
        val source = Source.of(context, sbn.packageName) ?: return null
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        if (n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_PROGRESS ||
            n.category == Notification.CATEGORY_SERVICE) return null

        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val title = (extras.getCharSequence(Notification.EXTRA_TITLE) ?: "").toString().trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT) ?: "").toString().trim()

        val convTitle = style?.conversationTitle?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val isGroup = style?.isGroupConversation ?: extras.getBoolean("android.isGroupConversation") // Notification.EXTRA_IS_GROUP_CONVERSATION (API 28)
        val name = cleanTitle(convTitle ?: title)
        if (name.isEmpty()) return null

        val messages = if (style != null && style.messages.isNotEmpty()) {
            style.messages.mapNotNull { m ->
                val body = m.text?.toString()?.trim().orEmpty()
                if (body.isEmpty()) return@mapNotNull null
                val person = m.person
                val fromMe = person == null || (style.user.key != null && person.key == style.user.key) ||
                    (person.name != null && person.name == style.user.name)
                Incoming(
                    sender = if (fromMe) null else person?.name?.toString(),
                    text = body, time = m.timestamp, fromMe = fromMe, exactTime = true,
                )
            }
        } else {
            if (text.isEmpty() || isNoise(text) || isNoise(title)) return null
            listOf(Incoming(sender = name, text = text, time = sbn.postTime, fromMe = false, exactTime = false))
        }
        if (messages.isEmpty()) return null

        val actions = (0 until NotificationCompat.getActionCount(n)).mapNotNull { NotificationCompat.getAction(n, it) }
        val reply = actions.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }

        // Alleen echte berichten: geen likes, reacties, verjaardagen of "iemand heeft een verhaal geplaatst".
        if (!isMessage(source, style != null, n.category, reply != null)) return null

        val key = n.shortcutId?.takeIf { it.isNotEmpty() } ?: name
        val conversationId = idOf(sbn.packageName, key)

        return Parsed(
            conversationId = conversationId, pkg = sbn.packageName, source = source, title = name,
            isGroup = isGroup, avatar = avatar(context, n, style), messages = messages,
            reply = reply, open = n.contentIntent,
        )
    }

    /** "Jan (3 berichten)" -> "Jan". */
    fun cleanTitle(t: String): String =
        t.replace(Regex("""\s*\(\d+\s+(berichten|messages|nieuwe berichten|new messages)\)\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\d+\s+(berichten|messages)\s+van\s+""", RegexOption.IGNORE_CASE), "")
            .trim()

    fun isMessage(source: Source, messagingStyle: Boolean, category: String?, canReply: Boolean): Boolean =
        source == Source.SMS || messagingStyle || canReply || category == Notification.CATEGORY_MESSAGE

    fun isNoise(s: String): Boolean = noise.any { s.lowercase().contains(it) }

    fun idOf(pkg: String, key: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest("$pkg|$key".toByteArray())
        return d.joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun avatar(context: Context, n: Notification, style: NotificationCompat.MessagingStyle?): Bitmap? = runCatching {
        val icon: Icon? = n.getLargeIcon()
        icon?.loadDrawable(context)?.toBitmap(192, 192)
            ?: style?.messages?.lastOrNull { it.person?.icon != null }?.person?.icon
                ?.loadDrawable(context)?.toBitmap(192, 192)
    }.getOrNull()
}

/** Vult het antwoord in en stuurt het via de beantwoord-knop van de melding, net als vanuit het meldingenpaneel. */
object Replier {
    fun send(context: Context, action: NotificationCompat.Action, text: String): Boolean = runCatching {
        val inputs = action.remoteInputs ?: return false
        val intent = android.content.Intent()
        val results = android.os.Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        RemoteInput.addResultsToIntent(inputs, intent, results)
        action.actionIntent?.send(context, 0, intent) ?: return false
        true
    }.getOrDefault(false)
}
