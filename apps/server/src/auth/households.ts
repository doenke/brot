import { randomUUID } from 'node:crypto';
import { eq } from 'drizzle-orm';
import type { Db } from '../db/index.js';
import { households, users } from '../db/schema.js';

// Household rules taken 1:1 from the Shopping app (apps/server/src/auth/routes.ts there),
// so that with the same settings both apps form the same households.

/** The household tag from the claims ('' = default household). Arrays: the first value. */
export function householdTag(claims: Record<string, unknown>, claim: string): string {
  const raw = claims[claim];
  const v = Array.isArray(raw) ? raw[0] : raw;
  return typeof v === 'string' || typeof v === 'number' ? String(v).trim().slice(0, 80) : '';
}

/**
 * Which household a user belongs to (its key):
 * - an explicit household claim wins (its value is the key, and the name of a new household);
 * - no owner group configured: everyone shares one household ('');
 * - members of the owner group share the owner household (''), everyone else gets their own.
 */
export function householdKey(p: { tag: string; groups: string[]; ownerGroup: string | undefined; userId: string }): string {
  if (p.tag) return p.tag;
  if (!p.ownerGroup || p.groups.includes(p.ownerGroup)) return '';
  return `private:${p.userId}`;
}

/** "Sönke Jacobs" → "Jacobs"; "anna@example.org" → "anna". */
export function lastName(displayName: string): string {
  const name = displayName.includes('@') && !displayName.includes(' ') ? displayName.split('@')[0]! : displayName;
  return name.trim().split(/\s+/).pop() || 'Haushalt';
}

/** The household for a key, created on first use: named after the claim, or the first member's last name. */
export async function householdFor(db: Db, key: string, firstMember: string, sharedName?: string): Promise<string> {
  const name = key && !key.startsWith('private:') ? key : (key === '' && sharedName) || lastName(firstMember);
  await db.insert(households).values({ id: randomUUID(), key, name }).onConflictDoNothing({ target: households.key });
  const [row] = await db.select({ id: households.id }).from(households).where(eq(households.key, key));
  return row!.id;
}

/** Puts a user into a household; returns the previous one if it changed (null otherwise). */
export async function setHousehold(db: Db, userId: string, householdId: string): Promise<{ changed: boolean; previous: string | null }> {
  const [row] = await db.select({ householdId: users.householdId }).from(users).where(eq(users.id, userId));
  const previous = row?.householdId ?? null;
  if (previous === householdId) return { changed: false, previous };
  await db.update(users).set({ householdId }).where(eq(users.id, userId));
  return { changed: true, previous };
}
