import { randomUUID } from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import * as oidc from 'openid-client';
import { z } from 'zod';
import type { Config } from '../config.js';
import type { Db } from '../db/index.js';
import { users } from '../db/schema.js';
import type { AvatarService } from './avatar.js';
import { householdFor, householdKey, householdTag, setHousehold } from './households.js';
import { createSession, destroySession } from './session.js';

const FLOW_COOKIE = 'brot_oidc_flow';

/** Only local paths are allowed as return target (no open redirects). */
export function safeNext(next: unknown): string {
  if (typeof next !== 'string') return '/';
  return /^\/[A-Za-z0-9/_-]{0,200}$/.test(next) && !next.startsWith('//') ? next : '/';
}

interface Profile {
  subject: string;
  email: string | null;
  displayName: string;
  avatarUrl: string | null;
  isAdmin: boolean;
}

export async function upsertUser(db: Db, p: Profile): Promise<string> {
  const [row] = await db
    .insert(users)
    .values({ id: randomUUID(), oidcSubject: p.subject, email: p.email, displayName: p.displayName, avatarUrl: p.avatarUrl, isAdmin: p.isAdmin })
    .onConflictDoUpdate({
      target: users.oidcSubject,
      set: { email: p.email, displayName: p.displayName, avatarUrl: p.avatarUrl, isAdmin: p.isAdmin },
    })
    .returning({ id: users.id });
  return row!.id;
}

export interface AuthOptions {
  config: Config;
  db: Db;
  avatars: AvatarService;
  /** Called when a user moved to another household (e.g. to remove their calendar entries of the old one). */
  onHouseholdChange?: (userId: string, previous: string | null) => Promise<void>;
}

