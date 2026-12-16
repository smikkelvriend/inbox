package com.smikkelvriend.inbox.data

import java.security.MessageDigest

/**
 * Regels om dubbele berichten te voorkomen. Apps zetten bij elke nieuwe melding het hele gesprek
 * opnieuw in de melding, dus hetzelfde bericht komt vaak meerdere keren binnen.
 */
object Dedup {
    /** Hoe ver een bericht dat je zelf vanuit Inbox stuurde en de kopie die de app terugzet in tijd uit elkaar mogen liggen. */
    const val OWN_ECHO_WINDOW_MS = 5 * 60 * 1000L

    fun key(conversationId: String, sender: String?, time: Long, text: String): String {
        val raw = "$conversationId\u0000${sender ?: ""}\u0000$time\u0000$text"
        val d = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return d.joinToString("") { "%02x".format(it) }.take(40)
    }

    /** Is [text] van jou de terugkoppeling van een bericht dat je al via Inbox verstuurde? */
    fun isOwnEcho(text: String, time: Long, sentByInbox: List<Pair<String, Long>>): Boolean =
        sentByInbox.any { (t, at) -> t.trim() == text.trim() && kotlin.math.abs(at - time) <= OWN_ECHO_WINDOW_MS }

    /**
     * Voor meldingen zonder berichtgeschiedenis (geen exacte tijd per bericht): een melding die
     * bijgewerkt wordt met dezelfde tekst is geen nieuw bericht.
     */
    fun isRepeat(sender: String?, text: String, last: Pair<String?, String>?): Boolean =
        last != null && last.first == sender && last.second == text
}
