import type { Household, HouseholdPatch, Me } from '@brot/shared';
import { useState } from 'react';
import { api } from '../api';
import { Avatar } from './Avatar';

export function Settings({ me, onChange }: { me: Me; onChange: (me: Me) => void }) {
  const household = me.household;
  const [error, setError] = useState<string | null>(null);

  const save = async (patch: HouseholdPatch) => {
    try {
      const h = await api<Household>('/api/household', { method: 'PATCH', body: patch });
      onChange({ ...me, household: h });
      setError(null);
    } catch (err) {
      setError((err as Error).message);
    }
  };

  const logout = async () => {
    await api('/auth/logout', { method: 'POST' });
    window.location.href = '/';
  };

  return (
    <div className="settings">
      <h1>Einstellungen</h1>

      <section className="card">
        <h2>Ich</h2>
        <div className="person-row">
          <Avatar person={me} size={48} />
          <div>
            <strong>{me.displayName}</strong>
            {me.isAdmin && <span className="badge">Admin</span>}
            {me.email && <div className="muted">{me.email}</div>}
          </div>
        </div>
        <button className="button" onClick={logout}>
          Abmelden
        </button>
      </section>

      {household && (
        <section className="card">
          <h2>Haushalt</h2>
          <label className="field">
            <span>Name</span>
            <input
              defaultValue={household.name}
              maxLength={60}
              onBlur={(e) => {
                const name = e.target.value.trim();
                if (name && name !== household.name) void save({ name });
              }}
            />
          </label>
          <fieldset className="field">
            <legend>Nachtruhe</legend>
            <p className="muted">Handgriffe in dieser Zeit werden rot markiert. Gilt für alle im Haushalt.</p>
            <div className="time-range">
              <label>
                <span className="sr-only">Beginn</span>
                <input
                  type="time"
                  step={900}
                  defaultValue={household.quietStart}
                  onChange={(e) => e.target.value && void save({ quietStart: e.target.value })}
                />
              </label>
              <span>bis</span>
              <label>
                <span className="sr-only">Ende</span>
                <input type="time" step={900} defaultValue={household.quietEnd} onChange={(e) => e.target.value && void save({ quietEnd: e.target.value })} />
              </label>
              <span>Uhr</span>
            </div>
          </fieldset>
          <h3>Wer ist dabei?</h3>
          <ul className="members">
            {household.members.map((m) => (
              <li key={m.id}>
                <Avatar person={m} size={32} />
                <span>{m.displayName}</span>
                {m.isAdmin && <span className="badge">Admin</span>}
              </li>
            ))}
          </ul>
          <p className="muted">Wer zu welchem Haushalt gehört, kommt aus der Anmeldung (Gruppen in Pocket ID) – wie in der Shopping-App.</p>
          {error && (
            <p className="error" role="alert">
              {error}
            </p>
          )}
        </section>
      )}

      <footer className="version">Brot-Timer {__APP_VERSION__}</footer>
    </div>
  );
}
