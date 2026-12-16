package com.smikkelvriend.inbox.listen

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.smikkelvriend.inbox.data.Store

/** Antwoord vanuit de melding van Inbox: wordt doorgestuurd via de antwoordknop van de originele app. */
class ReplyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Store.init(context)
        val id = intent.getStringExtra(Notifier.EXTRA_CONVERSATION) ?: return
        val text = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(Notifier.KEY_REPLY)?.toString()?.trim()
        if (text.isNullOrEmpty()) return
        val action = MessageListener.actions[id]?.reply
        if (action != null && Replier.send(context, action, text)) {
            Store.saveSent(id, text)
            Store.markRead(id)
            Notifier.cancel(context, id)
        } else {
            // De melding bijwerken (anders blijft het invoerveld draaien) en laten zien dat het niet lukte.
            Notifier.show(context, id, alert = false, failed = true)
        }
    }
}
