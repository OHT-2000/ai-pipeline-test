import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const moderator: Session = {
  accessToken: 'mod-token',
  user: { id: 'u-mod', displayName: 'Mo Moderator', roles: ['MODERATOR'] },
};

const report = {
  id: 'r-1',
  listingId: 'l-1',
  listingTitle: 'Counterfeit camera',
  reporterId: 'u-buyer',
  reporterName: 'Bea Buyer',
  reasonCode: 'FRAUD',
  details: 'The serial number is fake.',
  status: 'OPEN',
  createdAt: '2026-12-11T10:00:00Z',
  resolvedAt: null,
  resolutionNotes: null,
};

describe('FEAT-010 moderation UI', () => {
  it('AC-110 lists open reports with the reason and reporter', async () => {
    server.use(
      http.get('/api/v1/moderation/reports', () =>
        HttpResponse.json({ items: [report], page: 1, size: 50, totalItems: 1 }),
      ),
    );
    renderApp({ path: '/moderation', session: moderator });

    expect(await screen.findByRole('heading', { name: /counterfeit camera/i })).toBeInTheDocument();
    expect(screen.getByText(/FRAUD · reported by Bea Buyer/i)).toBeInTheDocument();
    expect(screen.getByText('The serial number is fake.')).toBeInTheDocument();
  });

  it('AC-115 dismissing a report sends the outcome and confirms', async () => {
    let sent = '';
    server.use(
      http.get('/api/v1/moderation/reports', () =>
        HttpResponse.json({ items: [report], page: 1, size: 50, totalItems: 1 }),
      ),
      http.post('/api/v1/moderation/reports/:id/resolve', async ({ request }) => {
        sent = JSON.stringify(await request.json());
        return HttpResponse.json({ ...report, status: 'DISMISSED' });
      }),
    );
    renderApp({ path: '/moderation', session: moderator });

    await userEvent.click(await screen.findByRole('button', { name: /^dismiss$/i }));

    await waitFor(() => expect(screen.getByText('Report dismissed.')).toBeInTheDocument());
    expect(sent).toContain('DISMISSED');
  });

  it('AC-112 hiding a listing from the queue calls the hide endpoint', async () => {
    let hidden = '';
    server.use(
      http.get('/api/v1/moderation/reports', () =>
        HttpResponse.json({ items: [report], page: 1, size: 50, totalItems: 1 }),
      ),
      http.post('/api/v1/moderation/listings/:id/hide', ({ params }) => {
        hidden = String(params.id);
        return HttpResponse.json({ listingId: 'l-1', status: 'SUSPENDED' });
      }),
    );
    renderApp({ path: '/moderation', session: moderator });

    await userEvent.click(await screen.findByRole('button', { name: /hide listing/i }));

    await waitFor(() => expect(screen.getByText('Listing hidden.')).toBeInTheDocument());
    expect(hidden).toBe('l-1');
  });
});
