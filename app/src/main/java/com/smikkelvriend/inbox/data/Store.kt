package com.smikkelvriend.inbox.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** Eén bericht zoals het uit een melding gehaald is. */
data class Incoming(
    val sender: String?, // null = jij
    val text: String,
    val time: Long,
    val fromMe: Boolean,
    val exactTime: Boolean, // true als de app de tijd per bericht meegeeft (MessagingStyle)
)

/**
 * De lokale database. Alles staat in de privé-opslag van de app op je telefoon; niets gaat naar een server
 * en de app doet niet mee aan cloudback-ups (zie AndroidManifest).
 */
object Store {
    private lateinit var db: SQLiteDatabase
    private lateinit var avatarDir: File
    private val _changes = MutableStateFlow(0L)

    /** Telt op bij elke wijziging, zodat het scherm weet dat het opnieuw moet laden. */
    val changes: StateFlow<Long> get() = _changes

    fun init(context: Context) {
        if (::db.isInitialized) return
        db = Helper(context.applicationContext).writableDatabase
        avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }
    }

    private fun changed() { _changes.value = _changes.value + 1 }

    @Synchronized
    fun save(
        conversationId: String,
        pkg: String,
        source: Source,
        title: String,
        isGroup: Boolean,
        avatar: Bitmap?,
        messages: List<Incoming>,
    ): List<Incoming> {
        val added = mutableListOf<Incoming>()
        db.beginTransaction()
        try {
            val avatarPath = avatar?.let { saveAvatar(conversationId, it) }
            val cv = ContentValues().apply {
                put("id", conversationId); put("pkg", pkg); put("source", source.name)
                put("title", title); put("is_group", if (isGroup) 1 else 0)
                if (avatarPath != null) put("avatar", avatarPath)
            }
            if (db.update("conversation", cv, "id = ?", arrayOf(conversationId)) == 0) {
                cv.put("unread", 0)
                db.insert("conversation", null, cv)
            }

            val sentByInbox = recentSentByInbox(conversationId)
            var newIncoming = 0
            for (m in messages) {
                if (m.text.isBlank()) continue
                if (m.fromMe && Dedup.isOwnEcho(m.text, m.time, sentByInbox)) continue
                if (!m.exactTime && Dedup.isRepeat(m.sender, m.text, lastMessage(conversationId))) continue
                val key = if (m.exactTime) Dedup.key(conversationId, m.sender, m.time, m.text)
                          else Dedup.key(conversationId, m.sender, m.time / 1000, m.text)
                val row = ContentValues().apply {
                    put("conversation_id", conversationId); put("sender", m.sender); put("text", m.text)
                    put("time", m.time); put("from_me", if (m.fromMe) 1 else 0); put("via_inbox", 0); put("key", key)
                }
                if (db.insertWithOnConflict("message", null, row, SQLiteDatabase.CONFLICT_IGNORE) != -1L) {
                    if (!m.fromMe) { newIncoming++; added += m }
                }
            }
            if (newIncoming > 0) {
                db.execSQL("UPDATE conversation SET unread = unread + ? WHERE id = ?", arrayOf<Any>(newIncoming, conversationId))
            }
            refreshLast(conversationId)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
        return added
    }

    /** Hoeveel ongelezen berichten er in totaal zijn, voor de melding. */
    fun unreadTotal(): Int =
        db.rawQuery("SELECT COALESCE(SUM(unread), 0) FROM conversation", null).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }

    /** Een bericht dat je in Inbox verstuurde. */
    @Synchronized
    fun saveSent(conversationId: String, text: String) {
        val now = System.currentTimeMillis()
        db.insert("message", null, ContentValues().apply {
            put("conversation_id", conversationId); put("text", text); put("time", now)
            put("from_me", 1); put("via_inbox", 1); put("key", Dedup.key(conversationId, null, now, "inbox:$text"))
        })
        refreshLast(conversationId)
        changed()
    }

    @Synchronized
    fun markRead(conversationId: String) {
        db.execSQL("UPDATE conversation SET unread = 0 WHERE id = ? AND unread > 0", arrayOf(conversationId))
        changed()
    }

    @Synchronized
    fun deleteConversation(conversationId: String) {
        db.delete("message", "conversation_id = ?", arrayOf(conversationId))
        db.delete("conversation", "id = ?", arrayOf(conversationId))
        File(avatarDir, "$conversationId.png").delete()
        changed()
    }

    @Synchronized
    fun deleteAll() {
        db.delete("message", null, null)
        db.delete("conversation", null, null)
        avatarDir.listFiles()?.forEach { it.delete() }
        changed()
    }

    fun conversations(): List<Conversation> =
        db.rawQuery(
            "SELECT id, pkg, source, title, is_group, last_time, last_text, last_from_me, unread, avatar " +
                "FROM conversation WHERE last_time IS NOT NULL ORDER BY last_time DESC", null,
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Conversation(
                        id = c.getString(0), pkg = c.getString(1),
                        source = runCatching { Source.valueOf(c.getString(2)) }.getOrDefault(Source.SMS),
                        title = c.getString(3), isGroup = c.getInt(4) == 1, lastTime = c.getLong(5),
                        lastText = c.getString(6) ?: "", lastFromMe = c.getInt(7) == 1, unread = c.getInt(8),
                        avatar = c.getString(9),
                    )
                )
            }
        }

    fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }

    fun messages(conversationId: String): List<Message> =
        db.rawQuery(
            "SELECT id, sender, text, time, from_me FROM message WHERE conversation_id = ? ORDER BY time, id",
            arrayOf(conversationId),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Message(c.getLong(0), conversationId, c.getString(1), c.getString(2), c.getLong(3), c.getInt(4) == 1)
                )
            }
        }

    private fun recentSentByInbox(conversationId: String): List<Pair<String, Long>> =
        db.rawQuery(
            "SELECT text, time FROM message WHERE conversation_id = ? AND via_inbox = 1 AND time > ?",
            arrayOf(conversationId, (System.currentTimeMillis() - 24 * 3600_000L).toString()),
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) } }

    private fun lastMessage(conversationId: String): Pair<String?, String>? =
        db.rawQuery(
            "SELECT sender, text FROM message WHERE conversation_id = ? AND from_me = 0 ORDER BY time DESC, id DESC LIMIT 1",
            arrayOf(conversationId),
        ).use { c -> if (c.moveToFirst()) c.getString(0) to c.getString(1) else null }

    private fun refreshLast(conversationId: String) {
        db.execSQL(
            """UPDATE conversation SET
                 last_time = (SELECT time FROM message WHERE conversation_id = ?1 ORDER BY time DESC, id DESC LIMIT 1),
                 last_text = (SELECT text FROM message WHERE conversation_id = ?1 ORDER BY time DESC, id DESC LIMIT 1),
                 last_from_me = (SELECT from_me FROM message WHERE conversation_id = ?1 ORDER BY time DESC, id DESC LIMIT 1)
               WHERE id = ?1""",
            arrayOf(conversationId),
        )
    }

    private fun saveAvatar(conversationId: String, bitmap: Bitmap): String? = runCatching {
        val f = File(avatarDir, "$conversationId.png")
        // Profielfoto's veranderen zelden: hooguit één keer per dag opnieuw opslaan.
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < 24 * 3600_000L) return@runCatching f.absolutePath
        val scaled = if (bitmap.width > 192) Bitmap.createScaledBitmap(bitmap, 192, 192 * bitmap.height / bitmap.width, true) else bitmap
        f.outputStream().use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
        f.absolutePath
    }.getOrNull()

    private class Helper(context: Context) : SQLiteOpenHelper(context, "inbox.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE conversation (
                     id TEXT PRIMARY KEY, pkg TEXT NOT NULL, source TEXT NOT NULL, title TEXT NOT NULL,
                     is_group INTEGER NOT NULL DEFAULT 0, last_time INTEGER, last_text TEXT,
                     last_from_me INTEGER NOT NULL DEFAULT 0, unread INTEGER NOT NULL DEFAULT 0, avatar TEXT)"""
            )
            db.execSQL(
                """CREATE TABLE message (
                     id INTEGER PRIMARY KEY AUTOINCREMENT, conversation_id TEXT NOT NULL, sender TEXT,
                     text TEXT NOT NULL, time INTEGER NOT NULL, from_me INTEGER NOT NULL,
                     via_inbox INTEGER NOT NULL DEFAULT 0, key TEXT NOT NULL UNIQUE)"""
            )
            db.execSQL("CREATE INDEX message_conv ON message(conversation_id, time)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // Toekomstige schemawijzigingen komen hier, zonder je berichten te wissen.
        }
    }
}
