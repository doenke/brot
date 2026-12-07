# Brot-Timer – Hinweise für Claude

Native Android-App (Kotlin, Jetpack Compose), die Brotrezepte aus Mealie in einen Zeitplan übersetzt
und zu jedem Handgriff einen Wecker stellt. Kein Server, kein Konto: die App spricht direkt mit Mealie
(API-Token des Benutzers). Zusammenarbeit nur per Teilen eines Backvorgangs. Verteilung als signierte APK
in GitHub-Releases, installiert mit Obtainium.

## Arbeitsweise

- Antworten an den Nutzer auf Deutsch; direkt auf `main` arbeiten, kleine Commits.
- Alles, was Nutzer sehen (UI, Fehlermeldungen, README), ist Deutsch; Code, Bezeichner und Kommentare Englisch.
- README bei jeder Funktionsänderung mitpflegen (Stil wie `doenke/shopping`, „*(in Arbeit)*“ entfernen,
  sobald etwas fertig ist).
- Paket `de.kanonenwiese.brot` (vom Nutzer so gewollt), minSdk 30 (Galaxy Tab S7 FE SM-T733 muss laufen),
  Tablet im Querformat mitdenken (`ContentColumn`, max. 720 dp).
- Design: Kruste #B8612A, dunkel #2B2118, Grund #FBF8F3, Bricolage Grotesque + Inter (`ui/theme/Theme.kt`,
  Schriften in `res/font`). Entwurf der Planungsansicht: Artifact „Brot-Timer Planungsansicht“.
- Nichts von fremden Servern laden außer dem Mealie des Benutzers.

## Bauen und prüfen

- Cloud-Sitzung: Android-SDK unter `/opt/android-sdk` (cmdline-tools, `platforms;android-37.2`,
  `build-tools;36.1.0`), `local.properties` mit `sdk.dir=/opt/android-sdk` (nicht im Repo). Fehlt das SDK,
  mit `sdkmanager` nachinstallieren (Hosts `dl.google.com`, `maven.google.com` sind freigegeben).
- `./gradlew --no-daemon -q testDebugUnitTest assembleDebug` (und `assembleRelease` für R8).
  Maven Central antwortet manchmal mit 429 – dann einfach wiederholen.
- Kein Emulator (kein KVM). Logik in reinem Kotlin halten und mit JUnit testen (`app/src/test`).

## Versionierung (x.yy.zzz)

- `x` – Hauptversion, nur von Hand in `versions.json` (`major`); bei neuer Hauptversion `since` auf den Tag setzen.
- `yy` – Tage (Europe/Berlin) seit `since` mit Änderungen an `paths`; aus der Git-Historie gezählt, nie von Hand.
- `zzz` – CI-Lauf (`GITHUB_RUN_NUMBER`), lokal `0`.

`node scripts/version.mjs app`; Gradle bekommt sie als `-PappVersion=…` (versionName; versionCode =
x·10⁷ + yy·10⁴ + zzz). Die CI (`.github/workflows/ci.yml`) baut, testet und erstellt auf `main` ein
Release `v<version>` mit `brot-timer-<version>.apk`, wenn sich die App seit dem letzten Release geändert
hat und die Signier-Secrets (`BROT_KEYSTORE_BASE64` usw., siehe README) gesetzt sind. Cloud-Sitzungen
klonen flach: vor dem Rechnen `git fetch --unshallow origin`, oder die Version aus der CI-Zusammenfassung
ablesen. Neue Ordner der App in `paths` ergänzen. Nach einem Push dem Nutzer die Version nennen.

## Landkarte (`app/src/main/java/de/kanonenwiese/brot`)

- `MainActivity.kt` – Compose, einfache Bildschirm-Umschaltung.
- `data/Settings.kt` – DataStore (Mealie-Adresse, Brot-Tag, Nachtruhe `QuietHours`), Token über
  `data/SecretBox.kt` (Android-Keystore, AES-GCM; `secrets.preferences_pb` ist vom Backup ausgenommen).
- `mealie/MealieClient.kt` – REST mit `HttpURLConnection` + kotlinx.serialization, nur https,
  deutsche Fehlermeldungen (`MealieException`).
- `ui/` – `HomeScreen`, `SettingsScreen`, `Common.kt`, `theme/`.

## Geplant (Reihenfolge)

1. Mealie: Rezeptliste (Tag/Kategorie), Backplan als JSON-String in `extras.brot_timer` (Mealie speichert
   Extras als Text; beim Speichern die übrigen Extras erhalten), Editor mit Mealie-Anweisungen daneben.
2. Planungsansicht: Start/Fertig, Schieberegler ±12 h im 15-min-Raster, Wartezeiten dehnen, Nachtruhe rot,
   ausgewählte Gerätekalender (CalendarContract, nur lesen) als Termine daneben.
3. Wecker (AlarmManager, exakte Alarme, nach Neustart neu setzen), Benachrichtigung mit „Erledigt“/„+15 min“.
4. Live-Modus, mehrere Backvorgänge (lokal gespeichert, Kopie des Plans je Backvorgang).
5. Teilen eines Backvorgangs als Link (Vorschlag: statische Seite auf GitHub Pages mit App Links, Daten
   nur im `#`-Teil).
