import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const card = {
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
  seller: { id: 's-1', displayName: 'Sam Seller', city: 'Berlin', contact: null },
  category: { slug: 'cameras', name: 'Cameras' },
};

function page(items: unknown[]) {
  return { items, page: 1, size: 20, totalElements: items.length, totalPages: 1 };
}

describe('FEAT-006 public catalog', () => {
  it('AC-061 sends the keyword to the catalog and renders the match', async () => {
    let received = '';
    server.use(
      http.get('/api/v1/catalog/listings', ({ request }) => {
        received = new URL(request.url).searchParams.get('query') ?? '';
        return HttpResponse.json(page(received === 'camera' ? [card] : []));
      }),
    );
    renderApp({ path: '/catalog' });

    await userEvent.type(await screen.findByLabelText(/search/i), 'camera');

    await waitFor(() => expect(screen.getByText('Vintage camera')).toBeInTheDocument());
    expect(received).toBe('camera');
    expect(screen.getByText(/1 listings/i)).toBeInTheDocument();
  });

  it('AC-064 hides contact details and offers login instead of actions', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () =>
        HttpResponse.json({
          ...card,
          status: 'ACTIVE',
          description: 'A working rangefinder from 1968.',
          condition: 'GOOD',
          images: [],
          auction: null,
          canBid: false,
          canBuyNow: false,
        }),
      ),
    );
    renderApp({ path: '/listings/l-1' });

    expect(await screen.findByRole('heading', { name: 'Vintage camera' })).toBeInTheDocument();
    expect(screen.getByText(/log in to ask the seller/i)).toBeInTheDocument();
    expect(screen.queryByText(/@example\.com/)).not.toBeInTheDocument();
    expect(screen.getByText(/log in to buy/i)).toBeInTheDocument();
  });

  it('AC-066 shows a sold listing with its final price', async () => {
    server.use(
      http.get('/api/v1/catalog/listings/:id', () =>
        HttpResponse.json({
          ...card,
          status: 'SOLD',
          description: 'A working rangefinder from 1968.',
          condition: 'GOOD',
          images: [],
          auction: null,
          canBid: false,
          canBuyNow: false,
        }),
      ),
    );
    renderApp({ path: '/listings/l-1' });

    expect(await screen.findByText(/has been sold/i)).toBeInTheDocument();
    expect(screen.getByText(/€50\.00/)).toBeInTheDocument();
  });
});
