package com.smikkelvriend.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.smikkelvriend.inbox.data.Conversation
import com.smikkelvriend.inbox.data.Message
import kotlinx.coroutines.launch

private val nameColors = listOf(0xFF4A7BEA, 0xFFE0673A, 0xFF2FA866, 0xFFB45AC8, 0xFFC99A0E, 0xFF1FA3B8, 0xFFDB4C7E).map { Color(it) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversation: Conversation,
    messages: List<Message>,
    canReply: Boolean,
    onBack: () -> Unit,
    onSend: (String) -> Boolean,
    onOpenApp: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalChatColors.current
    var draft by rememberSaveable(conversation.id) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    // Nieuwste onderaan: de lijst staat omgekeerd, index 0 is het laatste bericht.
    val reversed = remember(messages) { messages.asReversed() }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) listState.animateScrollToItem(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Terug") } },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(conversation.title, conversation.avatar, 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(conversation.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(conversation.source.label, style = MaterialTheme.typography.labelMedium,
                                color = Color(conversation.source.color))
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Meer") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Openen in ${conversation.source.label}") },
                            onClick = { menu = false; onOpenApp() })
                        DropdownMenuItem(text = { Text("Verwijderen uit Inbox") }, onClick = { menu = false; onDelete() })
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = listState, reverseLayout = true,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                itemsIndexed(reversed, key = { _, m -> m.id }) { i, m ->
                    val older = reversed.getOrNull(i + 1)
                    val newer = reversed.getOrNull(i - 1)
                    val firstOfGroup = older == null || older.fromMe != m.fromMe || older.sender != m.sender ||
                        !Format.sameDay(older.time, m.time) || m.time - older.time > 10 * 60_000
                    val lastOfGroup = newer == null || newer.fromMe != m.fromMe || newer.sender != m.sender ||
                        !Format.sameDay(newer.time, m.time) || newer.time - m.time > 10 * 60_000
                    Column {
                        if (older == null || !Format.sameDay(older.time, m.time)) DayHeader(Format.day(m.time))
                        Bubble(m, conversation.isGroup && firstOfGroup, firstOfGroup, lastOfGroup)
                    }
                }
            }

            if (canReply) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    BasicTextField(
                        value = draft, onValueChange = { draft = it }, maxLines = 6,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                            ) {
                                if (draft.isEmpty()) Text("Bericht via ${conversation.source.label}", color = colors.muted)
                                inner()
                            }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = {
                            val text = draft.trim()
                            if (text.isEmpty()) return@FilledIconButton
                            if (onSend(text)) draft = ""
                            else scope.launch {
                                snackbar.showSnackbar("Versturen lukte niet. Open ${conversation.source.label} om te antwoorden.")
                            }
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.size(48.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) { Icon(Icons.AutoMirrored.Filled.Send, "Versturen") }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)
                        .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        "Antwoorden kan hier zolang er een melding van dit gesprek in je meldingenbalk staat.",
                        style = MaterialTheme.typography.bodyMedium, color = colors.muted,
                    )
                    TextButton(onClick = onOpenApp, contentPadding = PaddingValues(0.dp)) {
                        Text("Openen in ${conversation.source.label}")
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = LocalChatColors.current.muted,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(horizontal = 12.dp, vertical = 4.dp))
    }
}

@Composable
private fun Bubble(m: Message, showName: Boolean, first: Boolean, last: Boolean) {
    val c = LocalChatColors.current
    val big = 18.dp
    val small = 6.dp
    val shape = if (m.fromMe) RoundedCornerShape(big, if (first) big else small, if (last) big else small, big)
                else RoundedCornerShape(if (first) big else small, big, big, if (last) big else small)
    Row(
        Modifier.fillMaxWidth().padding(top = if (first) 6.dp else 2.dp),
        horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            Modifier.widthIn(max = 300.dp).clip(shape)
                .background(if (m.fromMe) c.outgoing else c.incoming)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            if (showName && !m.fromMe && m.sender != null) {
                Text(m.sender, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
                    color = nameColors[(m.sender.hashCode() and 0x7fffffff) % nameColors.size])
                Spacer(Modifier.height(2.dp))
            }
            SelectionContainer {
                Text(m.text, style = MaterialTheme.typography.bodyLarge, color = if (m.fromMe) c.onOutgoing else c.onIncoming)
            }
            Text(
                Format.clock(m.time), style = MaterialTheme.typography.labelSmall,
                color = (if (m.fromMe) c.onOutgoing else c.onIncoming).copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}
