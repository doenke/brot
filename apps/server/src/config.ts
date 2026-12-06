import { z } from 'zod';

const bool = z
  .enum(['true', 'false', '1', '0', ''])
  .optional()
  .transform((v) => v === 'true' || v === '1');

const optionalString = z
  .string()
  .trim()
  .optional()
  .transform((v) => v || undefined);

const EnvSchema = z.object({
  PORT: z.coerce.number().int().default(38417),
  HOST: z.string().default('0.0.0.0'),
  /** Directory for the SQLite database (a volume in Docker). */
  DATA_DIR: z.string().default('./data'),
  PUBLIC_URL: z
    .string()
    .url()
    .transform((u) => u.replace(/\/$/, '')),
  /** Signs the login cookies. */
  SESSION_KEY: z.string().min(16),
  /** Encrypts stored secrets (CalDAV app passwords). Changing it makes stored passwords unreadable. */
  ENCRYPTION_KEY: z.string().min(16),
  OIDC_ISSUER: optionalString.pipe(z.string().url().optional()),
  OIDC_CLIENT_ID: optionalString,
  OIDC_CLIENT_SECRET: optionalString,
  OIDC_SCOPES: z.string().default('openid profile email groups'),
  OIDC_ADMIN_GROUP: z.string().default('admins'),
  /** Shown on the login button: "Mit <name> anmelden". */
  OIDC_PROVIDER_NAME: z.string().trim().min(1).max(60).default('Pocket ID'),
  /**
   * Members of this group share the owner household; everyone else gets a household of their own.
   * Not set: all users share one household. (Same rules as the Shopping app, so both apps agree.)
   */
  OIDC_OWNER_GROUP: optionalString,
  /** Claim with an explicit household (Pocket ID: custom claim on the user or a group); overrides the rules above. */
  OIDC_HOUSEHOLD_CLAIM: z.string().default('household'),
  /** Name of the shared (owner) household when it is created; default: last name of its first member. */
  DEFAULT_HOUSEHOLD_NAME: optionalString,
  /** Trust X-Forwarded-* headers (behind a reverse proxy such as Nginx Proxy Manager). */
  TRUSTED_PROXY: bool,
  /** Local development only: allows logging in with just a name, without OIDC. */
  DEV_LOGIN: bool,
  WEB_DIST: z.string().optional(),
  LOG_LEVEL: z.string().default('info'),
});

export type Config = z.infer<typeof EnvSchema>;

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const parsed = EnvSchema.safeParse(env);
  if (!parsed.success) {
    const issues = parsed.error.issues.map((i) => `  ${i.path.join('.')}: ${i.message}`).join('\n');
    throw new Error(`Ungültige Konfiguration:\n${issues}`);
  }
  return parsed.data;
}
