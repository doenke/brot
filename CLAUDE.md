# Brot-Timer – Hinweise für Claude

Native Android-App (Kotlin, Jetpack Compose), die Brotrezepte aus Mealie in einen Zeitplan übersetzt
und zu jedem Handgriff einen Wecker stellt. Kein Server, kein Konto: die App spricht direkt mit Mealie
(API-Token des Benutzers). Zusammenarbeit nur per Teilen eines Backvorgangs. Verteilung als signierte APK
in GitHub-Releases und auf der Projektseite https://brot.kanonenwiese.de, installiert mit Obtainium.

## Arbeitsweise

- Antworten an den Nutzer auf Deutsch; direkt auf `main` arbeiten, kleine Commits.
- Alles, was Nutzer sehen (UI, Fehlermeldungen, README), ist Deutsch; Code, Bezeichner und Kommentare Englisch.
- README bei jeder Funktionsänderung mitpflegen (Stil wie `doenke/shopping`, „*(in Arbeit)*“ entfernen,
  sobald etwas fertig ist).
- Paket `de.kanonenwiese.brot` (vom Nutzer so gewollt), minSdk 30 (Galaxy Tab S7 FE SM-T733 muss laufen),
  Tablet im Querformat mitdenken (`ContentColumn`, max. 720 dp).
- Design: Kruste #B8612A, dunkel #2B2118, Grund #FBF8F3, Bricolage Grotesque + Inter (`ui/theme/Theme.kt`,
  Schriften in `res/font`). Entwurf der Planungsansicht: Artifact „Brot-Timer Planungsansicht“.
- Nichts von fremden Servern laden außer dem Mealie des Benutzers – einzige Ausnahme (vom Nutzer gewollt): die
  Claude-API, nur wenn ein eigener Anthropic-Schlüssel hinterlegt ist, und nur mit dem Rezepttext.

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

## Projektseite (`web/`, https://brot.kanonenwiese.de)

- Statisch, ohne Build: `index.html` + `style.css` (Platzhalter `__APK_FILE__`/`__VERSION__` setzt der Deploy),
  `teilen/` (Seite für geteilte Backvorgänge), `.well-known/assetlinks.json` (SHA-256 des Release-Zertifikats;
  bei neuem Signierschlüssel anpassen: `apksigner verify --print-certs`), `bilder/` (aus den ScreenshotTest-PNGs
  verkleinert, auch in `docs/screenshots/` für die README), `fonts/`, `.htaccess`.
- `.github/workflows/deploy.yml` (Muster `doenke/games`): bei Änderungen an `web/` und nach jedem CI-Lauf auf
  `main` – neueste Release-APK nach `web/download/`, dann `lftp mirror` von `web/` per SFTP. Secrets und erster
  Lauf in `DEPLOYMENT.md`.

## Landkarte (`app/src/main/java/de/kanonenwiese/brot`)

- `MainActivity.kt` – Compose mit Navigation (typsichere Routen `HomeRoute`, `RecipeRoute`, `PlanEditorRoute`,
  `PlanningRoute`, `BakeRoute`, `SettingsRoute`; Benachrichtigung öffnet über Extra `bake`, `singleTop`).
  `BrotApp.kt` hält die Singletons (`settings`, `mealie`, `calendars`, `bakes`), in Compose über `app()`.
- `bake/Bake.kt` – laufender Backvorgang (Plan-Kopie, Wartezeiten, Startzeit je Schritt in ms, `done`):
  `markDone` (Rest ab jetzt neu), `snooze`, `setWait`/`bringForward` (ändern die Wartezeit davor über `moveTo`),
  `preAlarms(now, lead)`, `reached` (Wecker ging los), `alarms(now)` (Index == size ist
  „Brot fertig“). `markDone(letzter)` = „Im Ofen“ (`inOven`: Backzeit ab jetzt, End-Wecker bleibt), `markDone(size)` =
  „Ist raus“ (`finished`). Lernen: `sourcePlan` + `source` (ausgeschriebener Schritt → Planschritt), `doneAt` (Zeit von
  „Erledigt“), `actualWaits()`, `BakePlan.learnFrom`; „Wie war's?“ (`ReviewCard` in `BakeScreen`) trägt per
  `MealieClient.markMade` in Mealies Timeline ein (`POST /api/recipes/timeline/events`, `PATCH …/last-made`;
  nicht gegen echtes Mealie getestet). Nebenaufgaben: `sides: List<BakeSide>` (`lead` Minuten vor `starts[before]`, wandern mit), Wecker-Index
  `SIDE + k` für `alarms`/`preAlarms`/`markDone`/`snooze` und die Knöpfe; reisen im Teilen-Link mit. `bake/BakeStore.kt` – `files/bakes.json`, StateFlow, `update(undoable = true)` + `undo` (nur im Speicher). `bake/Share.kt` – Teilen-Link
  `https://brot.kanonenwiese.de/teilen/#…` bzw. `brot://teilen#…` (JSON → raw deflate → base64url, nur im
  Fragment); `origin`/`shareId` hält denselben Backvorgang auf mehreren Handys zusammen (erneutes Teilen
  aktualisiert). Seite für den Browser: `web/teilen/index.html` (ohne Nachladen).
