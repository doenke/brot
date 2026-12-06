import { sql } from 'drizzle-orm';
import { blob, integer, sqliteTable, text } from 'drizzle-orm/sqlite-core';

const timestamp = (name: string) => integer(name, { mode: 'timestamp_ms' });
const now = sql`(unixepoch('subsec') * 1000)`;

/**
 * Households: OIDC users with the same household tag (claim, e.g. "household") or in the owner group
 * share their bakes. key '' is the default household (no tag). Same rules as the Shopping app.
 */
export const households = sqliteTable('households', {
  id: text('id').primaryKey(),
  key: text('key').notNull().unique(),
  name: text('name').notNull(),
  /** Quiet hours ("HH:MM", Europe/Berlin): hands-on steps in this window are flagged. */
  quietStart: text('quiet_start').notNull().default('23:00'),
  quietEnd: text('quiet_end').notNull().default('07:00'),
  createdAt: timestamp('created_at').notNull().default(now),
});

export const users = sqliteTable('users', {
  id: text('id').primaryKey(),
  oidcSubject: text('oidc_subject').notNull().unique(),
  email: text('email'),
  displayName: text('display_name').notNull(),
  /** Picture URL from the OIDC provider (claim "picture"); only the server fetches it. */
  avatarUrl: text('avatar_url'),
  /** Local copy of the picture (128 px WebP). */
  avatar: blob('avatar', { mode: 'buffer' }),
  avatarVersion: text('avatar_version'),
  isAdmin: integer('is_admin', { mode: 'boolean' }).notNull().default(false),
  householdId: text('household_id').references(() => households.id, { onDelete: 'set null' }),
  createdAt: timestamp('created_at').notNull().default(now),
});

export const sessions = sqliteTable('sessions', {
  idHash: text('id_hash').primaryKey(),
  userId: text('user_id')
    .notNull()
    .references(() => users.id, { onDelete: 'cascade' }),
  createdAt: timestamp('created_at').notNull().default(now),
  expiresAt: timestamp('expires_at').notNull(),
});
