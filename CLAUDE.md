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
- Oberfläche ansehen: `ScreenshotTest` (Robolectric, native Grafik) schreibt PNGs nach
  `app/build/screenshots/` (Handy und Tablet quer). Neue Bildschirme dort mit Beispieldaten ergänzen;
  dafür die zustandslosen Teile `internal` statt `private` machen.

## Versionierung (x.yy.zzz)

- `x` – Hauptversion, nur von Hand in `versions.json` (`major`); bei neuer Hauptversion `since` auf den Tag setzen.
- `yy` – Tage (Europe/Berlin) seit `since` mit Änderungen an `paths`; aus der Git-Historie gezählt, nie von Hand.
- `zzz` – CI-Lauf (`GITHUB_RUN_NUMBER`), lokal `0`.

`node scripts/version.mjs app`; Gradle bekommt sie als `-PappVersion=…` (versionName; versionCode =
x·10⁷ + yy·10⁴ + zzz). Die CI (`.github/workflows/ci.yml`) baut, testet und erstellt auf `main` ein
Release `v<version>` mit `brot-timer-<version>.apk`, wenn sich die App seit dem letzten Release geändert
hat und die Signier-Secrets (`BROT_KEYSTORE_BASE64`, `BROT_KEYSTORE_PASSWORD`, `BROT_KEY_ALIAS`, siehe README) gesetzt sind. Cloud-Sitzungen
klonen flach: vor dem Rechnen `git fetch --unshallow origin`, oder die Version aus der CI-Zusammenfassung
ablesen. Neue Ordner der App in `paths` ergänzen. Nach einem Push dem Nutzer die Version nennen.

## Landkarte (`app/src/main/java/de/kanonenwiese/brot`)

- `MainActivity.kt` – Compose mit Navigation (typsichere Routen `HomeRoute`, `RecipeRoute`, `PlanEditorRoute`,
  `PlanningRoute`, `SettingsRoute`). `BrotApp.kt` hält die Singletons (`settings`, `mealie`, `calendars`), in
  Compose über `app()`.
- `data/Calendars.kt` – Gerätekalender über CalendarContract (nur lesen, `READ_CALENDAR`), Termine über
  `Instances` (Wiederholungen aufgelöst).
- `data/Settings.kt` – DataStore (Mealie-Adresse, Brot-Tag, Nachtruhe `QuietHours`, Kalender-IDs), Token über
  `data/SecretBox.kt` (Android-Keystore, AES-GCM; `secrets.preferences_pb` ist vom Backup ausgenommen).
- `mealie/MealieClient.kt` – REST mit `HttpURLConnection` + kotlinx.serialization, nur https,
  deutsche Fehlermeldungen (`MealieException`). Brotrezepte = Tag **oder** Kategorie (zwei Abfragen,
  vereinigt). `savePlan` liest das Rezept frisch und schickt `PATCH /api/recipes/{slug}` mit allen Extras
  (übrige Extras bleiben erhalten). `mealie/Models.kt` – Rezept-Modelle, `extrasWithPlan`.
- `data/MealieRepository.kt` – Mealie mit aktuellen Einstellungen, Cache für Liste, Rezepte, Bilder.
- `plan/BakePlan.kt` – Plan-Modell (`{"v":1,"steps":[{name, active, wait:{name,min,ideal,max,step}}]}`,
  Minuten), Prüfung (`problems()`), Summen. `plan/Durations.kt` – Eingabe „45“, „1:30“, „2h“.
  `plan/PlanDraft.kt` – Editor-Formular ↔ Plan. `plan/Schedule.kt` – Plan in der Zeit (`schedule` mit
  `Anchor.START/END`, `touchesQuiet`, `suggestStart`, `findQuietPlan` = nächster Start ohne Nachtgriff mit
  gierig angepassten Wartezeiten, Nachtbänder und Fenster der Übersichtsleiste).
- `ui/` – `RecipeListScreen`, `RecipeScreen` (Plan-Übersicht `PlanSummary`), `PlanEditorScreen`
  (ab 840 dp Breite zweispaltig mit den Mealie-Anweisungen), `PlanningScreen` (`PlanningState`, dunkle
  Kopfkarte mit Übersichtsleiste, Schieberegler, Zeitleiste mit −/+ und Terminen; ab 840 dp zweispaltig),
  `SettingsScreen` (inkl. Kalenderauswahl), `Common.kt`, `theme/`.

## Geplant (Reihenfolge)

1. ~~Mealie: Rezeptliste, Backplan in `extras.brot_timer`, Editor~~ (erledigt; Speichern per PATCH ist
   noch nicht gegen ein echtes Mealie getestet).
2. ~~Planungsansicht mit Kalendern~~ (erledigt; noch nicht gespeichert – das kommt mit den Backvorgängen).
3. Wecker (AlarmManager, exakte Alarme, nach Neustart neu setzen), Benachrichtigung mit „Erledigt“/„+15 min“.
4. Live-Modus, mehrere Backvorgänge (lokal gespeichert, Kopie des Plans je Backvorgang).
5. Teilen eines Backvorgangs als Link (Vorschlag: statische Seite auf GitHub Pages mit App Links, Daten
   nur im `#`-Teil).
