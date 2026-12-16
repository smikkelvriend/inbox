package com.smikkelvriend.inbox.listen

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.smikkelvriend.inbox.data.Prefs
import com.smikkelvriend.inbox.data.Store
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Leest de meldingen van WhatsApp, Instagram, Facebook/Messenger en sms. Android geeft deze service
 * alleen meldingen als jij de app "toegang tot meldingen" geeft; er wordt niets gekoppeld of ingelogd.
 */
class MessageListener : NotificationListenerService() {

    override fun onListenerConnected() {
        Store.init(this)
        connected.value = true
        // Wat al in het meldingenpaneel staat meteen inlezen, zodat je ook daarop kunt antwoorden.
        runCatching { activeNotifications?.forEach { handle(it) } }
    }

    override fun onListenerDisconnected() {
        connected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        // Als Inbox de melding zelf weghaalt (REASON_LISTENER_CANCEL) blijft de antwoordknop bruikbaar.
        // Haalt de app hem zelf weg (bijvoorbeeld omdat je het gesprek daar gelezen hebt), dan vervalt hij.
        if (reason == REASON_LISTENER_CANCEL || reason == REASON_SNOOZED) return
        if (actions.entries.removeIf { it.value.notificationKey == sbn.key }) actionsChanged.value++
    }

    private fun handle(sbn: StatusBarNotification) {
        val p = runCatching { Parser.parse(this, sbn) }.getOrNull() ?: return
        val added = Store.save(p.conversationId, p.pkg, p.source, p.title, p.isGroup, p.avatar, p.messages)
        // Een melding zonder antwoordknop (bijv. een update van dezelfde melding) laat een eerdere knop staan.
        val previous = actions[p.conversationId]
        actions[p.conversationId] = Actions(sbn.key, p.reply ?: previous?.reply, p.open ?: previous?.open)
        actionsChanged.value++

        if (Notifier.openConversation == p.conversationId) Store.markRead(p.conversationId)
        if (Prefs.hideOriginals(this)) {
            runCatching { cancelNotification(sbn.key) }
            if (added.isNotEmpty()) Notifier.show(this, p.conversationId, alert = true)
        }
    }

    data class Actions(
        val notificationKey: String,
        val reply: NotificationCompat.Action?,
        val open: android.app.PendingIntent?,
    )

    companion object {
        /**
         * De antwoordknoppen per gesprek. Ze staan alleen in het geheugen: Android laat ze niet opslaan,
         * en ze gelden zolang de melding van de app er is.
         */
        val actions = ConcurrentHashMap<String, Actions>()
        val actionsChanged = MutableStateFlow(0)
        val connected = MutableStateFlow(false)

        fun hasAccess(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
            val me = ComponentName(context, MessageListener::class.java)
            return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
        }

        fun requestRebind(context: Context) {
            runCatching { requestRebind(ComponentName(context, MessageListener::class.java)) }
        }

        val isConnected: StateFlow<Boolean> get() = connected
    }
}
