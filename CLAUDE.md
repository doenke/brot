# Brot-Timer – Hinweise für Claude

PWA, die Brotrezepte aus Mealie in einen Zeitplan übersetzt und die Handgriffe per CalDAV in die
Kalender der Haushaltsmitglieder schreibt. Docker-Container hinter Nginx Proxy Manager.

## Arbeitsweise

- Antworten an den Nutzer auf Deutsch; direkt auf `main` arbeiten, kleine Commits.
- Alles, was Nutzer sehen (UI, Fehlermeldungen, README), ist Deutsch; Code, Bezeichner und
  Kommentare Englisch.
- README bei jeder Funktionsänderung mitpflegen (Stil wie `doenke/shopping`).
- Keine persönlichen Domains in Repo-Dateien (Beispiele mit `example.org`), keine Secrets.
- Nichts von fremden Servern laden (Schriften über `@fontsource-variable/*` mitgebaut).
- Prüfen: `pnpm typecheck && pnpm test && pnpm build`, Formatierung `pnpm format` (CI prüft `format:check`).
- Icons aus `apps/web/public/icon.svg` erzeugen: `node scripts/icons.mjs`.
- DB-Schema ändern: `apps/server/src/db/schema.ts`, dann `pnpm db:generate` (Migration in
  `apps/server/drizzle/`, läuft beim Start).

## Versionierung (x.yy.zzz)

- `x` – Hauptversion, nur von Hand in `versions.json` (`major`); bei neuer Hauptversion `since` auf den Tag setzen.
- `yy` – Tage (Europe/Berlin) seit `since` mit Änderungen an `paths`; aus der Git-Historie gezählt, nie von Hand.
- `zzz` – CI-Lauf (`GITHUB_RUN_NUMBER`), lokal `0`.

`node scripts/version.mjs app`. Die CI setzt damit den Image-Tag `ghcr.io/doenke/brot:<version>` (plus
`latest`), baut die Version ein (Einstellungen unten, `/healthz`) und den Cache-Namen des Service Workers.
Cloud-Sitzungen klonen flach: vor dem Rechnen `git fetch --unshallow origin`, oder die Version aus der
CI-Zusammenfassung ablesen. Neue Ordner der App in `paths` ergänzen. Nach einem Push dem Nutzer die
Version aus der CI nennen.

## Landkarte

pnpm-Monorepo: `packages/shared` (Typen, zod-Schemas, später Plan-Schema und Zeitplan-Rechnung),
`apps/server` (Fastify 5, Drizzle, SQLite über better-sqlite3), `apps/web` (React 19, Vite, eigener
Service Worker `src/sw.ts`: Netz zuerst, Cache nur offline/nach 4 s).

- **Anmeldung**: `apps/server/src/auth/` – OIDC (Pocket ID, PKCE), Sessions in der DB, Avatare lokal
  gespiegelt (nur vom Issuer-Host). Admins = Gruppe `OIDC_ADMIN_GROUP`.
- **Haushalte**: 1:1 die Regeln der Shopping-App (`auth/households.ts`): Claim `household` > Gruppe
  `OIDC_OWNER_GROUP` > eigener Haushalt. Jeder Benutzer hat genau einen Haushalt. Nachtruhe je Haushalt.
  Haushaltswechsel bei der Anmeldung ruft `onHouseholdChange` (CalDAV-Termine aufräumen).
- **Healthcheck**: `GET /healthz` (DB + beschreibbares `DATA_DIR`), `GET /healthz/live`.
- Tests: `apps/server/test/*.test.ts` (SQLite im Speicher, `DEV_LOGIN` über `test/helpers.ts`).

## Geplant (Reihenfolge)

1. Mealie: Rezepte (Tag/Kategorie „Brot“), Backplan als JSON-String in `extras.brot_timer`.
2. Planungsansicht (Entwurf: Artifact „Brot-Timer Planungsansicht“), Start/Fertig, Wartezeiten dehnen, Nachtruhe.
3. CalDAV je Benutzer (App-Passwort AES-GCM mit `ENCRYPTION_KEY`), Termine je Handgriff,
   UID `brot-<bakeId>-<n>@<Host aus PUBLIC_URL>`, PUT/DELETE, Status je Benutzer.
4. Live-Modus (Erledigt, +15 min, mehrere Backvorgänge).
