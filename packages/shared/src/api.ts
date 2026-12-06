import { z } from 'zod';

/** "HH:MM", 00:00–23:59. */
export const clockTime = z.string().regex(/^([01]\d|2[0-3]):[0-5]\d$/, 'Uhrzeit als HH:MM');

export interface Person {
  id: string;
  displayName: string;
  /** Local copy of the profile picture (/avatars/…), null = initials. */
  avatarUrl: string | null;
  isAdmin: boolean;
}

export interface Household {
  id: string;
  name: string;
  quietStart: string;
  quietEnd: string;
  members: Person[];
}

export interface Me extends Person {
  email: string | null;
  household: Household | null;
}

export const householdPatch = z
  .object({
    name: z.string().trim().min(1).max(60),
    quietStart: clockTime,
    quietEnd: clockTime,
  })
  .partial();
export type HouseholdPatch = z.infer<typeof householdPatch>;
