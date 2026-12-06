import type { Person } from '@brot/shared';

const COLORS = ['#B8612A', '#7A5230', '#9C6B3C', '#5E7A52', '#6B5B8C', '#3F6E80'];

/** Profile picture from the own server, or initials on a coloured circle. */
export function Avatar({ person, size = 32 }: { person: Pick<Person, 'id' | 'displayName' | 'avatarUrl'>; size?: number }) {
  if (person.avatarUrl) {
    return <img className="avatar" src={person.avatarUrl} alt="" width={size} height={size} />;
  }
  const initials = person.displayName
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]!.toUpperCase())
    .join('');
  const color = COLORS[[...person.id].reduce((a, c) => a + c.charCodeAt(0), 0) % COLORS.length];
  return (
    <span className="avatar initials" style={{ width: size, height: size, background: color, fontSize: size * 0.4 }} aria-hidden="true">
      {initials || '?'}
    </span>
  );
}
