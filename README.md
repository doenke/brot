<img src="apps/web/public/icon-192.png" alt="" width="96" height="96">

# Brot-Timer 🍞

Brot-Timer ist dein Backplan für richtiges Brot: Sauerteig ansetzen, Vorteig, kneten,
dehnen und falten, Stockgare, formen, Stückgare, backen. Viele kurze Handgriffe, dazwischen
lange Wartezeiten – und irgendwie landet das Falten immer um halb drei nachts. Brot-Timer
nimmt deine Rezepte aus Mealie, rechnet daraus einen Zeitplan und lässt dich ihn so schieben,
dass jeder Handgriff in den Tag fällt. Dann stehen die Schritte als Termine mit Erinnerung in
den Kalendern aller im Haushalt.

Kurz gesagt: „Samstag um 11 soll das Brot fertig sein“ – und dein Handy sagt dir, wann du
den Vorteig ansetzen musst.

| Rezepte | Planen | Live | Einstellungen |
| --- | --- | --- | --- |
| ![Brotrezepte aus Mealie](docs/screenshots/rezepte.png) | ![Planungsansicht mit Übersichtsleiste und Nachtstunden](docs/screenshots/planen.png) | ![Laufender Backvorgang mit „Nächster Schritt in …“](docs/screenshots/live.png) | ![Kalender-Zugang und Haushalt](docs/screenshots/einstellungen.png) |

> Screenshots folgen, sobald die Ansichten fertig sind.

## Was Brot-Timer für dich macht

- **Rezepte aus Mealie** – alle Rezepte mit dem Tag oder der Kategorie „Brot“, ohne
  Abtippen. Mealie bleibt die einzige Quelle.
- **Ein Backplan je Rezept** – Schritt für Schritt: was du tust und wie lange, und wie lange
  danach gewartet wird, mit Spanne („Stockgare 2–4 Stunden, ideal 3“). Der Plan liegt im
  Rezept in Mealie; den Editor dafür hat die App, mit den Mealie-Anweisungen als Vorlage daneben.
- **Schieben statt rechnen** – Start verschieben oder sagen, wann das Brot fertig sein soll.
  Wartezeiten innerhalb ihrer Spanne dehnen oder kürzen. Die Nachtstunden siehst du als dunkle
  Bänder, ein Handgriff in der Nachtruhe wird rot.
- **Termine im eigenen Kalender** – „In Kalender übernehmen“ schreibt jeden Handgriff als
  Termin mit Erinnerung in die Kalender aller im Haushalt, die das wollen (CalDAV, z. B.
  Nextcloud). Wer den Plan ändert, ändert die Termine bei allen.
- **Live dabei** – „Nächster Schritt in 40 min“, ein Tipp auf „Erledigt“ plant den Rest ab
  jetzt neu, „+15 min“ gibt dem Teig mehr Zeit. Mehrere Brote gleichzeitig gehen auch.
- **Für den ganzen Haushalt** – Backvorgänge gehören dem Haushalt, alle sehen und ändern sie.
  Die Nachtruhe stellt ihr gemeinsam ein (Standard 23–7 Uhr).
- **Für sich bleiben** – läuft auf deinem Server, Anmeldung über dein Pocket ID, kein Tracking,
  keine fremden Server (auch keine Webfonts von außen).
- **Als App installieren** – Brot-Timer ist eine PWA: im Browsermenü „Zum Startbildschirm
  hinzufügen“, auf Android wie eine normale App.

## Für wen ist das?

Brot-Timer passt zu dir, wenn du ...

- Sauerteig- oder Vorteigbrote backst und den Zeitplan bisher auf einem Zettel ausrechnest,
- schon einmal um 3 Uhr nachts aufgestanden bist, um Teig zu falten,
- deine Rezepte in Mealie hast,
- mit anderen zusammen backst und alle wissen sollen, wann was dran ist,
- selbst hostest und einen CalDAV-Kalender (z. B. Nextcloud) hast.

## Schnellstart mit Docker

```bash
cp .env.example .env
cp compose.example.yml compose.yml
# In .env mindestens PUBLIC_URL, SESSION_KEY, ENCRYPTION_KEY, OIDC_ISSUER und OIDC_CLIENT_ID setzen
docker compose up -d
docker compose ps   # zeigt nach ein paar Sekunden „healthy“
```

