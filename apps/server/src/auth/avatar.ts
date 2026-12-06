import { createHash } from 'node:crypto';
import { and, eq, isNotNull, ne, or, isNull } from 'drizzle-orm';
import type { FastifyBaseLogger } from 'fastify';
import sharp from 'sharp';
import type { Db } from '../db/index.js';
import { users } from '../db/schema.js';

const MAX_BYTES = 5 * 1024 * 1024;
export const AVATAR_SIZE = 128;

/** Local URL of a user's picture; the version makes caching forever safe. */
export function avatarPath(userId: string, version: string | null): string | null {
  return version ? `/avatars/${userId}.webp?v=${version}` : null;
}

/**
 * Keeps a small local copy of the OIDC profile picture (claim "picture"). The app never talks to the
 * identity provider: the picture works offline and does not reveal the provider's address.
 */
export class AvatarService {
  private timer: NodeJS.Timeout | undefined;
  private readonly allowedHost: string | undefined;

  constructor(
    private readonly db: Db,
    private readonly log: FastifyBaseLogger,
    /** OIDC issuer: pictures are only fetched from its host (no requests to arbitrary addresses). */
    private readonly issuer: string | undefined,
    private readonly fetchImpl: typeof fetch = fetch,
  ) {
    this.allowedHost = issuer ? new URL(issuer).host : undefined;
  }

  /** Only https (http for a local test issuer) and only from the issuer's host. */
  allowed(url: string): boolean {
    try {
      const u = new URL(url);
      const issuerHttp = this.issuer?.startsWith('http://');
      return (u.protocol === 'https:' || (issuerHttp === true && u.protocol === 'http:')) && u.host === this.allowedHost;
    } catch {
      return false;
    }
  }

  private async download(url: string, accessToken?: string): Promise<Buffer | null> {
    const get = (auth: boolean) =>
      this.fetchImpl(url, {
        headers: { accept: 'image/*', ...(auth && accessToken ? { authorization: `Bearer ${accessToken}` } : {}) },
        signal: AbortSignal.timeout(8000),
        redirect: 'error',
      });
    let res = await get(false);
    // Some providers only hand out the picture with the user's token.
    if ((res.status === 401 || res.status === 403) && accessToken) res = await get(true);
    if (res.status === 404) return null;
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const type = res.headers.get('content-type') ?? '';
    if (!/^image\/(png|jpeg|gif|webp)/.test(type)) throw new Error(`kein unterstütztes Bild: ${type}`);
    const data = Buffer.from(await res.arrayBuffer());
    if (data.length > MAX_BYTES) throw new Error('Bild zu groß');
    return data;
  }

  /** Called after each login. Never fails the login: errors only keep the old picture. */
  async refresh(userId: string, url: string | null, accessToken?: string): Promise<void> {
    try {
      if (url && !this.allowed(url)) throw new Error('Bildadresse nicht vom Anmeldedienst');
      const raw = url ? await this.download(url, accessToken) : null;
      const avatar = raw
        ? await sharp(raw, { failOn: 'error' }).rotate().resize(AVATAR_SIZE, AVATAR_SIZE, { fit: 'cover' }).webp({ quality: 85 }).toBuffer()
        : null;
      const version = avatar ? createHash('sha1').update(avatar).digest('hex').slice(0, 10) : null;
      await this.db
        .update(users)
        .set({ avatar, avatarVersion: version })
        .where(and(eq(users.id, userId), version ? or(isNull(users.avatarVersion), ne(users.avatarVersion, version)) : isNotNull(users.avatarVersion)));
    } catch (err) {
      this.log.warn({ err: (err as Error).message }, 'Profilbild nicht übernommen');
    }
  }

  /** Sessions last 90 days: pictures are also picked up at start and once a day. */
  async refreshAll(): Promise<void> {
    const rows = await this.db.select({ id: users.id, url: users.avatarUrl }).from(users).where(isNotNull(users.avatarUrl));
    for (const r of rows) await this.refresh(r.id, r.url);
  }

  startScheduler(): void {
    void this.refreshAll();
    this.timer = setInterval(() => void this.refreshAll(), 24 * 3600_000);
    this.timer.unref();
  }

  stop(): void {
    clearInterval(this.timer);
  }

  async get(userId: string): Promise<{ version: string; data: Buffer } | null> {
    const [row] = await this.db
      .select({ data: users.avatar, version: users.avatarVersion })
      .from(users)
      .where(and(eq(users.id, userId), isNotNull(users.avatar)));
    return row?.data && row.version ? { data: row.data, version: row.version } : null;
  }
}
