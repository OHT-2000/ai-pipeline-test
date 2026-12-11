import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const admin: Session = {
  accessToken: 'admin-token',
  user: { id: 'admin-1', displayName: 'Root', roles: ['USER', 'ADMIN'] },
};

const target = {
  id: 'user-2',
  email: 'target@example.com',
  displayName: 'Target User',
  roles: ['USER'],
  status: 'ACTIVE',
  createdAt: '2026-01-01T00:00:00Z',
  lastLoginAt: null,
};

describe('FEAT-004 role administration UI', () => {
  it('AC-031 grants a role and shows the new role without a reload', async () => {
    let granted = false;
    server.use(
      http.get('/api/v1/admin/users', () =>
        HttpResponse.json({ items: [{ ...target, roles: granted ? ['USER', 'MODERATOR'] : ['USER'] }], page: 1, size: 20, totalItems: 1 }),
      ),
      http.post('/api/v1/admin/users/:id/roles', async () => {
        granted = true;
        return HttpResponse.json({ ...target, roles: ['USER', 'MODERATOR'] });
      }),
    );
    renderApp({ path: '/admin', session: admin });

    await userEvent.setup().click(await screen.findByRole('button', { name: /make moderator/i }));

    await waitFor(() => expect(screen.getByText(/USER, MODERATOR/)).toBeInTheDocument());
    expect(screen.getByRole('button', { name: /revoke moderator/i })).toBeInTheDocument();
  });

  it('AC-032 surfaces the forbidden problem when the role is not allowed', async () => {
    server.use(
      http.get('/api/v1/admin/users', () => HttpResponse.json({ items: [target], page: 1, size: 20, totalItems: 1 })),
      http.post('/api/v1/admin/users/:id/roles', () =>
        HttpResponse.json(
          {
            type: 'https://marketplace.example/problems/marketplace-forbidden',
            title: 'Forbidden',
            status: 403,
            detail: 'Your role does not allow this action',
            code: 'MARKETPLACE_FORBIDDEN',
            instance: 'corr-role-1',
          },
          { status: 403, headers: { 'Content-Type': 'application/problem+json', 'X-Correlation-Id': 'corr-role-1' } },
        ),
      ),
    );
    renderApp({ path: '/admin', session: admin });

    await userEvent.setup().click(await screen.findByRole('button', { name: /make admin/i }));

    expect(await screen.findByText(/you do not have permission/i)).toBeInTheDocument();
    expect(screen.getByText('MARKETPLACE_FORBIDDEN')).toBeInTheDocument();
  });
});
