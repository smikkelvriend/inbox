package com.smikkelvriend.inbox.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Wat het instellingenscherm over updates laat zien. */
sealed interface UpdateUi {
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data class Available(val version: String) : UpdateUi
    data class Downloading(val progress: Float) : UpdateUi
    data object Installing : UpdateUi
    data class Error(val message: String) : UpdateUi
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    version: String,
    update: UpdateUi,
    hideOriginals: Boolean,
    onHideOriginals: (Boolean) -> Unit,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onNotificationAccess: () -> Unit,
    onAppNotifications: () -> Unit,
    onDeleteAll: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    val muted = LocalChatColors.current.muted
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Instellingen", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Terug") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            Section("Meldingen")
            Row(
                Modifier.fillMaxWidth().clickable { onHideOriginals(!hideOriginals) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Alleen meldingen van Inbox", style = MaterialTheme.typography.bodyLarge)
                    Text("Haalt de meldingen van de andere apps weg en toont er één van Inbox, met een antwoordknop",
                        style = MaterialTheme.typography.bodyMedium, color = muted)
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = hideOriginals, onCheckedChange = onHideOriginals)
            }
            if (hideOriginals) {
                Text(
                    "Zet de meldingen van WhatsApp, Instagram, Facebook, Signal en je sms-app op Stil (niet uit), " +
                        "anders hoor je elk bericht twee keer. Staan ze helemaal uit, dan ziet Inbox de berichten niet.",
                    style = MaterialTheme.typography.bodySmall, color = muted,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            Item("Geluid en trilling van Inbox", "Kies hoe Inbox je waarschuwt", onAppNotifications)

            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = LocalChatColors.current.divider)
            Section("Updates")
            val (title, sub, action) = when (update) {
                UpdateUi.Idle -> Triple("Versie $version", "Tik om te zoeken naar een nieuwe versie", onCheck)
                UpdateUi.Checking -> Triple("Versie $version", "Zoeken…", null)
                UpdateUi.UpToDate -> Triple("Versie $version", "Je hebt de nieuwste versie", onCheck)
                is UpdateUi.Available -> Triple("Versie ${update.version} is beschikbaar", "Tik om te downloaden en te installeren", onInstall)
                is UpdateUi.Downloading -> Triple("Downloaden…", "${(update.progress * 100).toInt()}%", null)
                UpdateUi.Installing -> Triple("Installeren…", "Bevestig in het venster van Android", null)
                is UpdateUi.Error -> Triple("Versie $version", update.message, onCheck)
            }
            Item(title, sub, action)
            if (update is UpdateUi.Downloading) {
                LinearProgressIndicator({ update.progress }, Modifier.fillMaxWidth().padding(horizontal = 16.dp))
            }
            Text(
                "Inbox kijkt dagelijks op GitHub of er een nieuwe versie is en laat het je met een melding weten.",
                style = MaterialTheme.typography.bodySmall, color = muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = LocalChatColors.current.divider)
            Section("Privacy")
            Item("Toegang tot meldingen", "Hier zet je Inbox aan of uit", onNotificationAccess)
            Text(
                "Je berichten worden alleen op deze telefoon opgeslagen. Inbox gebruikt geen server, geen account en geen " +
                    "cloudback-up. De enige internetverbinding is de updatecontrole bij GitHub, en daarbij gaan geen berichten mee.",
                style = MaterialTheme.typography.bodySmall, color = muted,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Item("Alle berichten wissen", "Verwijdert alles uit Inbox, niet uit de apps zelf") { confirm = true }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Alles wissen?") },
            text = { Text("Alle gesprekken worden uit Inbox verwijderd. In WhatsApp, Instagram, Facebook, Signal en je sms-app blijven ze gewoon staan.") },
            confirmButton = { TextButton(onClick = { confirm = false; onDeleteAll() }) { Text("Wissen") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Annuleren") } },
        )
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp))
}

@Composable
private fun Item(title: String, subtitle: String, onClick: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = LocalChatColors.current.muted)
    }
}
