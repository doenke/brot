# Webseite per SFTP aus GitHub

`.github/workflows/deploy.yml` spiegelt die Projektseite (Ordner `web/`) per SFTP
auf den Webspace unter `https://brot.kanonenwiese.de/`: neue und geänderte Dateien
werden hochgeladen, entfernte auf dem Server gelöscht. Dazu legt der Workflow die
APK des neuesten Releases nach `download/` und trägt Dateiname und Version in die
Startseite ein. Er läuft bei Änderungen an `web/` und nach jedem CI-Lauf auf `main`
(also auch nach einem neuen Release). Gearbeitet wird mit `lftp` direkt im Runner – keine
Action aus dem Marketplace, der man Zugangsdaten anvertrauen müsste.

## Secrets anlegen

Repository → Settings → Secrets and variables → Actions:

| Secret | Pflicht | Inhalt |
| --- | --- | --- |
| `SFTP_HOST` | ja | Hostname des Webspace, z.B. `ssh.example-hoster.de` |
| `SFTP_USER` | ja | Benutzername |
| `SFTP_REMOTE_DIR` | ja | Zielverzeichnis, z.B. `/www/brot` |
| `SFTP_KNOWN_HOSTS` | ja | Hostschlüssel des Servers (siehe unten) |
| `SFTP_KEY` | eins von beiden | privater SSH-Schlüssel, komplett inklusive der `-----BEGIN`-Zeile |
| `SFTP_PASSWORD` | eins von beiden | SFTP-Passwort, falls der Hoster keine Schlüssel anbietet |
| `SFTP_PORT` | nein | Standard 22 |

Ist `SFTP_KEY` gesetzt, wird der Schlüssel benutzt, sonst das Passwort.
Schlüssel sind vorzuziehen: sie lassen sich beim Hoster einzeln zurückziehen.

Beim Einfügen mitkopierte Leerzeichen und Zeilenumbrüche in `SFTP_HOST`,
`SFTP_USER`, `SFTP_PORT` und `SFTP_REMOTE_DIR` entfernt der Workflow selbst.
Enthält der Benutzername etwas anderes als Buchstaben, Ziffern und `. _ - @`,
bricht er mit einer verständlichen Meldung ab, statt ssh eine kaputte
Kommandozeile unterzuschieben.

**`SFTP_KNOWN_HOSTS`** verhindert, dass die Zugangsdaten an einen
untergeschobenen Server gehen. Ohne dieses Secret bricht der Workflow ab –
das ist Absicht.

Am einfachsten liefert der Workflow die Schlüssel selbst: Actions →
**Webseite per SFTP** → *Run workflow* → **Nur die Hostschlüssel des Servers
ausgeben** anhaken. Im Protokoll stehen dann die Fingerabdrücke zum Abgleich
mit den Angaben des Hosters und darunter die Zeilen, die vollständig in das
Secret gehören. Dafür genügt bereits ein gesetztes `SFTP_HOST`.

Lokal geht es auch mit

```bash
ssh-keyscan -p 2244 ssh.example-hoster.de
```

– aber Vorsicht: ältere `ssh-keyscan`-Versionen, etwa das mit Windows
gelieferte, scheitern an neueren Key-Exchange-Verfahren
(`choose_kex: unsupported KEX method …`) und geben dann **nur Kommentarzeilen
mit `#` aus, keinen einzigen Schlüssel**. Landet so etwas im Secret, meldet
ssh später „Host key verification failed". Der Workflow prüft deshalb vorab,
ob überhaupt eine Schlüsselzeile enthalten ist.

Bei einem abweichenden Port muss die Zeile mit `[host]:port` beginnen – genau
so, wie `ssh-keyscan -p` es ausgibt.
Fehlt das bei einem manuell gescannten Schlüssel (`ssh-keyscan` ohne `-p`),
ergänzt der Workflow die Schreibweise für genau diesen Host selbst. Findet ssh
trotzdem keinen passenden Eintrag, bricht der Workflow vor dem Upload ab und
zeigt, welche Hosts im Secret stehen und welche Fingerabdrücke der Server
anbietet.

## Erster Lauf

Actions → **Webseite per SFTP** → *Run workflow*, dabei **Nur anzeigen, was
hochgeladen und gelöscht würde** anhaken. Der Trockenlauf verändert nichts und
zeigt im Protokoll, welche Dateien angefasst würden – besonders die Zeilen
`Removing old file`. Erst wenn die Liste plausibel aussieht, ohne Haken
wiederholen.

Danach genügt ein Push auf `main`. Ein manueller Start funktioniert aus jedem
Branch.

## Wichtig zu wissen

- Der Workflow spiegelt **mit Löschen**. Zeigt `SFTP_REMOTE_DIR` versehentlich
  auf ein Verzeichnis mit anderen Inhalten, verschwinden diese. Deshalb ein
  eigenes Verzeichnis für die Subdomain verwenden; das Wurzelverzeichnis lehnt
  der Workflow ab.
- Übertragen wird nur der Ordner `web/`: Startseite, `teilen/` (Seite für
  geteilte Backvorgänge), `.well-known/assetlinks.json`, Bilder, Schriften und
  `download/` mit der aktuellen APK.
- `.well-known/assetlinks.json` muss unter
  `https://brot.kanonenwiese.de/.well-known/assetlinks.json` erreichbar sein.
  Darin steht der Fingerabdruck des Signierschlüssels der App; ändert sich der
  Schlüssel, muss er dort angepasst werden.
- Zwei Deploys gleichzeitig verhindert die `concurrency`-Gruppe.
