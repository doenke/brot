import { constants } from 'node:fs';
import { access } from 'node:fs/promises';
import { existsSync } from 'node:fs';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import cookie from '@fastify/cookie';
import fastifyStatic from '@fastify/static';
import { householdPatch, type Household, type Me, type Person } from '@brot/shared';
import { asc, eq, sql } from 'drizzle-orm';
import Fastify, { type FastifyReply, type FastifyRequest } from 'fastify';
import { ZodError } from 'zod';
import { AvatarService, avatarPath } from './auth/avatar.js';
import { authRoutes } from './auth/routes.js';
import { sessionUser } from './auth/session.js';
import type { Config } from './config.js';
import type { Db } from './db/index.js';
import { households, users } from './db/schema.js';

declare module 'fastify' {
  interface FastifyRequest {
    userId: string;
  }
}

export interface AppOptions {
  config: Config;
  db: Db;
  /** Injected in tests. */
  fetchImpl?: typeof fetch;
}

export class HttpError extends Error {
  constructor(
    readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

export const version = () => process.env.APP_VERSION || 'dev';

export async function buildApp({ config, db, fetchImpl }: AppOptions) {
  const app = Fastify({
    logger: { level: config.LOG_LEVEL },
    trustProxy: config.TRUSTED_PROXY,
    bodyLimit: 1024 * 1024,
  });
  const secure = config.PUBLIC_URL.startsWith('https://');

  app.setErrorHandler((err, request, reply) => {
    if (err instanceof HttpError) return reply.code(err.status).send({ error: err.message });
    if (err instanceof ZodError) return reply.code(400).send({ error: 'Ungültige Eingabe', issues: err.issues });
    const status = (err as { statusCode?: number }).statusCode;
    if (status && status < 500) return reply.code(status).send({ error: (err as Error).message });
    request.log.error({ err }, 'request failed');
    return reply.code(500).send({ error: 'Interner Fehler' });
  });
  // Private app: keep it out of search engines.
  app.addHook('onSend', async (_request, reply) => {
    reply.header('X-Robots-Tag', 'noindex, nofollow');
  });

  await app.register(cookie, { secret: config.SESSION_KEY });
  const avatars = new AvatarService(db, app.log, config.OIDC_ISSUER, fetchImpl);
  app.addHook('onClose', async () => avatars.stop());
  await app.register(authRoutes, { config, db, avatars });

  // Docker/Compose health check: healthy only if the database answers and the data directory is writable.
  const healthz = async (_request: FastifyRequest, reply: FastifyReply) => {
    const checks: Record<string, 'ok' | 'error'> = {};
    try {
      db.get(sql`SELECT 1`);
      checks.db = 'ok';
    } catch {
      checks.db = 'error';
    }
    try {
      await access(config.DATA_DIR, constants.W_OK);
      checks.data = 'ok';
    } catch {
      checks.data = 'error';
    }
    const ok = Object.values(checks).every((c) => c === 'ok');
    reply.header('Cache-Control', 'no-store');
    return reply.code(ok ? 200 : 503).send({ status: ok ? 'ok' : 'error', version: version(), checks });
  };
  app.get('/healthz', healthz);
  app.get('/healthz/live', async (_request, reply) => {
    reply.header('Cache-Control', 'no-store');
    return { status: 'ok', version: version() };
  });

  const requireUser = async (request: FastifyRequest, reply: FastifyReply) => {
    const userId = await sessionUser(db, request, reply, secure);
    if (!userId) throw new HttpError(401, 'Bitte anmelden');
    request.userId = userId;
  };

  const person = (u: { id: string; displayName: string; avatarVersion: string | null; isAdmin: boolean }): Person => ({
    id: u.id,
    displayName: u.displayName,
    avatarUrl: avatarPath(u.id, u.avatarVersion),
    isAdmin: u.isAdmin,
  });
  const personCols = { id: users.id, displayName: users.displayName, avatarVersion: users.avatarVersion, isAdmin: users.isAdmin };

  const loadHousehold = async (householdId: string | null): Promise<Household | null> => {
    if (!householdId) return null;
    const [h] = await db.select().from(households).where(eq(households.id, householdId));
    if (!h) return null;
    const members = await db.select(personCols).from(users).where(eq(users.householdId, h.id)).orderBy(asc(users.displayName));
    return { id: h.id, name: h.name, quietStart: h.quietStart, quietEnd: h.quietEnd, members: members.map(person) };
  };

  const currentUser = async (userId: string) => {
    const [u] = await db.select().from(users).where(eq(users.id, userId));
    if (!u) throw new HttpError(401, 'Bitte anmelden');
    return u;
  };

  await app.register(async (api) => {
    api.addHook('onRequest', requireUser);
    api.addHook('onSend', async (_request, reply) => {
      reply.header('Cache-Control', 'no-store');
    });

    api.get('/api/me', async (request): Promise<Me> => {
      const u = await currentUser(request.userId);
      return { ...person(u), email: u.email, household: await loadHousehold(u.householdId) };
    });

    api.patch('/api/household', async (request) => {
      const u = await currentUser(request.userId);
      if (!u.householdId) throw new HttpError(404, 'Kein Haushalt');
      const patch = householdPatch.parse(request.body);
      if (Object.keys(patch).length) await db.update(households).set(patch).where(eq(households.id, u.householdId));
      return loadHousehold(u.householdId);
    });
  });

  app.get('/avatars/:file', async (request, reply) => {
    const m = /^([0-9a-f-]{36})\.webp$/.exec((request.params as { file: string }).file);
    const found = m ? await avatars.get(m[1]!) : null;
    if (!found) return reply.code(404).send({ error: 'Kein Bild' });
    reply.header('Content-Type', 'image/webp');
    reply.header('Cache-Control', 'public, max-age=31536000, immutable');
    reply.header('X-Content-Type-Options', 'nosniff');
    return reply.send(found.data);
  });

  // The built web app (single-page: unknown paths get index.html).
  const webDist = config.WEB_DIST ?? resolve(fileURLToPath(new URL('.', import.meta.url)), '../../web/dist');
  if (existsSync(webDist)) {
    await app.register(fastifyStatic, {
      root: webDist,
      wildcard: false,
      setHeaders: (res, path) => {
        // Hashed assets never change; everything else is revalidated so a new version shows up at once.
        res.header('Cache-Control', path.includes('/assets/') ? 'public, max-age=31536000, immutable' : 'no-cache');
      },
    });
    app.setNotFoundHandler((request, reply) => {
      if (request.method !== 'GET' || /^\/(api|auth|avatars|healthz)(\/|$)/.test(request.url)) {
        return reply.code(404).send({ error: 'Nicht gefunden' });
      }
      reply.header('Cache-Control', 'no-cache');
      return reply.sendFile('index.html');
    });
  }

  return { app, avatars };
}
