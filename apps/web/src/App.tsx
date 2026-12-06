import type { Me } from '@brot/shared';
import { useCallback, useEffect, useState } from 'react';
import { api, ApiError } from './api';
import { Avatar } from './components/Avatar';
import { Login } from './components/Login';
import { Settings } from './components/Settings';
import { navigate, usePath } from './router';

export function App() {
  const [me, setMe] = useState<Me | null | undefined>(undefined);
  const [offline, setOffline] = useState(false);
  const path = usePath();

  const load = useCallback(() => {
    api<Me>('/api/me')
      .then((m) => {
        setMe(m);
        setOffline(false);
      })
      .catch((err: unknown) => {
        if (err instanceof ApiError && err.status === 401) setMe(null);
        else setOffline(true);
      });
  }, []);
  useEffect(load, [load]);

  if (me === undefined) {
    return <div className="splash">{offline ? 'Keine Verbindung zum Server.' : 'Lädt …'}</div>;
  }
  if (me === null) return <Login />;

  return (
    <div className="shell">
      <header className="topbar">
        <a
          className="brand"
          href="/"
          onClick={(e) => {
            e.preventDefault();
            navigate('/');
          }}
        >
          <img src="/icon.svg" alt="" width="32" height="32" />
          <span>Brot-Timer</span>
        </a>
        <button className="avatar-button" aria-label="Einstellungen" onClick={() => navigate('/einstellungen')}>
          <Avatar person={me} size={36} />
        </button>
      </header>
      <main className="content">
        {path === '/einstellungen' ? (
          <Settings me={me} onChange={setMe} />
        ) : (
          <section className="empty">
            <h1>Was backen wir?</h1>
            <p>Hier erscheinen bald die Brotrezepte aus Mealie und eure laufenden Backvorgänge.</p>
          </section>
        )}
      </main>
    </div>
  );
}
