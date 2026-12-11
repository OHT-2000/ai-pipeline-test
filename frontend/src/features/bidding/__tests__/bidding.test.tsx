import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const bidder: Session = {
  accessToken: 'bidder-token',
  user: { id: 'u-2', displayName: 'Bea Bidder', roles: ['USER'] },
};

const auctionDetail = {
  id: 'l-1',
  title: 'Vintage camera',
  status: 'ACTIVE',
  primaryImageUrl: null,
  saleMode: 'AUCTION',
  price: null,
  currentHighBid: null,
  bidCount: 0,
  endsAt: null,
  timeRemainingSeconds: 3600,
  reserveMet: false,
  seller: { id: 's-1', displayName: 'Sam Seller', city: 'Berlin', contact: null },
  category: { slug: 'cameras', name: 'Cameras' },
  description: 'A working rangefinder from 1968.',
  condition: 'GOOD',
  images: [],
  auction: {
    currentHighBid: null,
    bidCount: 0,
    endsAt: null,
    timeRemainingSeconds: 3600,
    reserveMet: false,
    buyNowPrice: { amountMinor: 9000, currency: 'EUR' },
    minimumNextBid: { amountMinor: 1000, currency: 'EUR' },
  },
  canBid: true,
  canBuyNow: true,
};

function bidsPage(items: unknown[]) {
  return { items, page: 1, size: 20, totalElements: items.length, totalPages: 1 };
}

describe('FEAT-007 bidding UI', () => {
  it('AC-070 sends the bid with an idempotency key and confirms the new high bid', async () => {
    let sentKey = '';
    let sentBody: unknown = null;
    server.use(
      http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(auctionDetail)),
      http.get('/api/v1/catalog/listings/:id/bids', () => HttpResponse.json(bidsPage([]))),
      http.post('/api/v1/listings/:id/bids', async ({ request }) => {
        sentKey = request.headers.get('Idempotency-Key') ?? '';
        sentBody = await request.json();
        return HttpResponse.json(
          {
            bid: { id: 'b-1', amount: { amountMinor: 2500, currency: 'EUR' }, status: 'ACTIVE' },
            currentHighBid: { amountMinor: 2500, currency: 'EUR' },
            bidCount: 1,
            minimumNextBid: { amountMinor: 2600, currency: 'EUR' },
          },
          { status: 201 },
        );
      }),
    );
    renderApp({ path: '/listings/l-1', session: bidder });

    await userEvent.type(await screen.findByLabelText(/your bid in eur/i), '25');
    await userEvent.click(screen.getByRole('button', { name: /place bid/i }));

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(/highest bidder at €25\.00/i));
    expect(sentKey).not.toBe('');
    expect(sentBody).toEqual({ amount: { amountMinor: 2500, currency: 'EUR' } });
  });

  it('AC-071 tells the bidder the smallest acceptable amount from the server', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(auctionDetail)),
      http.get('/api/v1/catalog/listings/:id/bids', () => HttpResponse.json(bidsPage([]))),
      http.post('/api/v1/listings/:id/bids', () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Bid too low',
            status: 409,
            code: 'MARKETPLACE_BID_TOO_LOW',
            detail: 'The bid must be at least 2600',
            meta: { minimumAcceptableAmountMinor: 2600 },
          },
          { status: 409 },
        ),
      ),
    );
    renderApp({ path: '/listings/l-1', session: bidder });

    await userEvent.type(await screen.findByLabelText(/your bid in eur/i), '26');
    await userEvent.click(screen.getByRole('button', { name: /place bid/i }));

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent(/smallest acceptable bid is €26\.00/i),
    );
  });

  it('AC-078 buys now at the asking price and confirms the purchase', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(auctionDetail)),
      http.get('/api/v1/catalog/listings/:id/bids', () => HttpResponse.json(bidsPage([]))),
      http.post('/api/v1/listings/:id/buy-now', ({ request }) =>
        request.headers.get('Idempotency-Key')
          ? HttpResponse.json(
              { orderId: 'o-1', listingId: 'l-1', amount: { amountMinor: 9000, currency: 'EUR' } },
              { status: 201 },
            )
          : HttpResponse.json({ code: 'MARKETPLACE_IDEMPOTENCY_KEY_REQUIRED' }, { status: 400 }),
      ),
    );
    renderApp({ path: '/listings/l-1', session: bidder });

    await userEvent.click(await screen.findByRole('button', { name: /buy now for €90\.00/i }));

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent(/bought for €90\.00/i));
  });

  it('shows the masked bid history', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(auctionDetail)),
      http.get('/api/v1/catalog/listings/:id/bids', () =>
        HttpResponse.json(
          bidsPage([
            { amount: { amountMinor: 2100, currency: 'EUR' }, placedAt: '2026-12-11T10:00:00Z', bidderDisplayName: 'J***e' },
          ]),
        ),
      ),
    );
    renderApp({ path: '/listings/l-1', session: bidder });

    expect(await screen.findByText(/by J\*\*\*e/i)).toBeInTheDocument();
  });
});