- `alarm/Alarms.kt` – `setAlarmClock` (USE_EXACT_ALARM ab 33, SCHEDULE_EXACT_ALARM bis 32), Kanäle
  „Handgriffe“ (Weckton, `FLAG_INSISTENT`), „Vorwarnung“ (`ACTION_PRE`, Einstellung `preAlarm`); **eine Benachrichtigung je Backvorgang**
  (`notificationId(bake.id)`: Countdown aus `LiveNotification`, Vorwarnung und Wecker ersetzen sich gegenseitig, nach
  Knopf wieder Countdown über `schedule`; Kanal „Stand“ entfernt), Aktionen `start/done/snooze/remove`
  für App und Benachrichtigung. `alarm/RingService.kt` – Weckton wie eine Wecker-App
  (Vordergrunddienst `mediaPlayback`, MediaPlayer auf `USAGE_ALARM` in Schleife + Vibration, Benachrichtigung
  stumm; `stop` sofort, auch bei App öffnen/Knopf/Wegwischen; geht der Start nicht, normale laute Benachrichtigung).
  `RingService.alarm(...)` ist der gemeinsame Weg für alle Wecker (Handgriffe, Sauerteig, Probealarm) und hängt
  `alarm/AlarmActivity.kt` als Full-Screen-Intent an (Vollbild über dem Sperrbildschirm, `AlarmContent` mit Text,
  Zutaten und den PendingIntents der Knöpfe; schließt sich über `RingService.ringing`). `alarm/AlarmCheck.kt` –
  „Klingelt der Wecker?“ (Benachrichtigungen, exakte Wecker bis 32, Full-Screen ab 34, Akku-Optimierung, Wecker-
  Lautstärke, Samsung-Hinweis) + Probealarm (`ACTION_TEST`). `alarm/LiveNotification.kt` – laufende Benachrichtigung
  je Backvorgang mit Chronometer-Countdown (`liveState`, Kanal „laufend“, `setRequestPromotedOngoing`), aktualisiert in
  `Alarms.schedule`/`ring`.
  `alarm/NotificationGroup.kt` – alle Benachrichtigungen in einer Gruppe, `sortKey` = Zeit des nächsten Ereignisses
  (Wecker 0), Zusammenfassung zeigt das Dringendste aus `groupEntries` (reines Kotlin, `NotificationGroupTest`); `update`
  läuft überall dort, wo auch `BrotWidget.update` läuft.
  `alarm/AlarmReceiver.kt` – Wecker + Knöpfe; `RescheduleReceiver` nach Neustart,
  Zeit-/Zonenwechsel, Update.
- `starter/Starter.kt` – Sauerteig-Erinnerung (Rhythmus `startDay` + `every` Tage um `time`, `due`, `nextAlarm`
  = einmal am Tag wieder, solange fällig, `fed` startet den Rhythmus ab heute neu, `snooze`; Gärbox-Phase
  `ripeningSince`, `fridgeMin/Max`, `nextFridgeAlarm`, `inFridge`), `StarterStore`
  (`files/starters.json`). `alarm/StarterAlarms.kt` – Kanal „Sauerteig“, `StarterReceiver`
  (Aufgefrischt/In 1 h, Im Kühlschrank/In 1 h), Extra `starter` öffnet `StarterRoute`. UI: `ui/StarterScreen.kt` (`StarterTile`, `StarterSection` auf der Startseite, auch ohne Mealie).
- `widget/BrotWidget.kt` – Startbildschirm-Widget mit RemoteViews (`res/layout/widget*.xml`,
  `res/xml/brot_widget_info.xml`), Zeilen aus `widgetRows` (reines Kotlin, `WidgetTest`), Chronometer-Countdown;
  `BrotWidget.update` wird aus `LiveNotification.update/cancel`, `Alarms.remove` und `StarterAlarms.schedule/remove`
  aufgerufen. Screenshot `widget.png` rendert die RemoteViews.
- `ai/ClaudePlanner.kt` – Planvorschlag per offiziellem Java-SDK (`com.anthropic:anthropic-java`, OkHttp),
  Modell `claude-opus-5-6`, Effort `medium`, Structured Outputs (flaches Schema in `ai/PlanPrompt.kt`, dort auch
  Prompt, Rezepttext und `parse`), Server-Fallbacks (`fallbacks: "default"`, Beta-Header), deutsche Fehler
  (`ClaudeException`). Schlüssel in `Settings.anthropicKey` (SecretBox). Editor fragt bei neuem Plan einmal nach.
  `ClaudePlannerTest` prüft Anfrage und Antwort gegen einen lokalen Fake-Server. R8: `-dontwarn com.google.auto.value.*`.
