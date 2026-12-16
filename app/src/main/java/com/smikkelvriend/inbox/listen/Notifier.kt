package com.smikkelvriend.inbox.listen

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.graphics.drawable.IconCompat
import com.smikkelvriend.inbox.R
import com.smikkelvriend.inbox.data.Store
import com.smikkelvriend.inbox.ui.MainActivity

/** De meldingen van Inbox zelf: één per gesprek, met een knop om meteen te antwoorden. */
object Notifier {
    const val CHANNEL = "messages"
    const val EXTRA_CONVERSATION = "conversation"
    const val KEY_REPLY = "reply"
    private const val GROUP = "inbox_messages"

    /** Het gesprek dat nu open op het scherm staat; daarvoor komt geen melding. */
    @Volatile var openConversation: String? = null

    fun createChannel(context: Context) {
        val ch = NotificationChannel(CHANNEL, "Berichten", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Nieuwe berichten van WhatsApp, Instagram, Facebook, Signal en sms"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun id(conversationId: String) = conversationId.hashCode()

    /**
     * Toont (of werkt bij) de melding van een gesprek met de laatste berichten.
     * [alert] = false: alleen bijwerken zonder geluid, bijvoorbeeld na je eigen antwoord.
     * De toestemming voor meldingen wordt in [allowed] gecontroleerd; lint ziet dat niet door de hulpfunctie.
     */
    @android.annotation.SuppressLint("MissingPermission")
    fun show(context: Context, conversationId: String, alert: Boolean, failed: Boolean = false) {
        if (!allowed(context)) return
        if (alert && conversationId == openConversation) return
        val conv = Store.conversation(conversationId) ?: return
        val recent = Store.messages(conversationId).takeLast(8)
        if (recent.none { !it.fromMe }) return

        val me = Person.Builder().setName("Jij").build()
        val icon = conv.avatar?.let { p -> runCatching { BitmapFactory.decodeFile(p) }.getOrNull() }
        val style = NotificationCompat.MessagingStyle(me)
            .setGroupConversation(conv.isGroup)
            .setConversationTitle(if (conv.isGroup) conv.title else null)
        val people = HashMap<String, Person>()
        for (m in recent) {
            val person = if (m.fromMe) null else people.getOrPut(m.sender ?: conv.title) {
                Person.Builder().setName(m.sender ?: conv.title)
                    .apply { if (!conv.isGroup && icon != null) setIcon(IconCompat.createWithBitmap(icon)) }.build()
            }
            style.addMessage(m.text, m.time, person)
        }

        val open = PendingIntent.getActivity(
            context, id(conversationId),
            Intent(context, MainActivity::class.java).putExtra(EXTRA_CONVERSATION, conversationId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_message)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setSubText(if (failed) "Versturen mislukt, open ${conv.source.label}" else conv.source.label)
            .setColor(conv.source.color.toInt())
            .setContentIntent(open)
            .setAutoCancel(true)
            .setGroup(GROUP)
            .setOnlyAlertOnce(!alert)
            .setWhen(recent.last().time)
            .setShowWhen(true)
        icon?.let { builder.setLargeIcon(it) }

        if (MessageListener.actions[conversationId]?.reply != null) {
            val replyIntent = PendingIntent.getBroadcast(
                context, id(conversationId),
                Intent(context, ReplyReceiver::class.java).putExtra(EXTRA_CONVERSATION, conversationId),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0),
            )
            val input = RemoteInput.Builder(KEY_REPLY).setLabel("Antwoord").build()
            builder.addAction(
                NotificationCompat.Action.Builder(R.drawable.ic_stat_message, "Antwoorden", replyIntent)
                    .addRemoteInput(input)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                    .setShowsUserInterface(false)
                    .build()
            )
        }

        val nm = NotificationManagerCompat.from(context)
        runCatching {
            nm.notify(id(conversationId), builder.build())
            // Samenvatting zodat meerdere gesprekken netjes gegroepeerd worden.
            nm.notify(
                0,
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_message)
                    .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setContentText("${Store.unreadTotal()} ongelezen berichten")
                    .build(),
            )
        }
    }

    fun cancel(context: Context, conversationId: String) {
        NotificationManagerCompat.from(context).cancel(id(conversationId))
        if (Store.unreadTotal() == 0) NotificationManagerCompat.from(context).cancel(0)
    }

    fun cancelAll(context: Context) = NotificationManagerCompat.from(context).cancelAll()
}
