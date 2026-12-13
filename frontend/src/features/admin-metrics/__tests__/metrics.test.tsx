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

const metrics = {
  from: '2026-12-10',
  to: '2026-12-11',
  metrics: [
    { name: 'registrations_total', points: [{ date: '2026-12-10', value: 3 }, { date: '2026-12-11', value: 5 }] },
    { name: 'orders_paid_total', points: [{ date: '2026-12-11', value: 2 }] },
  ],
};

const entry = {
  id: 'a-1',
  actorId: 'admin-1',
  actorName: 'Root',
  action: 'SUSPEND_USER',
  targetType: 'USER',
  targetId: 'u-9',
  reasonCode: 'SPAM',
  notes: 'Repeated spam',
  createdAt: '2026-12-11T09:00:00Z',
};

describe('FEAT-012 telemetry UI', () => {
  it('AC-130 shows daily business counters to an admin', async () => {
    server.use(http.get('/api/v1/admin/metrics', () => HttpResponse.json(metrics)));
    renderApp({ path: '/admin/metrics', session: admin });

    expect(await screen.findByRole('columnheader', { name: /registrations/i })).toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: /orders paid/i })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: '2026-12-11' })).toBeInTheDocument();
  });

  it('AC-131 sends the chosen range to the API', async () => {
    let seen = '';
    server.use(
      http.get('/api/v1/admin/metrics', ({ request }) => {
        seen = new URL(request.url).search;
        return HttpResponse.json(metrics);
      }),
    );
    renderApp({ path: '/admin/metrics', session: admin });

    await screen.findByRole('columnheader', { name: /registrations/i });
    await userEvent.type(screen.getByLabelText(/^from$/i), '2026-12-01');

    await waitFor(() => expect(seen).toContain('from=2026-12-01'));
  });

  it('AC-132 lists the audit log and filters by target type', async () => {
    let seen = '';
    server.use(
      http.get('/api/v1/admin/audit', ({ request }) => {
        seen = new URL(request.url).search;
        return HttpResponse.json({ items: [entry], page: 1, size: 20, totalItems: 1 });
      }),
    );
    renderApp({ path: '/admin/audit', session: admin });

    expect(await screen.findByText('SUSPEND_USER')).toBeInTheDocument();
    expect(screen.getByText(/Repeated spam/)).toBeInTheDocument();

    await userEvent.type(screen.getByLabelText(/target type/i), 'USER');
    await userEvent.click(screen.getByRole('button', { name: /filter/i }));

    await waitFor(() => expect(seen).toContain('targetType=USER'));
  });
});