- `data/Calendars.kt` – Gerätekalender über CalendarContract (nur lesen, `READ_CALENDAR`), Termine über
  `Instances` (Wiederholungen aufgelöst).
- `data/Settings.kt` – DataStore (Mealie-Adresse, Brot-Tag, Nachtruhe `QuietHours`, Kalender-IDs, Vorwarnung, Anthropic-Schlüssel), Token und Schlüssel über
  `data/SecretBox.kt` (Android-Keystore, AES-GCM; `secrets.preferences_pb` ist vom Backup ausgenommen).
- `mealie/MealieClient.kt` – REST mit `HttpURLConnection` + kotlinx.serialization, nur https,
  deutsche Fehlermeldungen (`MealieException`). Brotrezepte = Tag **oder** Kategorie (Name oder Slug,
  Standard „Brot“; erst über `/api/organizers/tags|categories` in IDs aufgelöst, dann zwei Abfragen, vereinigt). `savePlan` liest das Rezept frisch und schickt `PATCH /api/recipes/{slug}` mit allen Extras
  (übrige Extras bleiben erhalten). `mealie/Models.kt` – Rezept-Modelle, `extrasWithPlan`.
- `data/MealieRepository.kt` – Mealie mit aktuellen Einstellungen, Cache für Liste, Rezepte, Bilder; `recipePage(slug)` = Link
  `/g/{groupSlug}/r/{slug}` (Gruppe aus `/api/users/self`, ohne Gruppe `/recipe/{slug}`), oben in `BakeScreen`.
- `plan/BakePlan.kt` – Plan-Modell (`{"v":1,"steps":[{name, active, wait:{name,min,ideal,max,step}}]}`,
  Minuten; `ingredients` je Schritt = Zutatenzeilen aus Mealie (aus `ingredientReferences`, Editor-Chips, Claude);
  `wait.folds` = Zwischengriffe `{count, name, every (0 = gleichmäßig), active}`, `foldOffsets`),
  `before` = Nebenaufgaben `SideTask(name, active, wait, ingredients)` – laufen parallel und enden `wait` vor dem
  Start ihres Schritts (Quellstück, Kochstück, Ofen vorheizen); `leadIn()` = wie weit sie vor den ersten Schritt reichen.
  Prüfung (`problems()`), Summen. `plan/Durations.kt` – Eingabe „45“, „1:30“, „2h“.
  `plan/PlanDraft.kt` – Editor-Formular ↔ Plan. `plan/MealieSteps.kt` – Plan aus Mealies Schrittzeiten
  (`durationSeconds` je Anweisung; ≤ 20 min Handgriff, sonst 10 min + Wartezeit, letzter Schritt ganz,
  Spanne und `foldsInText` aus dem Text); `Recipe.usablePlan` = eigener Plan oder dieser. `plan/Schedule.kt` – Plan in der Zeit (`Schedule.sides` = `SideSlot`s, Wartezeit nächst am Ideal außerhalb der Nachtruhe; `start` = frühester Punkt inkl. Nebenaufgaben, `mainStart` = erster Schritt) (`schedule` mit
  `Anchor.START/END`, `touchesQuiet`, `suggestStart`, `findQuietPlan` = nächster Start ohne Nachtgriff mit
  gierig angepassten Wartezeiten, Nachtbänder und Fenster der Übersichtsleiste; `Slot.folds`/`activeNight`; `expandFolds` schreibt
  Zwischengriffe für `Bake.start` als eigene Schritte aus, damit jeder einen Wecker hat).
- `ui/` – `RecipeListScreen`, `RecipeScreen` (Plan-Übersicht `PlanSummary`), `PlanEditorScreen`
  (ab 840 dp Breite zweispaltig mit den Mealie-Anweisungen), `PlanningScreen` (`PlanningState`, dunkle
  Kopfkarte mit Übersichtsleiste, Schieberegler, Zeitleiste mit −/+ und Terminen; ab 840 dp zweispaltig),
  `BakeScreen` (laufender Backvorgang, Teilen, `BakeTile` für die Startseite), `ImportScreen` (geteilter Link), `SettingsScreen` (inkl. Kalenderauswahl),
  `Common.kt`, `theme/`.

## Geplant (Reihenfolge)

1. ~~Mealie: Rezeptliste, Backplan in `extras.brot_timer`, Editor~~ (erledigt; Speichern per PATCH ist
   noch nicht gegen ein echtes Mealie getestet).
2. ~~Planungsansicht mit Kalendern~~ (erledigt; noch nicht gespeichert – das kommt mit den Backvorgängen).
3. ~~Wecker, Benachrichtigung mit „Erledigt“/„+15 min“, mehrere Backvorgänge~~ (erledigt; nicht auf echtem
   Gerät getestet).
4. ~~Live-Modus: Countdown, Wartezeit live dehnen, „Schon so weit“, Rückgängig, Vorwarnung~~ (erledigt; nicht auf
   echtem Gerät getestet).
5. ~~Teilen eines Backvorgangs als Link~~ (erledigt).
