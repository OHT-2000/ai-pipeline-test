import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const buyer: Session = {
  accessToken: 'buyer-token',
  user: { id: 'u-buyer', displayName: 'Bea Buyer', roles: ['USER'] },
};

const awaiting = {
  id: 'o-1',
  status: 'AWAITING_PAYMENT',
  origin: 'BUY_NOW',
  listingId: 'l-1',
  listingTitle: 'Vintage camera',
  buyer: { id: 'u-buyer', displayName: 'Bea Buyer' },
  seller: { id: 'u-seller', displayName: 'Sam Seller' },
  itemPrice: { amountMinor: 1999, currency: 'EUR' },
  fee: { amountMinor: 0, currency: 'EUR' },
  total: { amountMinor: 1999, currency: 'EUR' },
  paymentDueAt: '2026-12-13T10:00:00Z',
  paidAt: null,
  completedAt: null,
  createdAt: '2026-12-11T10:00:00Z',
  counterpartyContact: null,
  payment: null,
};

const paid = {
  ...awaiting,
  status: 'PAID',
  paidAt: '2026-12-11T11:00:00Z',
  counterpartyContact: { email: 'seller@example.com', phone: null },
  payment: { provider: 'SIMULATED', status: 'CAPTURED', capturedAt: '2026-12-11T11:00:00Z' },
};

describe('FEAT-008 orders UI', () => {
  it('AC-090 lists purchases with status and total', async () => {
    server.use(
      http.get('/api/v1/orders', () =>
        HttpResponse.json({ items: [awaiting], page: 1, size: 50, totalItems: 1 }),
      ),
    );
    renderApp({ path: '/orders', session: buyer });

    expect(await screen.findByRole('link', { name: /vintage camera/i })).toBeInTheDocument();
    expect(screen.getByText('Awaiting payment')).toBeInTheDocument();
    expect(screen.getByText('€19.99')).toBeInTheDocument();
    expect(screen.getByText(/simulated payment/i)).toBeInTheDocument();
  });

  it('switches to the sales view', async () => {
    let requested = '';
    server.use(
      http.get('/api/v1/orders', ({ request }) => {
        requested = new URL(request.url).searchParams.get('role') ?? '';
        return HttpResponse.json({ items: [], page: 1, size: 50, totalItems: 0 });
      }),
    );
    renderApp({ path: '/orders', session: buyer });

    await userEvent.click(await screen.findByRole('button', { name: /sales/i }));

    await waitFor(() => expect(requested).toBe('seller'));
    expect(await screen.findByText(/have not sold anything yet/i)).toBeInTheDocument();
  });

  it('AC-091 paying shows the paid state and the counterparty contact', async () => {
    let sentKey = '';
    server.use(
      http.get('/api/v1/orders/:id', () => HttpResponse.json(awaiting)),
      http.post('/api/v1/orders/:id/payment', ({ request }) => {
        sentKey = request.headers.get('Idempotency-Key') ?? '';
        return HttpResponse.json(paid);
      }),
    );
    renderApp({ path: '/orders/o-1', session: buyer });

    await userEvent.click(await screen.findByRole('button', { name: /pay €19\.99/i }));

    await waitFor(() => expect(screen.getByText('Paid')).toBeInTheDocument());
    expect(screen.getByText('seller@example.com')).toBeInTheDocument();
    expect(sentKey).not.toBe('');
  });

  it('AC-096 cancelling shows the cancelled state', async () => {
    server.use(
      http.get('/api/v1/orders/:id', () => HttpResponse.json(awaiting)),
      http.post('/api/v1/orders/:id/cancel', () =>
        HttpResponse.json({ ...awaiting, status: 'CANCELLED' }),
      ),
    );
    renderApp({ path: '/orders/o-1', session: buyer });

    await userEvent.click(await screen.findByRole('button', { name: /cancel order/i }));

    await waitFor(() => expect(screen.getByText('Cancelled')).toBeInTheDocument());
  });
});
