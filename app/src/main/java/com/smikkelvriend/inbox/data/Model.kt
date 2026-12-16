package com.smikkelvriend.inbox.data

data class Conversation(
    val id: String,
    val pkg: String,
    val source: Source,
    val title: String,
    val isGroup: Boolean,
    val lastTime: Long,
    val lastText: String,
    val lastFromMe: Boolean,
    val unread: Int,
    val avatar: String?,
)

data class Message(
    val id: Long,
    val conversationId: String,
    val sender: String?, // null = jij
    val text: String,
    val time: Long,
    val fromMe: Boolean,
)