Die App lauscht auf Port **38417** (Image `ghcr.io/doenke/brot`). Die Daten liegen in einer
SQLite-Datei unter `/data/container/brot-timer/data`.

## Ein erster Rundgang

### 1. Anmelden

„Mit Kanonenwiese SSO anmelden“ (bzw. deinem Anbieter). Dein Profilbild kommt mit, und du
landest automatisch in deinem Haushalt.

### 2. Haushalt und Nachtruhe

Unter *Einstellungen* (Profilbild oben rechts) siehst du, wer mit dir im Haushalt ist, kannst
ihn umbenennen und die Nachtruhe einstellen, z. B. 22:30 bis 6:30 Uhr.

### 3. Rezept wählen und planen *(in Arbeit)*

### 4. In den Kalender *(in Arbeit)*

### 5. Backen *(in Arbeit)*

## Login über OIDC

In Pocket ID einen neuen OIDC-Client anlegen:

- **Callback-URL:** `https://brot.example.org/auth/callback` (deine `PUBLIC_URL` + `/auth/callback`)
- **Öffentlicher Client** mit PKCE – dann bleibt `OIDC_CLIENT_SECRET` leer. Ein vertraulicher
  Client geht auch, dann das Secret eintragen.
- **Allowed User Groups:** die Gruppen, die backen dürfen (z. B. `familie`).

Die App fragt die Scopes `openid profile email groups` an. Wer in der Gruppe `admins` ist
(`OIDC_ADMIN_GROUP`), ist Admin. Das Profilbild erscheint in der App; der Server holt es selbst
ab, das Handy spricht nie direkt mit Pocket ID.

**Haushalte** funktionieren genau wie in der [Shopping-App](https://github.com/doenke/shopping):
Wer in der Gruppe `OIDC_OWNER_GROUP` ist, teilt sich einen Haushalt, alle anderen bekommen
einen eigenen. Ist die Gruppe leer, sind alle in einem Haushalt. Ein Custom Claim `household`
am Benutzer oder an einer Gruppe legt einen Haushalt ausdrücklich fest. Mit denselben Werten
bilden beide Apps dieselben Haushalte.

## Kleine Konfiguration, große Wirkung

| Einstellung | Wofür? |
| --- | --- |
| `PUBLIC_URL` | Adresse der App, z. B. `https://brot.example.org` |
| `SESSION_KEY` | Signiert die Login-Cookies (`openssl rand -base64 32`) |
| `ENCRYPTION_KEY` | Verschlüsselt die CalDAV-App-Passwörter (`openssl rand -base64 32`), nicht mehr ändern |
| `OIDC_ISSUER`, `OIDC_CLIENT_ID` | Dein Pocket ID und der Client von oben |
| `OIDC_PROVIDER_NAME` | Text auf dem Anmeldeknopf, z. B. `Kanonenwiese SSO` |
| `OIDC_OWNER_GROUP` | Gruppe für den gemeinsamen Haushalt; leer = alle in einem |
| `TRUSTED_PROXY` | `true` hinter Nginx Proxy Manager |

Alle Werte mit Erklärung: [.env.example](.env.example).

---

## Betriebsecke

### Reverse Proxy (z. B. Nginx Proxy Manager)

Einen Proxy Host `brot.example.org` auf `http://<host>:38417` anlegen und **Force SSL**
einschalten – ohne HTTPS gibt es keinen Service Worker und damit keine installierbare App.

### Wichtige Hinweise für den Betrieb

- `ENCRYPTION_KEY` nach dem ersten Start nicht mehr ändern, sonst müssen alle ihr
  CalDAV-App-Passwort neu eingeben.
- Backup: der Ordner `/data/container/brot-timer/data` (SQLite-Datei `brot.db` samt `-wal`).
- Updates: neues Image ziehen und neu starten. Die App im Browser holt sich die neue Version
  still von selbst. Welche Version läuft, steht unten in den Einstellungen und in `/healthz`.
- Healthcheck: `https://brot.example.org/healthz` (z. B. für Uptime Kuma) – 200 mit Version,
  wenn Datenbank und Datenordner in Ordnung sind, sonst 503.
- `DEV_LOGIN=true` erlaubt die Anmeldung nur mit einem Namen – **niemals in Produktion**.

## Lizenz

[MIT](LICENSE)
