<img src="docs/icon-192.png" alt="" width="96" height="96">

# Brot-Timer 🍞

Brot-Timer ist dein Backplan für richtiges Brot, als App auf Handy und Tablet: Sauerteig
ansetzen, Vorteig, kneten, dehnen und falten, Stockgare, formen, Stückgare, backen. Viele
kurze Handgriffe, dazwischen lange Wartezeiten – und irgendwie landet das Falten immer um halb
drei nachts. Brot-Timer nimmt deine Rezepte aus Mealie, rechnet daraus einen Zeitplan und lässt
dich ihn so schieben, dass jeder Handgriff in den Tag fällt. Dann weckt dich das Handy zu jedem
Schritt.

Kurz gesagt: „Samstag um 11 soll das Brot fertig sein“ – und dein Handy sagt dir, wann du den
Vorteig ansetzen musst.

**Projektseite mit Download:** [brot.kanonenwiese.de](https://brot.kanonenwiese.de/) – kostenlos,
kein Konto, kein Tracking, keine Werbung.

| Rezepte | Planen | Backen | Geteilt |
| --- | --- | --- | --- |
| ![Startseite mit Brotrezepten aus Mealie](docs/screenshots/rezepte.png) | ![Planungsansicht mit Übersichtsleiste, Nachtstunden und Zeitleiste](docs/screenshots/planen.png) | ![Laufender Backvorgang mit Countdown der Gare, −/+ und „Schon so weit“](docs/screenshots/backen.png) | ![Geteilter Backvorgang zum Übernehmen](docs/screenshots/geteilt.png) |

## Was Brot-Timer für dich macht

- **Rezepte aus Mealie** – alle Rezepte mit dem Tag oder der Kategorie „Brot“, ohne Abtippen.
  Mealie bleibt die einzige Quelle.
- **Ein Backplan je Rezept** – Schritt für Schritt: was du tust und wie lange, und wie lange
  danach gewartet wird, mit Spanne („Stockgare 2–4 Stunden, ideal 3“), auf Wunsch mit
  Zwischengriffen („dabei 2× Dehnen und Falten“). Der Plan liegt im Rezept
  in Mealie, damit ihn alle nutzen können; den Editor dafür hat die App, mit den
  Mealie-Anweisungen als Vorlage daneben – auf dem Tablet nebeneinander. Haben die Schritte in
  Mealie schon Zeiten, nimmt die App die gleich mit – planen geht dann auch ganz ohne eigenen Plan.
- **Schieben statt rechnen** – Start verschieben oder sagen, wann das Brot fertig sein soll.
  Wartezeiten innerhalb ihrer Spanne dehnen oder kürzen. Die Nacht siehst du als dunkle Bänder,
  ein Handgriff in deiner Nachtruhe wird rot. Ein Tipp, und die App sucht die nächste Zeit
  ohne Nachtgriff.
- **Deine Termine daneben** – wähle Kalender von deinem Gerät aus, und ihre Termine erscheinen
  im Plan. So siehst du, dass das Falten mit dem Zahnarzt kollidiert. Brot-Timer liest nur,
  er trägt nichts ein.
- **Wecker für jeden Handgriff** – klingelt wie eine Wecker-App, auf dem Sperrbildschirm groß mit
  „Erledigt“ und „+15 min“ (auch mit Teigfingern zu treffen). „Erledigt“ plant den Rest ab jetzt
  neu. Mehrere Brote gleichzeitig gehen auch. Ein Probealarm zeigt vorher, ob alles klingelt.
- **Live während der Gare** – Countdown bis zum nächsten Handgriff, Wartezeit unterwegs
  verlängern oder kürzen, „Schon so weit“, Rückgängig und auf Wunsch eine Vorwarnung. Der
  Countdown steht auch als laufende Benachrichtigung oben im Handy.
- **Zutaten im Handgriff** – zu „Hauptteig kneten“ steht gleich dabei, was hineinkommt.
- **Widget** – der nächste Handgriff mit Countdown und fällige Sauerteige auf dem Startbildschirm.
- **Aus jedem Brot lernen** – am Ende „Wie war’s?“: Sterne, Notiz und die tatsächlichen
  Wartezeiten landen in Mealie, auf Wunsch als neue Idealzeit im Backplan.
- **Zusammen backen per Teilen** – schick einen Backvorgang über Signal, WhatsApp & Co. Wer
  ihn öffnet, hat Plan und Wecker auf dem eigenen Handy. Ohne App zeigt der Link den Zeitplan
  im Browser.
- **Sauerteig-Erinnerung** – alle x Tage ab einem Startdatum, für mehrere Sauerteige
  nebeneinander, mit „Aufgefrischt“ direkt in der Benachrichtigung.
- **Backplan per Claude** *(freiwillig)* – mit eigenem Anthropic-Schlüssel schlägt Claude beim
  Anlegen eines Plans die Schritte aus dem Rezepttext vor; du prüfst und speicherst.
- **Für sich bleiben** – kein Server, kein Konto, kein Tracking. Die App spricht nur mit deinem
  Mealie (und, nur wenn du einen Schlüssel hinterlegst, mit Claude); Token und Schlüssel liegen
  verschlüsselt auf dem Gerät.

## Für wen ist das?

Brot-Timer passt zu dir, wenn du ...

- Sauerteig- oder Vorteigbrote backst und den Zeitplan bisher auf einem Zettel ausrechnest,
- schon einmal um 3 Uhr nachts aufgestanden bist, um Teig zu falten,
- deine Rezepte in Mealie hast,
- ein Android-Gerät ab Android 11 hast (Handy oder Tablet).

## Installieren mit Obtainium

1. **[Obtainium](https://github.com/ImranR98/Obtainium) installieren**, falls noch nicht da.
2. **App hinzufügen** → als Quelle `https://brot.kanonenwiese.de/` eintragen (Quelle „HTML“)
   → *Hinzufügen*. Wer lieber GitHub nimmt: `https://github.com/doenke/brot` geht genauso.
3. **Installieren.** Android fragt einmal, ob Obtainium Apps installieren darf.

Neue Versionen findet Obtainium von selbst. Die aktuelle APK liegt auch direkt auf der
[Projektseite](https://brot.kanonenwiese.de/), alle Versionen unter
[Releases](https://github.com/doenke/brot/releases).

## Ein erster Rundgang

### 1. Mealie verbinden

In Mealie unter *Profil → API-Tokens* ein Token erzeugen. In Brot-Timer unter *Einstellungen*
die Mealie-Adresse (`https://…`) und das Token eintragen, *Speichern und testen*. „Verbunden als
…“ heißt: passt. Darf dein Mealie-Benutzer Rezepte ändern, kannst du später auch Backpläne
anlegen.

### 2. Nachtruhe einstellen

Ebenfalls in den *Einstellungen*: von wann bis wann du keine Handgriffe willst, Standard 23 bis
7 Uhr, und unter *Kalender* welche Kalender deines Geräts beim Planen erscheinen sollen.

### 3. Backplan anlegen

Auf der Startseite stehen alle Rezepte mit dem Tag oder der Kategorie „Brot“ (in den
Einstellungen änderbar). Haben die Schritte in Mealie Zeiten, steht dort schon ein Plan daraus:
kurze Schritte (bis 20 min) sind Handgriffe, längere 10 Minuten Arbeit und der Rest Wartezeit,
der letzte Schritt (meist das Backen) zählt ganz. Steht im Text eine Spanne wie „2–3 Stunden“,
wird sie zur Spanne der Wartezeit. Damit kannst du gleich planen; für den Feinschliff
Rezept antippen → *Backplan anlegen*. Mit *Aus den Mealie-Schritten
vorbelegen* bekommst du je Anweisung einen Schritt als Startpunkt. Für jeden Handgriff trägst du
ein, wie lange er dauert, und ob danach gewartet wird: Name der Wartezeit („Stockgare“), dazu
Minimum, ideal und Maximum. Zeiten gehen als `45`, `1:30` oder `2h`; Minimum und Maximum leer
lassen heißt feste Wartezeit.

**Zwischengriffe**: Mit *Dabei Zwischengriffe* bekommt eine Wartezeit kurze Handgriffe, z. B.
„120 Minuten Stockgare, dabei 2× Dehnen und Falten“. Ohne Angabe bei *Alle* verteilt die App sie
gleichmäßig (bei 2 h also nach 40 und 80 Minuten, bei 3 h nach 60 und 120), mit *Alle 30* kommen
sie im festen Abstand. Sie zählen zur Wartezeit und dürfen ebenfalls nicht in die Nachtruhe fallen.
Beim Planen stehen sie mit Uhrzeit unter der Wartezeit, beim Backen klingelt für jeden ein
eigener Wecker. Steht in einer Mealie-Anweisung „dabei 2x dehnen und falten“ oder „dreimal falten,
alle 30 Minuten“, übernimmt die App das von selbst. *Speichern* schreibt den Plan ins Rezept in Mealie – die übrigen
Angaben des Rezepts bleiben unangetastet.

**Nebenbei (vorher erledigen)**: Manche Rezepte laufen nicht in einer Reihe. Quellstück,
Kochstück oder das Vorheizen passieren parallel und müssen nur rechtzeitig vor einem Schritt fertig
sein. Mit *+ Vorher erledigen* hängst du so eine Nebenaufgabe an einen Schritt, z. B. „Quellstück
ansetzen, 8 bis 16 Stunden vor *Hauptteig kneten*“ oder „Ofen vorheizen, 45 bis 60 Minuten vor
*Backen*“. Beim Planen legt die App sie innerhalb dieser Spanne möglichst nah ans Ideal, aber
nicht in die Nachtruhe. Sie stehen eingerückt vor ihrem Schritt in der Zeitleiste und als dünne
zweite Spur in der Übersichtsleiste. Beim Backen bekommt jede Nebenaufgabe einen eigenen Wecker mit
*Erledigt* und *+15 min* und rutscht mit, wenn sich ihr Schritt verschiebt.

**Zutaten**: Unter jedem Handgriff öffnet *Zutaten zuordnen* die Zutatenliste des Rezepts zum
Antippen. Beim Backen stehen die gewählten Zutaten beim Handgriff, im Wecker und während der
Wartezeit davor schon als „Schon bereitlegen“. Hast du in Mealie Zutaten mit Anweisungen
verknüpft, übernimmt die App das von selbst; Claude ordnet sie beim Vorschlag ebenfalls zu.

**Mit Claude** *(freiwillig)*: Hinterlegst du in den Einstellungen unter *Claude* einen eigenen
Anthropic-API-Schlüssel (platform.claude.com → API Keys), fragt die App beim ersten Öffnen eines
Rezepts ohne Plan: *Backplan mit Claude erstellen?* Claude liest Name, Zutaten und Anleitung und
schlägt Handgriffe, Wartezeiten mit Spanne und Zwischengriffe vor (Modell Claude Opus 5.6). Quellstück,
Kochstück und Vorheizen legt Claude als Nebenaufgaben an. Das Vorheizen kommt immer dazu, auch wenn
das Rezept es nicht nennt: 45 bis 60 Minuten vor dem Backen. Wird mit Dampf gebacken, teilt Claude das Backen
in *Einschießen und mit Dampf backen* (10 Minuten) und *Dampf ablassen und fertig backen*, damit
nach 10 Minuten ein Wecker ans Dampfablassen erinnert. Der
Vorschlag landet im Editor, ist noch nicht gespeichert und lässt sich frei ändern; *Mit Claude*
oben im Editor holt jederzeit einen neuen. Dabei geht nur der Rezepttext an Anthropic, die Kosten
(meist wenige Cent je Plan) laufen über dein Anthropic-Konto. Ohne Schlüssel bleibt alles wie
gehabt.

### 4. Planen

Rezept antippen → *Backen planen*. Oben siehst du Start und Fertig, darunter den ganzen
Backvorgang als Balken: Nächte dunkel, Handgriffe hell, Wartezeiten gedämpft, Handgriffe in der
Nachtruhe rot, Termine als farbige Striche. Die App schlägt den ersten Start ab jetzt vor, bei
dem kein Handgriff in die Nacht fällt.

- *Start* oder *Brot fertig* antippen, um Tag und Uhrzeit festzulegen. Was du festlegst, bleibt
  stehen; ändern sich Wartezeiten, verschiebt sich das andere Ende.
- Mit dem Schieberegler bis zu 12 Stunden früher oder später, in Viertelstunden.
- Mit − und + eine Wartezeit innerhalb ihrer Spanne kürzen oder dehnen.
- *Ohne Nachtgriff planen* sucht die nächste Zeit, bei der alle Handgriffe außerhalb der
  Nachtruhe liegen, und passt dafür auch Wartezeiten an.

Termine, die mit einem Handgriff zusammenfallen, stehen direkt beim Schritt.

### 5. Backen

In der Planung *Backen starten und Wecker stellen*. Beim ersten Mal fragt Android, ob Brot-Timer
Benachrichtigungen schicken darf – bitte erlauben. Für jeden Handgriff klingelt dann ein Wecker
wie bei einer Wecker-App, am Ende noch einmal für „Brot fertig“: der Weckton läuft in Schleife
über die Wecker-Lautstärke (auch wenn das Handy auf lautlos steht) und vibriert, bis du einen
Knopf drückst, die App öffnest oder die Benachrichtigung wegwischst, höchstens 10 Minuten.

- **Im Ofen**: Beim letzten Schritt heißt der Knopf *Im Ofen*. Die Backzeit läuft ab dann, der
  Countdown zeigt „Im Ofen · raus um 14:45“, und am Ende klingelt der Wecker: Brot aus dem Ofen.
  Ist es früher fertig, beendet *Ist raus* den Backvorgang.
- **Erledigt** in der Benachrichtigung oder in der App: die Wartezeit danach beginnt jetzt, alle
  weiteren Wecker rücken mit.
- **+15 min**: dieser und alle folgenden Handgriffe eine Viertelstunde später.
- Reagierst du nicht, klingelt der nächste Wecker trotzdem zur geplanten Zeit.

Während eine Gare läuft, zeigt die App einen großen Countdown bis zum nächsten Handgriff, einen
Fortschrittsbalken und den Rahmen des Rezepts (*frühestens … · spätestens …*):

- **−/+** verkürzt oder verlängert die laufende Wartezeit in Rezept-Schritten, aber nur innerhalb
  dieses Rahmens. Alles Weitere rückt mit.
- **Schon so weit**: Der Teig ist früher fertig? Dann ist der nächste Handgriff jetzt dran.
  Vor dem ersten Schritt heißt der Knopf *Jetzt anfangen* und zieht den ganzen Plan nach vorn.
- **Rückgängig**: Nach jedem Tipp (Erledigt, +15 min, −/+, Schon so weit) kann man ihn unten
  für einen Moment zurücknehmen.
- Ganz oben führt **Rezept in Mealie öffnen** zur Rezeptseite in Mealie (Zutaten, Fotos, Notizen).
- Der Bildschirm bleibt an, solange der Backvorgang offen ist. Das ist praktisch fürs Tablet
  in der Küche.
- Jeder Backvorgang hat **genau eine Benachrichtigung**: Sie zeigt den Countdown, wird kurz vor dem
  Handgriff zur Vorwarnung, dann zum Wecker und nach *Erledigt* oder *+15 min* wieder zum Countdown.
  Daneben gibt es nichts zu stapeln. Laufen mehrere Brote oder meldet sich ein Sauerteig, fasst
  Android die Benachrichtigungen zusammen – oben steht dann immer die, bei der als Nächstes etwas
  zu tun ist, die übrigen folgen nach Uhrzeit sortiert.
- Oben im Handy steht solange diese **laufende Benachrichtigung** mit Countdown: „Stockgare ·
  Roggenmischbrot – noch 1:12 – Danach: Formen um 14:30“ (ab Android 16 auch als Live-Anzeige
  in der Statusleiste).
- Ist das Handy gesperrt, erscheint der Wecker **bildschirmfüllend** mit großen Knöpfen
  *Erledigt*, *+15 min* und *Nur Ton aus* – wie bei der Wecker-App.

**Wie war’s?** Ist das Brot fertig, fragt die App nach: Sterne, eine Notiz und – sofern du die
Handgriffe mit *Erledigt* abgeschlossen hast – wie lange die Wartezeiten wirklich gedauert haben
(„Stockgare 3 h 45 statt 3 h“). Deutlich abweichende Zeiten sind zum Übernehmen angehakt. *In
Mealie eintragen* schreibt den Backvorgang mit Notiz in den Verlauf des Rezepts (wie „Gemacht“
in Mealie) und setzt bei angehakten Zeiten die Idealzeit im Backplan neu; Minimum und Maximum
wachsen mit, falls nötig.

In den Einstellungen unter **Wecker** lässt sich eine **Vorwarnung** 5, 10, 15 oder 30 Minuten
vor jedem Handgriff einschalten: ein leiser Hinweis mit „+15 min“, den der eigentliche Wecker
dann ersetzt. *Ton und Vibration* öffnet die Android-Einstellungen der Kanäle.

**Klingelt der Wecker?** Ebenfalls in den Einstellungen prüft die App alles, was einen Wecker
ausbremsen kann: Benachrichtigungen, Vollbild-Wecker, Akku-Optimierung und Wecker-Lautstärke,
jeweils mit einem Knopf, der direkt zur passenden Android-Einstellung führt. Auf Samsung-Geräten
steht zusätzlich der Hinweis, Brot-Timer unter *Akku → Hintergrund-Nutzungslimits → Nie
schlafende Apps* einzutragen (das kann die App nicht selbst prüfen). Stimmt etwas nicht, zeigt
die Startseite „Wecker könnten ausfallen“. **Probealarm in 10 Sekunden** klingelt genau wie ein
echter Wecker – am besten danach das Handy sperren.

**Widget**: Lange auf den Startbildschirm tippen → *Widgets* → *Brot-Timer*. Es zeigt jeden
laufenden Backvorgang mit dem nächsten Handgriff und einem Countdown, darunter Sauerteige, die
fällig sind, in der Gärbox stehen oder innerhalb eines Tages dran sind (höchstens vier Zeilen,
das Dringendste oben). Antippen öffnet den Backvorgang bzw. den Sauerteig.

Laufende Backvorgänge stehen oben auf der Startseite; mehrere gleichzeitig gehen. Jeder hat eine
eigene Kopie des Plans – ändert jemand das Rezept in Mealie, bleibt der laufende Backvorgang, wie
er ist. Nach einem Neustart des Handys stellt die App die Wecker von selbst wieder.

### 6. Zusammen backen

Im laufenden Backvorgang oben auf *Teilen* tippen und den Link über Signal, WhatsApp & Co.
verschicken. Wer ihn mit Brot-Timer öffnet, sieht den Zeitplan und übernimmt ihn mit einem Tipp –
dann klingeln die Wecker auch dort. Ohne App zeigt der Link den Zeitplan im Browser, mit Knopf zum
Öffnen in der App und zur Installation.

Der ganze Backvorgang steckt im Link hinter dem `#` (`https://brot.kanonenwiese.de/teilen/#…`);
der Server bekommt ihn nie zu sehen, und die Seite lädt nichts nach. Teilt jemand denselben Backvorgang noch einmal (z. B. nach „+15 min“),
übernimmst du einfach die neuen Zeiten.

Ist Brot-Timer installiert, öffnet Android den Link direkt in der App. Das klappt, weil die
Projektseite unter `/.well-known/assetlinks.json` bestätigt, dass die App zu ihr gehört. Landet er
doch im Browser, auf der Seite *In Brot-Timer öffnen* tippen.

### 7. Sauerteig auffrischen

Auf der Startseite unter **Sauerteig** → *Erinnerung anlegen* (bzw. *+ Sauerteig*; geht auch ohne Mealie): Name
(„Roggensauer“), *Auffrischen alle* x Tage, das erste Mal und die Uhrzeit. Zur Uhrzeit kommt ein
Wecker (2 Minuten Weckton) mit **Aufgefrischt** und **In 1 h**. Bleibt er liegen, steht der Sauerteig auf der
Startseite als fällig und die App erinnert am nächsten Tag noch einmal. Nach dem Auffrischen
beginnt der Rhythmus neu: das nächste Mal ist dann x Tage nach heute. Mehrere Sauerteige
(Roggen, Weizen, Lievito madre …) bekommen je ihre eigene Erinnerung. Antippen öffnet den
Sauerteig zum Ändern oder Entfernen; *Jetzt aufgefrischt* lässt sich dort kurz rückgängig machen.

**Gärbox → Kühlschrank**: Nach dem Auffrischen reift der Sauerteig in der Gärbox. Mit *Danach in
den Kühlschrank* (Standard: an) klingelt es nach *frühestens* 8 Stunden und, falls er dann noch
nicht drin ist, nach *spätestens* 12 Stunden noch einmal (beides in halben Stunden einstellbar).
Die Kachel auf der Startseite zeigt solange „In der Gärbox, in den Kühlschrank 02:00–06:00“;
**Im Kühlschrank** (in der Kachel, auf der Sauerteig-Seite oder im Wecker) beendet das, **In 1 h**
verschiebt die Erinnerung.

## Was Brot-Timer nicht kann

- Kein gemeinsamer Live-Stand: Wer einen Backvorgang geteilt bekommt, hat eine Kopie. Drückt
  die andere Person „+15 min“, kommt das nicht automatisch bei dir an – einfach neu teilen.
- Keine Termine eintragen, nur Kalender anzeigen.
- Kein iPhone.

---

## Technische Doku

### Aufbau

Native Android-App in Kotlin mit Jetpack Compose, ab Android 11 (API 30), Paket
`de.kanonenwiese.brot`. Einstellungen in DataStore, das Mealie-Token AES-GCM-verschlüsselt mit
einem Schlüssel im Android-Keystore (nicht im Backup). Schriften (Bricolage Grotesque, Inter,
beide OFL, siehe `docs/licenses/`) sind eingebaut.

Bauen: `./gradlew assembleDebug`, Tests: `./gradlew testDebugUnitTest`. Version x.yy.zzz aus
`scripts/version.mjs` (siehe `CLAUDE.md`), steht in der App unten in den Einstellungen.

### Eigener Signierschlüssel (einmalig)

Obtainium aktualisiert nur, wenn jede Version mit demselben Schlüssel signiert ist. Den Schlüssel
erzeugst du einmal selbst und legst ihn als Secret ins Repo – **gut aufheben**, ohne ihn lassen
sich keine Updates mehr installieren:

```bash
keytool -genkeypair -v -keystore brot-release.jks -alias brot -keyalg RSA -keysize 4096 -validity 36500
base64 -w0 brot-release.jks > brot-release.jks.b64
```

Im Repo unter *Settings → Secrets and variables → Actions* anlegen:

| Secret | Inhalt |
| --- | --- |
| `BROT_KEYSTORE_BASE64` | Inhalt von `brot-release.jks.b64` |
| `BROT_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `BROT_KEY_ALIAS` | `brot` |
| `BROT_KEY_PASSWORD` | nur nötig, wenn der Schlüssel ein anderes Passwort hat als der Keystore |

Passt der Alias nicht genau, nimmt die CI den einzigen Schlüssel im Keystore.

Danach baut die CI bei jeder Änderung an der App ein signiertes Release `v<Version>`.

### Projektseite (Webspace)

Die Projektseite liegt im Ordner `web/`: Startseite mit Download, `teilen/` für geteilte
Backvorgänge und `.well-known/assetlinks.json` (Fingerabdruck des Signierschlüssels, damit Android
Teilen-Links direkt in der App öffnet). Der Workflow `deploy.yml` spiegelt sie per SFTP nach
`https://brot.kanonenwiese.de/` und legt die APK des neuesten Releases dazu – Einrichtung in
[DEPLOYMENT.md](DEPLOYMENT.md).

## Lizenz

[MIT](LICENSE). Schriften: SIL Open Font License, siehe [docs/licenses](docs/licenses).
