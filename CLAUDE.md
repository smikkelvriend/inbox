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
