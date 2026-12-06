import { mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { buildApp } from '../src/app.js';
import { loadConfig, type Config } from '../src/config.js';
import { createDb, runMigrations } from '../src/db/index.js';

export async function testApp(env: Record<string, string> = {}, fetchImpl?: typeof fetch) {
  const dataDir = mkdtempSync(join(tmpdir(), 'brot-test-'));
  const config: Config = loadConfig({
    PUBLIC_URL: 'http://localhost:38417',
    SESSION_KEY: 'test-session-key-0123456789',
    ENCRYPTION_KEY: 'test-encryption-key-0123456789',
    DATA_DIR: dataDir,
    DEV_LOGIN: 'true',
    LOG_LEVEL: 'silent',
    WEB_DIST: join(dataDir, 'no-web'),
    ...env,
  });
  const { db, close } = createDb(':memory:');
  runMigrations(db);
  const { app } = await buildApp({ config, db, fetchImpl });
  return {
    app,
    db,
    config,
    close: async () => {
      await app.close();
      close();
    },
    /** Logs in via DEV_LOGIN and returns the cookie header. */
    login: async (name: string, opts: { household?: string; groups?: string[] } = {}) => {
      const res = await app.inject({ method: 'POST', url: '/auth/dev', payload: { name, ...opts } });
      if (res.statusCode !== 200) throw new Error(`login failed: ${res.body}`);
      const c = res.cookies.find((x) => x.name === 'brot_sid')!;
      return { cookie: `${c.name}=${c.value}` };
    },
  };
}
