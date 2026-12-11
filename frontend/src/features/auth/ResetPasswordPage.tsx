import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useApi } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';

export function ResetPasswordPage() {
  const api = useApi();
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token') ?? '';
  const [password, setPassword] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      await api.post('/api/v1/auth/password-reset/confirm', { token, newPassword: password });
      setDone(true);
    } catch (caught) {
      setError(caught);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <PageShell title="Choose a new password" description="All other sessions will be signed out.">
      {error ? <ErrorPanel error={error} /> : null}
      {done ? (
        <p role="status">
          Your password has been changed. <Link to="/login">Log in</Link> with the new password.
        </p>
      ) : (
        <form className="form" onSubmit={handleSubmit} noValidate>
          <div className="form__field">
            <label htmlFor="reset-password">New password</label>
            <input
              id="reset-password"
              type="password"
              autoComplete="new-password"
              required
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
          </div>
          <button type="submit" disabled={submitting || token.length === 0}>
            {submitting ? 'Saving…' : 'Set new password'}
          </button>
          {token.length === 0 ? <p role="alert">The reset link is missing its token.</p> : null}
        </form>
      )}
    </PageShell>
  );
}
