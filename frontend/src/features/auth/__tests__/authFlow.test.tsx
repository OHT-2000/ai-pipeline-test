import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const session: Session = {
  accessToken: 'token',
  user: { id: 'u-1', displayName: 'Ada', roles: ['USER'] },
};

async function fillRegistration(email: string, password: string) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText(/email address/i), email);
  await user.type(screen.getByLabelText(/display name/i), 'Grace Hopper');
  await user.type(screen.getByLabelText(/^password$/i), password);
  await user.click(screen.getByLabelText(/terms of service/i));
  await user.click(screen.getByLabelText(/privacy policy/i));
  await user.click(screen.getByRole('button', { name: /create account/i }));
  return user;
}

describe('FEAT-003 authentication flows', () => {
  it('AC-020 registers a new account and signs the visitor in', async () => {
    renderApp({ path: '/register' });

    await fillRegistration('new@example.com', 'CorrectHorse9!');

    expect(await screen.findByRole('link', { name: 'Grace Hopper' })).toBeInTheDocument();
  });

  it('AC-022 shows the weak-password message and the offending field', async () => {
    server.use(
      http.post('/api/v1/auth/register', () =>
        HttpResponse.json(
          {
            type: 'https://marketplace.example/problems/marketplace-weak-password',
            title: 'Password too weak',
            status: 400,
            detail: 'The password is too weak',
            code: 'MARKETPLACE_WEAK_PASSWORD',
            errors: [{ field: 'password', message: 'must be at least 12 characters' }],
            instance: 'corr-weak-1',
          },
          { status: 400, headers: { 'Content-Type': 'application/problem+json', 'X-Correlation-Id': 'corr-weak-1' } },
        ),
      ),
    );
    renderApp({ path: '/register' });

    await fillRegistration('weak@example.com', 'Short1!');

    expect(await screen.findByText(/choose a stronger password/i)).toBeInTheDocument();
    expect(screen.getByText('MARKETPLACE_WEAK_PASSWORD')).toBeInTheDocument();
    expect(screen.getByText(/must be at least 12 characters/i)).toBeInTheDocument();
  });

  it('AC-027 the reset acknowledgement is the same for any address', async () => {
    renderApp({ path: '/forgot-password' });
    const user = userEvent.setup();

    await user.type(screen.getByLabelText(/email address/i), 'nobody@example.com');
    await user.click(screen.getByRole('button', { name: /send reset link/i }));

    expect(await screen.findByRole('status')).toHaveTextContent(/if that address is registered/i);
  });

  it('AC-028 the profile toggles contact sharing through the API', async () => {
    let sharedValue: boolean | null = null;
    server.use(
      http.patch('/api/v1/me', async ({ request }) => {
        const body = (await request.json()) as { contactSharingEnabled?: boolean };
        sharedValue = body.contactSharingEnabled ?? null;
        return HttpResponse.json({
          user: { id: 'u-1', displayName: 'Ada', email: 'ada@example.com', roles: ['USER'], status: 'ACTIVE' },
          phone: '+4915112345678',
          city: 'Berlin',
          contactSharingEnabled: sharedValue,
          consents: [],
        });
      }),
    );
    renderApp({ path: '/account', session });

    const toggle = await screen.findByRole('checkbox', { name: /share my contact details/i });
    expect(toggle).not.toBeChecked();

    await userEvent.setup().click(toggle);

    await waitFor(() => expect(toggle).toBeChecked());
    expect(sharedValue).toBe(true);
  });
});
