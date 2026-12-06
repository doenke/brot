import { useEffect, useState } from 'react';
import { api } from '../api';

const ERRORS: Record<string, string> = {
  discovery: 'Der Anmeldedienst ist gerade nicht erreichbar. Bitte später noch einmal versuchen.',
  expired: 'Die Anmeldung hat zu lange gedauert. Bitte noch einmal versuchen.',
  invalid_client: 'Die App ist beim Anmeldedienst nicht richtig eingetragen (Client-ID oder Secret prüfen).',
  invalid_grant: 'Die Anmeldung wurde abgelehnt. Stimmt die Callback-URL im Anmeldedienst?',
  failed: 'Die Anmeldung hat nicht geklappt. Bitte noch einmal versuchen.',
};

interface AuthConfig {
  oidc: boolean;
  devLogin: boolean;
  providerName: string;
}

export function Login() {
  const [config, setConfig] = useState<AuthConfig | null>(null);
  const [name, setName] = useState('');
  const error = new URLSearchParams(window.location.search).get('login');

  useEffect(() => {
    void api<AuthConfig>('/auth/config').then(setConfig);
  }, []);

  const devLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    await api('/auth/dev', { method: 'POST', body: { name, groups: ['admins'] } });
    window.location.href = '/';
  };

  return (
    <div className="login">
      <div className="login-card">
        <img src="/icon.svg" alt="" width="88" height="88" />
        <h1>Brot-Timer</h1>
        <p>Brotrezepte als Zeitplan – ohne Handgriffe in der Nacht.</p>
        {error && (
          <p className="error" role="alert">
            {ERRORS[error] ?? ERRORS.failed}
          </p>
        )}
        {config?.oidc && (
          <a className="button primary" href={`/auth/login?next=${encodeURIComponent(window.location.pathname)}`}>
            Mit {config.providerName} anmelden
          </a>
        )}
        {config && !config.oidc && !config.devLogin && <p className="error">Es ist noch keine Anmeldung eingerichtet (OIDC_ISSUER, OIDC_CLIENT_ID).</p>}
        {config?.devLogin && (
          <form className="dev-login" onSubmit={devLogin}>
            <label htmlFor="dev-name">Entwickler-Anmeldung (nie in Produktion)</label>
            <input id="dev-name" value={name} onChange={(e) => setName(e.target.value)} placeholder="Name" required />
            <button className="button">Anmelden</button>
          </form>
        )}
      </div>
    </div>
  );
}