export async function authRoutes(app: FastifyInstance, opts: AuthOptions): Promise<void> {
  const { config, db, avatars } = opts;
  const secure = config.PUBLIC_URL.startsWith('https://');
  const redirectUri = `${config.PUBLIC_URL}/auth/callback`;

  const joinHousehold = async (userId: string, displayName: string, tag: string, groups: string[]) => {
    const key = householdKey({ tag, groups, ownerGroup: config.OIDC_OWNER_GROUP, userId });
    const { changed, previous } = await setHousehold(db, userId, await householdFor(db, key, displayName, config.DEFAULT_HOUSEHOLD_NAME));
    if (changed && previous) await opts.onHouseholdChange?.(userId, previous).catch((err: unknown) => app.log.error({ err }, 'Haushaltswechsel'));
  };

  let discovered: Promise<oidc.Configuration> | undefined;
  const oidcConfig = () => {
    if (!config.OIDC_ISSUER || !config.OIDC_CLIENT_ID) throw new Error('OIDC ist nicht konfiguriert');
    discovered ??= oidc
      .discovery(
        new URL(config.OIDC_ISSUER),
        config.OIDC_CLIENT_ID,
        config.OIDC_CLIENT_SECRET,
        config.OIDC_CLIENT_SECRET ? undefined : oidc.None(),
        config.OIDC_ISSUER.startsWith('http://') ? { execute: [oidc.allowInsecureRequests] } : undefined,
      )
      .catch((err) => {
        discovered = undefined;
        throw err;
      });
    return discovered;
  };

  app.get('/auth/config', async () => ({
    oidc: !!(config.OIDC_ISSUER && config.OIDC_CLIENT_ID),
    devLogin: config.DEV_LOGIN,
    providerName: config.OIDC_PROVIDER_NAME,
  }));

  app.get('/auth/login', async (request, reply) => {
    const next = safeNext((request.query as Record<string, unknown>).next);
    let cfg: oidc.Configuration;
    try {
      cfg = await oidcConfig();
    } catch (err) {
      request.log.error({ err }, 'OIDC discovery failed');
      return reply.redirect('/?login=discovery');
    }
    const verifier = oidc.randomPKCECodeVerifier();
    const state = oidc.randomState();
    const nonce = oidc.randomNonce();
    const url = oidc.buildAuthorizationUrl(cfg, {
      redirect_uri: redirectUri,
      scope: config.OIDC_SCOPES,
      code_challenge: await oidc.calculatePKCECodeChallenge(verifier),
      code_challenge_method: 'S256',
      state,
      nonce,
    });
    reply.setCookie(FLOW_COOKIE, JSON.stringify({ verifier, state, nonce, next }), {
      path: '/auth',
      httpOnly: true,
      sameSite: 'lax',
      secure,
      signed: true,
      maxAge: 600,
    });
    return reply.redirect(url.href);
  });

  app.get('/auth/callback', async (request, reply) => {
    const raw = request.cookies[FLOW_COOKIE];
    const unsigned = raw ? request.unsignCookie(raw) : undefined;
    if (!unsigned?.valid || !unsigned.value) return reply.redirect('/?login=expired');
    const flow = JSON.parse(unsigned.value) as { verifier: string; state: string; nonce: string; next?: string };
    reply.clearCookie(FLOW_COOKIE, { path: '/auth' });

    const cfg = await oidcConfig();
    const current = new URL(request.url, config.PUBLIC_URL);
    let tokens;
    try {
      tokens = await oidc.authorizationCodeGrant(cfg, current, {
        pkceCodeVerifier: flow.verifier,
        expectedState: flow.state,
        expectedNonce: flow.nonce,
      });
    } catch (err) {
      request.log.warn({ err }, 'OIDC callback failed');
      const code = err instanceof oidc.ResponseBodyError ? err.error : '';
      return reply.redirect(`/?login=${code === 'invalid_client' || code === 'invalid_grant' ? code : 'failed'}`);
    }
    // iss, aud, nonce and expiry are checked by openid-client; name, picture and groups may only be in userinfo.
    let claims: Record<string, unknown> = { ...tokens.claims() };
    if (!claims.sub) return reply.redirect('/?login=failed');
    if (!claims.groups || !claims.email || !claims.picture || claims[config.OIDC_HOUSEHOLD_CLAIM] === undefined) {
      const info = await oidc.fetchUserInfo(cfg, tokens.access_token, String(claims.sub)).catch(() => ({}));
      claims = { ...info, ...claims };
    }
    const groups = Array.isArray(claims.groups) ? claims.groups.map(String) : [];
    const picture = typeof claims.picture === 'string' ? claims.picture : null;
    const displayName = String(claims.name ?? claims.preferred_username ?? claims.email ?? 'Unbekannt');
    const userId = await upsertUser(db, {
      subject: String(claims.sub),
      email: typeof claims.email === 'string' ? claims.email : null,
      displayName,
      avatarUrl: picture,
      isAdmin: groups.includes(config.OIDC_ADMIN_GROUP),
    });
    await joinHousehold(userId, displayName, householdTag(claims, config.OIDC_HOUSEHOLD_CLAIM), groups);
    // In the background: the login does not wait for the picture.
    void avatars.refresh(userId, picture, tokens.access_token);
    await createSession(db, userId, reply, secure);
    return reply.redirect(safeNext(flow.next));
  });

  if (config.DEV_LOGIN) {
    app.log.warn('DEV_LOGIN ist aktiv – Anmeldung ohne Passwort möglich. Nie in Produktion verwenden!');
    app.post('/auth/dev', async (request, reply) => {
      const { name, household, groups } = z
        .object({
          name: z.string().trim().min(1).max(40),
          household: z.string().trim().max(80).default(''),
          groups: z.array(z.string()).default([]),
        })
        .parse(request.body);
      const userId = await upsertUser(db, {
        subject: `dev:${name.toLowerCase()}`,
        email: null,
        displayName: name,
        avatarUrl: null,
        isAdmin: groups.includes(config.OIDC_ADMIN_GROUP),
      });
      await joinHousehold(userId, name, household, groups);
      await createSession(db, userId, reply, secure);
      return { ok: true };
    });
  }

  app.post('/auth/logout', async (request, reply) => {
    await destroySession(db, request, reply);
    return { ok: true };
  });
}
