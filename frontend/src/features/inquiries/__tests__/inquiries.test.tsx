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

const seller: Session = {
  accessToken: 'seller-token',
  user: { id: 'u-seller', displayName: 'Sam Seller', roles: ['USER'] },
};

const thread = {
  id: 't-1',
  status: 'OPEN',
  listingId: 'l-1',
  listingTitle: 'Vintage camera',
  buyer: { id: 'u-buyer', displayName: 'Bea Buyer', city: 'Vilnius' },
  seller: { id: 'u-seller', displayName: 'Sam Seller', city: null },
  createdAt: '2026-12-11T10:00:00Z',
  updatedAt: '2026-12-11T10:05:00Z',
  closedAt: null,
  messages: [
    { id: 'm-1', senderId: 'u-buyer', senderName: 'Bea Buyer', body: 'Is the lens clean?', createdAt: '2026-12-11T10:00:00Z' },
  ],
};

const listingDetail = {
  id: 'l-1',
  title: 'Vintage camera',
  primaryImageUrl: null,
  saleMode: 'FIXED_PRICE',
  price: { amountMinor: 5000, currency: 'EUR' },
  currentHighBid: null,
  bidCount: 0,
  endsAt: null,
  timeRemainingSeconds: 0,
  reserveMet: false,
  seller: { id: 'u-seller', displayName: 'Sam Seller', city: 'Berlin', contact: null },
  category: { slug: 'cameras', name: 'Cameras' },
  status: 'ACTIVE',
  description: 'A working rangefinder from 1968.',
  condition: 'GOOD',
  images: [],
  auction: null,
  canBid: false,
  canBuyNow: false,
};

function problem(code: string, detail: string) {
  return HttpResponse.json(
    { type: 'https://marketplace.example/problems/forbidden', title: 'Seller cannot buy', status: 403, detail, code },
    { status: 403, headers: { 'Content-Type': 'application/problem+json' } },
  );
}

describe('FEAT-009 inquiries UI', () => {
  it('AC-101 hides the inquiry action on the seller\'s own listing', async () => {
    server.use(http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(listingDetail)));
    renderApp({ path: '/listings/l-1', session: seller });

    expect(await screen.findByText(/this is your listing/i)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /ask the seller/i })).not.toBeInTheDocument();
  });

  it('AC-101 shows the reason when the server refuses the inquiry', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () => HttpResponse.json(listingDetail)),
      http.post('/api/v1/inquiries', () =>
        problem('MARKETPLACE_SELF_PURCHASE', 'You cannot open an inquiry on your own listing'),
      ),
    );
    renderApp({ path: '/listings/l-1', session: buyer });

    await userEvent.click(await screen.findByRole('button', { name: /ask the seller/i }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'You cannot open an inquiry on your own listing.',
    );
  });

  it('AC-100 lists conversations with the other party and message count', async () => {
    server.use(
      http.get('/api/v1/inquiries', () =>
        HttpResponse.json({ items: [thread], page: 1, size: 50, totalItems: 1 }),
      ),
    );
    renderApp({ path: '/inquiries', session: buyer });

    expect(await screen.findByRole('link', { name: /vintage camera/i })).toBeInTheDocument();
    expect(screen.getByText('Sam Seller')).toBeInTheDocument();
    expect(screen.getByText('1 messages')).toBeInTheDocument();
  });

  it('AC-103 sends a message and shows it in the conversation', async () => {
    server.use(
      http.get('/api/v1/inquiries/:id', () => HttpResponse.json(thread)),
      http.post('/api/v1/inquiries/:id/messages', () =>
        HttpResponse.json({
          id: 'm-2',
          senderId: 'u-buyer',
          senderName: 'Bea Buyer',
          body: 'And the shutter?',
          createdAt: '2026-12-11T10:06:00Z',
        }, { status: 201 }),
      ),
    );
    renderApp({ path: '/inquiries/t-1', session: buyer });

    await userEvent.type(await screen.findByLabelText(/your message/i), 'And the shutter?');
    await userEvent.click(screen.getByRole('button', { name: /^send$/i }));

    await waitFor(() => expect(screen.getByText('And the shutter?')).toBeInTheDocument());
    expect(screen.getByText('Is the lens clean?')).toBeInTheDocument();
  });

  it('AC-104 a closed conversation hides the composer and keeps the history', async () => {
    server.use(
      http.get('/api/v1/inquiries/:id', () =>
        HttpResponse.json({ ...thread, status: 'CLOSED', closedAt: '2026-12-11T11:00:00Z' }),
      ),
    );
    renderApp({ path: '/inquiries/t-1', session: seller });

    expect(await screen.findByText(/this conversation is closed/i)).toBeInTheDocument();
    expect(screen.getByText('Is the lens clean?')).toBeInTheDocument();
    expect(screen.queryByLabelText(/your message/i)).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /close conversation/i })).not.toBeInTheDocument();
  });

  it('the seller can close an open conversation', async () => {
    server.use(
      http.get('/api/v1/inquiries/:id', () => HttpResponse.json(thread)),
      http.post('/api/v1/inquiries/:id/close', () =>
        HttpResponse.json({ ...thread, status: 'CLOSED', closedAt: '2026-12-11T11:00:00Z' }),
      ),
    );
    renderApp({ path: '/inquiries/t-1', session: seller });

    await userEvent.click(await screen.findByRole('button', { name: /close conversation/i }));

    await waitFor(() => expect(screen.getByText(/this conversation is closed/i)).toBeInTheDocument());
  });
});
