import type { Me } from '@brot/shared';
import { afterEach, describe, expect, it } from 'vitest';
import { AvatarService } from '../src/auth/avatar.js';
import { householdKey, lastName } from '../src/auth/households.js';
import { testApp } from './helpers.js';

let ctx: Awaited<ReturnType<typeof testApp>>;
afterEach(() => ctx?.close());

describe('healthz', () => {
  it('reports ok with version and checks', async () => {
    ctx = await testApp();
    const res = await ctx.app.inject('/healthz');
    expect(res.statusCode).toBe(200);
    expect(res.headers['cache-control']).toBe('no-store');
    expect(res.json()).toEqual({ status: 'ok', version: 'dev', checks: { db: 'ok', data: 'ok' } });
  });

  it('fails when the data directory is missing', async () => {
    ctx = await testApp({ DATA_DIR: '/nonexistent/brot' });
    const res = await ctx.app.inject('/healthz');
    expect(res.statusCode).toBe(503);
    expect(res.json()).toMatchObject({ status: 'error', checks: { data: 'error' } });
  });
});

describe('auth and households', () => {
  it('requires a login', async () => {
    ctx = await testApp();
    expect((await ctx.app.inject('/api/me')).statusCode).toBe(401);
  });

  it('puts everyone in one household without owner group', async () => {
    ctx = await testApp();
    const anna = await ctx.login('Anna Bäcker');
    await ctx.login('Ben');
    const me = (await ctx.app.inject({ url: '/api/me', headers: anna })).json<Me>();
    expect(me.displayName).toBe('Anna Bäcker');
    expect(me.household?.name).toBe('Bäcker');
    expect(me.household?.quietStart).toBe('23:00');
    expect(me.household?.members.map((m) => m.displayName)).toEqual(['Anna Bäcker', 'Ben']);
  });

  it('separates non-members of the owner group', async () => {
    ctx = await testApp({ OIDC_OWNER_GROUP: 'familie' });
    const anna = await ctx.login('Anna', { groups: ['familie', 'admins'] });
    const gast = await ctx.login('Gast');
    const a = (await ctx.app.inject({ url: '/api/me', headers: anna })).json<Me>();
    const g = (await ctx.app.inject({ url: '/api/me', headers: gast })).json<Me>();
    expect(a.isAdmin).toBe(true);
    expect(g.isAdmin).toBe(false);
    expect(a.household?.id).not.toBe(g.household?.id);
    expect(g.household?.members).toHaveLength(1);
  });

  it('lets members rename the household and set quiet hours', async () => {
    ctx = await testApp();
    const anna = await ctx.login('Anna');
    const res = await ctx.app.inject({
      method: 'PATCH',
      url: '/api/household',
      headers: anna,
      payload: { name: 'WG', quietStart: '22:30', quietEnd: '06:00' },
    });
    expect(res.statusCode).toBe(200);
    expect(res.json()).toMatchObject({ name: 'WG', quietStart: '22:30', quietEnd: '06:00' });
    const bad = await ctx.app.inject({ method: 'PATCH', url: '/api/household', headers: anna, payload: { quietStart: '25:00' } });
    expect(bad.statusCode).toBe(400);
  });

  it('logs out', async () => {
    ctx = await testApp();
    const anna = await ctx.login('Anna');
    await ctx.app.inject({ method: 'POST', url: '/auth/logout', headers: anna });
    expect((await ctx.app.inject({ url: '/api/me', headers: anna })).statusCode).toBe(401);
  });

  it('knows the household rules of the Shopping app', () => {
    expect(householdKey({ tag: 'WG', groups: [], ownerGroup: 'familie', userId: 'u' })).toBe('WG');
    expect(householdKey({ tag: '', groups: ['familie'], ownerGroup: 'familie', userId: 'u' })).toBe('');
    expect(householdKey({ tag: '', groups: [], ownerGroup: 'familie', userId: 'u' })).toBe('private:u');
    expect(lastName('anna@example.org')).toBe('anna');
  });
});

describe('avatars', () => {
  it('only fetches pictures from the issuer over https', () => {
    const s = new AvatarService({} as never, console as never, 'https://id.example.org');
    expect(s.allowed('https://id.example.org/api/users/1/profile-picture.png')).toBe(true);
    expect(s.allowed('http://id.example.org/x.png')).toBe(false);
    expect(s.allowed('https://evil.example.org/x.png')).toBe(false);
  });
});
