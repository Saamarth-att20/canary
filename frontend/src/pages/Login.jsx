import { useState } from 'react';
import { useAuth } from '../lib/AuthContext.jsx';

export default function Login() {
  const { login, signup } = useAuth();
  const [mode, setMode] = useState('login'); // 'login' | 'signup'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [orgName, setOrgName] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      if (mode === 'login') await login(email, password);
      else await signup(email, password, orgName);
    } catch (err) {
      setError(err.message || 'Something went wrong.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="min-h-screen flex items-center justify-center bg-ink-950 px-4">
      <div className="w-full max-w-sm">
        {/* Brand */}
        <div className="flex items-center gap-2.5 mb-8 justify-center">
          <div className="w-8 h-8 rounded-lg bg-accent/15 border border-accent/30 grid place-items-center">
            <svg viewBox="0 0 24 24" className="w-4 h-4">
              <path d="M12 3 L14 9 L20 9 L15 13 L17 19 L12 15 L7 19 L9 13 L4 9 L10 9 Z" fill="#5B8DEF" />
            </svg>
          </div>
          <span className="text-lg font-semibold text-bone">Canary</span>
        </div>

        <div className="card p-6">
          <h1 className="text-base font-semibold text-bone mb-1">
            {mode === 'login' ? 'Sign in' : 'Create your workspace'}
          </h1>
          <p className="text-xs text-bone-muted mb-5">
            {mode === 'login'
              ? 'Welcome back. Enter your credentials.'
              : 'Set up a new organization and admin account.'}
          </p>

          <form onSubmit={submit} className="space-y-3">
            {mode === 'signup' && (
              <Field label="Organization name" value={orgName} onChange={setOrgName}
                     placeholder="Acme Inc." type="text" />
            )}
            <Field label="Email" value={email} onChange={setEmail}
                   placeholder="you@company.com" type="email" />
            <Field label="Password" value={password} onChange={setPassword}
                   placeholder="••••••••" type="password" />

            {error && (
              <div className="text-2xs text-sev-critical bg-sev-critical/10 border border-sev-critical/30 rounded px-3 py-2">
                {error}
              </div>
            )}

            <button
              type="submit"
              disabled={busy}
              className="w-full bg-accent hover:bg-accent-hover disabled:opacity-50 text-white text-sm font-medium rounded py-2 transition-colors"
            >
              {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create workspace'}
            </button>
          </form>

          <div className="mt-4 text-center text-xs text-bone-muted">
            {mode === 'login' ? (
              <>No account?{' '}
                <button onClick={() => { setMode('signup'); setError(''); }} className="text-accent hover:text-accent-hover">
                  Create one
                </button>
              </>
            ) : (
              <>Already have an account?{' '}
                <button onClick={() => { setMode('login'); setError(''); }} className="text-accent hover:text-accent-hover">
                  Sign in
                </button>
              </>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

function Field({ label, value, onChange, placeholder, type }) {
  return (
    <div>
      <label className="label block mb-1.5">{label}</label>
      <input
        type={type}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        required
        className="w-full bg-ink-800 border border-ink-700 rounded px-3 py-2 text-sm text-bone placeholder:text-bone-muted focus:outline-none focus:border-accent"
      />
    </div>
  );
}
