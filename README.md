# Inbox

> **Aanbevolen: [Inbox via Matrix](matrix/README.md)** — WhatsApp, Instagram, Messenger en Signal in één app,
> mét oude berichten, op je eigen pc, te installeren met één commando. Hieronder staat de Android-app die berichten
> uit meldingen leest (zonder koppelen, maar zonder geschiedenis).

Android-app die al je berichten van **WhatsApp, Instagram, Facebook/Messenger, Signal en sms** in één inbox laat zien,
en waarmee je ook kunt antwoorden. Je hoeft niets te koppelen of in te loggen.

## Hoe het werkt

- Inbox leest de **meldingen** die je telefoon al krijgt (Android: *toegang tot meldingen*). Zo komt elk nieuw bericht
  binnen zonder wachtwoorden of koppelingen.
- **Antwoorden** gaat via de antwoordknop die WhatsApp en de andere apps zelf in hun melding zetten, net als wanneer je
  vanuit het meldingenpaneel antwoordt.
- **Alleen meldingen van Inbox** (standaard aan): Inbox haalt de melding van de originele app weg en toont er zelf één.
  Zet de meldingen van die apps op *Stil* (niet uit), anders hoor je alles twee keer.

### Beperkingen (zo werkt Android)

- Alleen berichten die binnenkomen terwijl Inbox geïnstalleerd is; oude gesprekken ziet Inbox niet.
- Berichten die je in de originele app zelf stuurt, ziet Inbox niet (daar komt geen melding van).
- Antwoorden kan zolang de app de antwoordknop nog geldig houdt. Lukt het niet, dan zie je dat en kun je met één tik
  het gesprek in de app zelf openen.
- Foto's en spraakberichten verschijnen als tekst ("📷 Foto"), zoals in de melding.
- Signal: zet in Signal → Instellingen → Meldingen → Tonen op *Naam en bericht*.
- Alleen Android. Op een iPhone kan een app geen meldingen van andere apps lezen.

## Privacy

Alles staat in de privé-opslag van de app op je telefoon. Geen server, geen account, geen analytics en geen
(Google-)cloudback-up (`allowBackup=false` en uitsluitingsregels). De enige internetverbinding is de updatecontrole:
één verzoek aan `api.github.com` en de download van de APK. Daarbij gaan geen berichten of andere gegevens mee.

## Installeren

1. Download `inbox-x.y.z.apk` van de nieuwste [release](../../releases/latest) op je telefoon en open hem.
2. Sta installeren uit deze bron toe als Android daarom vraagt.
3. Open Inbox en volg de stappen. Is de schakelaar bij *toegang tot meldingen* grijs? Ga naar App-info → ⋮ →
   *Beperkte instellingen toestaan* (Android 13+).

## Updates

Inbox kijkt elke dag naar de nieuwste GitHub-release van deze repository. Staat er een nieuwere versie, dan krijg je een
melding. Tik erop en daarna op *Bijwerken*. Android controleert dat de update met dezelfde sleutel ondertekend is;
Inbox controleert dat zelf ook, en de SHA-256 van de download.

**De repository moet openbaar zijn**, anders kan de app de releases niet zien (er staat geen wachtwoord of token in de
app, en dat hoort ook zo). In de code staan geen persoonlijke gegevens.

## Een release maken

1. Verhoog `appVersion` in `gradle.properties` en vul `CHANGELOG.md` aan (`## x.y.z`).
2. Zet het op `main`. De workflow *Release* ziet dat er voor die versie nog geen release is, en test, bouwt,
   ondertekent en publiceert de APK met tag `vx.y.z`. (Met de hand: Actions → Release → Run workflow.)

Benodigde repository-secrets (Settings → Secrets and variables → Actions):

| Secret | Inhoud |
|---|---|
| `INBOX_KEYSTORE_B64` | de release-keystore in base64 |
| `INBOX_KEYSTORE_PASSWORD` | het wachtwoord van de keystore en de sleutel |
| `INBOX_KEY_ALIAS` | `inbox` |

Raak de keystore nooit kwijt: zonder dezelfde sleutel kan een update niet over de bestaande app heen.

## Ontwikkelen

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

- `listen/Parser.kt`: van melding naar berichten (welke apps, wat is een bericht, wie stuurde het).
- `listen/MessageListener.kt`: de meldingenluisteraar; bewaart de antwoordknoppen in het geheugen.
- `listen/Notifier.kt`, `listen/ReplyReceiver.kt`: de meldingen van Inbox zelf en antwoorden daarvandaan.
- `data/Store.kt`, `data/Dedup.kt`: lokale SQLite-database en de regels tegen dubbele berichten.
- `update/`: updatecontrole, download, controle en installatie.
- `ui/`: Compose-schermen.
