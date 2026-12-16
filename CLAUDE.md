# Inbox — notities voor onderhoud

- Taal van de app, commits en documentatie: Nederlands.
- Privacy is een harde eis: geen nieuwe netwerkverbindingen, analytics, crashrapportage of cloudopslag toevoegen.
  De enige netwerkcode staat in `update/Updater.kt`.
- Na elke wijziging: `./gradlew testDebugUnitTest lintDebug assembleDebug` moet slagen zonder lint-fouten.
- Release: `appVersion` in `gradle.properties` verhogen en `CHANGELOG.md` aanvullen. Zodra dat op `main` staat, maakt
  de workflow Release de tag en de GitHub-release. Werk op een branch; de eigenaar voegt samen.
  Een update moet altijd met dezelfde sleutel ondertekend worden (secrets in de repository).
- Nooit de `applicationId` of de ondertekeningssleutel wijzigen: dan kan de app niet meer updaten.
- Database-schemawijzigingen via `onUpgrade` in `data/Store.kt`, zonder berichten te wissen.

## matrix/ (Matrix-server met bridges, de aanbevolen route)

- `matrix/install.sh` en `matrix/install.ps1` doen hetzelfde; wijzig ze altijd samen. Ze moeten opnieuw uitgevoerd
  kunnen worden zonder iets kwijt te raken (bijwerken = opnieuw uitvoeren).
- `install.ps1` moet ook in Windows PowerShell 5.1 werken (`irm | iex`): geen PowerShell 7-syntaxis, en
  `$ErrorActionPreference` blijft 'Continue' met controles op `$LASTEXITCODE`.
- Image-versies staan vast in `matrix/docker-compose.yml`. Bijwerken: nieuwe tags kiezen, dan moet de workflow
  "Matrix-installatie testen" slagen. Geen images van Docker Hub (rate limits); gebruik ghcr.io, dock.mau.dev, public.ecr.aws.
- Privacy: federatie blijft uit, geen statistieken, Tailscale met `--no-logs-no-support`.
- Lokaal testen: start dockerd, en draai `INBOX_MATRIX_DIR=… INBOX_SOURCE=matrix INBOX_SERVER_NAME=matrix.test.ts.net
  INBOX_USER=test INBOX_PASSWORD=… bash matrix/install.sh`, daarna `matrix/tests/client_test.py` in de Synapse-container.
- Instagram: sinds mautrix-meta v26.x is Instagram een aparte build (build-ig.sh in github.com/mautrix/meta) en het
  image dock.mau.dev/mautrix/meta bevat alleen Facebook/Messenger (bot @metabot). Controleer bij onderhoud of er een
  kant-en-klaar Instagram-image is (of bouw het betrouwbaar) en voeg dan een service `instagram` toe.
