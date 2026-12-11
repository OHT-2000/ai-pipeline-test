import { tokenStore } from './session';

/**
 * Refresh uses the HttpOnly cookie, never the access token (ADR-004).
 * Returns true when a new access token was stored.
 */
export async function refreshSession(fetchImpl: typeof fetch = fetch): Promise<boolean> {
  const response = await fetchImpl('/api/v1/auth/refresh', {
    method: 'POST',
    credentials: 'include',
    headers: { Accept: 'application/json' },
  });
  if (!response.ok) {
    return false;
  }
  const body = (await response.json()) as { accessToken?: string };
  if (!body.accessToken) {
    return false;
  }
  tokenStore.set(body.accessToken);
  return true;
}
