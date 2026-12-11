import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useApi, useSession } from '../../app/providers';
import { ErrorPanel } from '../../components/errorPanel';
import { PageShell } from '../../components/pageShell';
import { ApiError } from '../../lib/errors';
import type { Session } from '../../lib/session';

const TERMS_VERSION = '2026-01';
const PRIVACY_VERSION = '2026-01';

export function RegisterPage() {
  const api = useApi();
  const { signIn } = useSession();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [form, setForm] = useState({
    email: '',
    displayName: '',
    password: '',
    acceptedTerms: false,
    acceptedPrivacy: false,
  });
  const [error, setError] = useState<unknown>(null);
  const [submitting, setSubmitting] = useState(false);

  function update(field: keyof typeof form, value: string | boolean) {
    setForm((current) => ({ ...current, [field]: value }));
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitting(true);
    setError(null);
    try {
      const session = await api.post<Session>('/api/v1/auth/register', {
        ...form,
        termsVersion: TERMS_VERSION,
        privacyVersion: PRIVACY_VERSION,
      });
      signIn(session);
      queryClient.clear();
      navigate('/', { replace: true });
    } catch (caught) {
      setError(caught);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <PageShell title="Create an account" description="Sell and bid on the marketplace with one account.">
      {error ? <ErrorPanel error={error} /> : null}
      {error instanceof ApiError && error.violations.length > 0 ? (
        <ul className="field-errors">
          {error.violations.map((violation) => (
            <li key={violation.field}>
              <strong>{violation.field}</strong>: {violation.message}
            </li>
          ))}
        </ul>
      ) : null}
      <form className="form" onSubmit={handleSubmit} noValidate>
        <div className="form__field">
          <label htmlFor="register-email">Email address</label>
          <input
            id="register-email"
            type="email"
            autoComplete="email"
            required
            value={form.email}
            onChange={(event) => update('email', event.target.value)}
          />
        </div>
        <div className="form__field">
          <label htmlFor="register-name">Display name</label>
          <input
            id="register-name"
            type="text"
            autoComplete="nickname"
            required
            maxLength={80}
            value={form.displayName}
            onChange={(event) => update('displayName', event.target.value)}
          />
        </div>
        <div className="form__field">
          <label htmlFor="register-password">Password</label>
          <input
            id="register-password"
            type="password"
            autoComplete="new-password"
            required
            aria-describedby="register-password-hint"
            value={form.password}
            onChange={(event) => update('password', event.target.value)}
          />
          <small id="register-password-hint">
            At least 12 characters with three of: lower case, upper case, digit, symbol.
          </small>
        </div>
        <div className="form__field form__field--check">
          <input
            id="register-terms"
            type="checkbox"
            checked={form.acceptedTerms}
            onChange={(event) => update('acceptedTerms', event.target.checked)}
          />
          <label htmlFor="register-terms">I accept the terms of service</label>
        </div>
        <div className="form__field form__field--check">
          <input
            id="register-privacy"
            type="checkbox"
            checked={form.acceptedPrivacy}
            onChange={(event) => update('acceptedPrivacy', event.target.checked)}
          />
          <label htmlFor="register-privacy">I accept the privacy policy</label>
        </div>
        <button type="submit" disabled={submitting}>
          {submitting ? 'Creating account…' : 'Create account'}
        </button>
      </form>
      <p>
        Already registered? <Link to="/login">Log in</Link>
      </p>
    </PageShell>
  );
}
