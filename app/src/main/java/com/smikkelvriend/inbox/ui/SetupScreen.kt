package com.smikkelvriend.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Eerste start: Inbox heeft toegang tot meldingen nodig. Verder hoeft er niets gekoppeld te worden. */
@Composable
fun SetupScreen(onGrant: () -> Unit, onAppInfo: () -> Unit) {
    val muted = LocalChatColors.current.muted
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Welkom bij Inbox", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "Al je berichten van WhatsApp, Instagram, Facebook, Signal en sms op één plek. Je hoeft niets te koppelen of " +
                "in te loggen: Inbox leest de meldingen die je telefoon al krijgt. Alles blijft op je telefoon.",
            style = MaterialTheme.typography.bodyLarge, color = muted,
        )
        Spacer(Modifier.height(28.dp))

        Step(1, "Geef toegang tot meldingen",
            "Zet Inbox aan in de lijst die nu opent. Android vraagt of je dit vertrouwt; kies Toestaan.")
        Spacer(Modifier.height(12.dp))
        Button(onClick = onGrant, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(26.dp)) {
            Text("Toegang tot meldingen openen")
        }

        Spacer(Modifier.height(24.dp))
        Step(2, "Is de schakelaar grijs?",
            "Android 13 en nieuwer blokkeert dit voor apps die niet uit de Play Store komen. Open App-info, tik rechtsboven " +
                "op ⋮ en kies \"Beperkte instellingen toestaan\". Probeer daarna stap 1 opnieuw.")
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = onAppInfo, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(26.dp)) {
            Text("App-info openen")
        }

        Spacer(Modifier.height(24.dp))
        Step(3, "Zet de andere apps op Stil",
            "Inbox toont zelf de meldingen. Zet de meldingen van WhatsApp, Instagram, Facebook, Signal en je sms-app op " +
                "Stil, niet uit: anders hoor je elk bericht twee keer, en als ze uit staan ziet Inbox niets.")

        Spacer(Modifier.height(24.dp))
        Step(4, "Signal: laat de tekst zien",
            "Signal verbergt standaard soms de inhoud. Zet in Signal → Instellingen → Meldingen → Tonen op \"Naam en bericht\".")
    }
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(n.toString(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = LocalChatColors.current.muted)
        }
    }
}
