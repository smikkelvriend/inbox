# Inbox via Matrix — al je berichten op één plek, op je eigen pc

WhatsApp, Instagram, Messenger en Signal in één app (Element), **inclusief oude berichten**, en antwoorden werkt
altijd. Alles draait op je eigen pc; je telefoon maakt veilig verbinding via Tailscale.

## Installeren: één commando

**Windows** — open *PowerShell* (Start → typ "PowerShell") en plak:

```powershell
irm https://raw.githubusercontent.com/smikkelvriend/inbox/main/matrix/install.ps1 | iex
```

**Mac / Linux** — open *Terminal* en plak:

```bash
curl -fsSL https://raw.githubusercontent.com/smikkelvriend/inbox/main/matrix/install.sh | bash
```

Het commando:
1. installeert Docker Desktop als dat er nog niet is (daarna één keer herstarten en het commando opnieuw plakken);
2. opent een link om in te loggen bij **Tailscale** (gratis account);
3. vraagt een gebruikersnaam en maakt een wachtwoord voor je aan — **schrijf het op**;
4. maakt alles aan en start de server.

Daarna eenmalig:
1. **Tailscale HTTPS aanzetten**: <https://login.tailscale.com/admin/dns> → *HTTPS Certificates* → *Enable*.
2. **Op je telefoon**: installeer **Tailscale** en log in met hetzelfde account. Laat het aan staan.
3. **Element** installeren (Play Store / App Store) → *Andere server* → vul het serveradres in dat het commando
   liet zien (`https://matrix.….ts.net`) → log in.
4. **Koppelen** — start in Element een chat met elk van deze bots en stuur `login`:

| Bot | Wat je doet |
|---|---|
| `@whatsappbot:<server>` | `login qr` → scan de QR-code in WhatsApp → *Gekoppelde apparaten*. Je geschiedenis (tot een jaar) komt binnen. |
| `@metabot:<server>` | `login` → kies Instagram of Messenger → volg de stappen (je plakt de cookies uit je browser). Herhaal voor de andere. |
| `@signalbot:<server>` | `login` → scan de QR-code in Signal → *Gekoppelde apparaten*. |

Klaar: al je gesprekken verschijnen in Element, met een eigen lijstje (space) per dienst.

## Goed om te weten

- **Je pc moet aan staan** om berichten op te halen. Staat hij uit, dan komen de berichten binnen zodra hij weer
  aan is. Zet in Docker Desktop → Settings → General *Start Docker Desktop when you sign in* aan.
- **Oude berichten**: WhatsApp en Instagram/Messenger halen bij het koppelen je recente geschiedenis op (per chat tot
  2000 berichten). Signal geeft gekoppelde apparaten alleen nieuwe berichten.
- **WhatsApp**: je telefoon hoeft niet aan te staan, maar open WhatsApp op je telefoon minstens eens per twee weken,
  anders ontkoppelt WhatsApp het apparaat.
- **Instagram/Messenger** werkt onofficieel. Meta kan een account dat vreemd gedrag vertoont tijdelijk blokkeren;
  bij normaal gebruik gebeurt dat zelden.
- **Meldingen** op je telefoon komen van Element. Zet de meldingen van WhatsApp, Instagram en Signal zelf uit als je
  alleen Element wilt horen.

## Privacy

- Alles draait op je pc, in Docker. Geen externe server; je berichten staan alleen in de Docker-volumes `inbox-matrix_*`.
- De Matrix-server praat met niemand anders (federatie uit, geen registratie, geen statistieken, geen linkvoorbeelden).
- Tussen Element en de bridges zijn de gesprekken versleuteld.
- Tailscale verbindt je telefoon rechtstreeks en versleuteld met je pc. Tailscale ziet niet wat je stuurt;
  de diagnostische logs naar Tailscale staan uit.

## Bijwerken

Plak hetzelfde installatiecommando opnieuw. Je berichten, koppelingen en wachtwoord blijven bewaard.

## Handig

In de map `inbox-matrix` in je thuismap:

```
docker compose ps            # draait alles?
docker compose logs -f whatsapp
docker compose restart
docker compose down          # stoppen (je gegevens blijven bewaard)
```

Back-up van alles (stop eerst met `docker compose down`):

```
docker run --rm -v inbox-matrix_postgres:/a/postgres -v inbox-matrix_synapse:/a/synapse \
  -v inbox-matrix_whatsapp:/a/whatsapp -v inbox-matrix_meta:/a/meta -v inbox-matrix_signal:/a/signal \
  -v inbox-matrix_shared:/a/shared -v inbox-matrix_tailscale:/a/tailscale -v "$PWD":/backup \
  public.ecr.aws/docker/library/alpine tar czf /backup/inbox-backup.tgz -C /a .
```

**Alles verwijderen** (ook al je berichten): `docker compose down -v` en daarna de map `inbox-matrix` weggooien.

## Onderdelen

| Onderdeel | Wat het doet |
|---|---|
| [Synapse](https://github.com/element-hq/synapse) | de Matrix-server |
| PostgreSQL | database van Synapse |
| [mautrix-whatsapp](https://github.com/mautrix/whatsapp), [-meta](https://github.com/mautrix/meta), [-signal](https://github.com/mautrix/signal) | de bridges |
| [Tailscale](https://tailscale.com) | veilige verbinding tussen je telefoon en je pc, met https |

De versies staan vast in `docker-compose.yml` en worden met het wekelijkse onderhoud bijgewerkt.
