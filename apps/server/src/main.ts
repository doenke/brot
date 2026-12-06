import { join } from 'node:path';
import { buildApp } from './app.js';
import { purgeExpiredSessions } from './auth/session.js';
import { loadConfig } from './config.js';
import { createDb, runMigrations } from './db/index.js';

const config = loadConfig();
const { db, close } = createDb(join(config.DATA_DIR, 'brot.db'));
runMigrations(db);
const { app, avatars } = await buildApp({ config, db });
avatars.startScheduler();
await purgeExpiredSessions(db);

for (const signal of ['SIGINT', 'SIGTERM'] as const) {
  process.once(signal, async () => {
    await app.close();
    close();
    process.exit(0);
  });
}

await app.listen({ port: config.PORT, host: config.HOST });
