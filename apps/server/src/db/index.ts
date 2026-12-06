import { existsSync, mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import Database from 'better-sqlite3';
import { drizzle } from 'drizzle-orm/better-sqlite3';
import { migrate } from 'drizzle-orm/better-sqlite3/migrator';
import * as schema from './schema.js';

export type Db = ReturnType<typeof createDb>['db'];

/** Opens (or creates) the database; ':memory:' for tests. */
export function createDb(file: string) {
  if (file !== ':memory:') mkdirSync(join(file, '..'), { recursive: true });
  const client = new Database(file);
  client.pragma('journal_mode = WAL');
  client.pragma('foreign_keys = ON');
  client.pragma('busy_timeout = 5000');
  const db = drizzle(client, { schema });
  return { db, client, close: () => client.close() };
}

export function runMigrations(db: Db, folder?: string): void {
  // Source layout: src/db/index.ts, bundled layout: dist/main.js – both next to apps/server/drizzle.
  const candidates = [new URL('../../drizzle', import.meta.url), new URL('../drizzle', import.meta.url)].map((u) => fileURLToPath(u));
  const migrationsFolder = folder ?? process.env.MIGRATIONS_DIR ?? candidates.find((c) => existsSync(`${c}/meta/_journal.json`)) ?? candidates[0]!;
  migrate(db, { migrationsFolder });
}
