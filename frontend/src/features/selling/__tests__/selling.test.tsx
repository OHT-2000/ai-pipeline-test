import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../../lib/session';
import { server } from '../../../test/server';
import { renderApp } from '../../../test/renderApp';

const seller: Session = {
  accessToken: 'seller-token',
  user: { id: 'seller-1', displayName: 'Sam Seller', roles: ['USER'] },
};

const category = { id: 'c-1', slug: 'cameras', name: 'Cameras' };

function listing(status: string, version = 0) {
  return {
    id: 'l-1',
    title: 'Vintage camera',
    status,
    version,
    price: { amountMinor: 5000, currency: 'EUR' },
    images: [],
  };
}

function page(items: unknown[]) {
  return { items, page: 1, size: 20, totalItems: items.length };
}

describe('FEAT-005 seller workspace', () => {
  it('AC-040 creates a draft and shows it in the workspace', async () => {
    let created = false;
    server.use(
      http.get('/api/v1/categories', () => HttpResponse.json([category])),
      http.get('/api/v1/listings/mine', () => HttpResponse.json(page(created ? [listing('DRAFT')] : []))),
      http.post('/api/v1/listings', () => {
        created = true;
        return HttpResponse.json(listing('DRAFT'), { status: 201 });
      }),
    );
    renderApp({ path: '/sell', session: seller });

    await userEvent.type(await screen.findByLabelText(/title/i), 'Vintage camera');
    await userEvent.type(screen.getByLabelText(/description/i), 'A working rangefinder from 1968.');
    await userEvent.selectOptions(screen.getByLabelText(/category/i), 'c-1');
    await userEvent.type(screen.getByLabelText(/price in eur/i), '50');
    await userEvent.click(screen.getByRole('button', { name: /save draft/i }));

    await waitFor(() =>
      expect(screen.getByRole('button', { name: /publish vintage camera/i })).toBeInTheDocument(),
    );
    expect(screen.getByText(/DRAFT/)).toBeInTheDocument();
  });

  it('AC-042 explains why a listing without an image cannot be published', async () => {
    server.use(
      http.get('/api/v1/categories', () => HttpResponse.json([category])),
      http.get('/api/v1/listings/mine', () => HttpResponse.json(page([listing('DRAFT')]))),
      http.post('/api/v1/listings/:id/publish', () =>
        HttpResponse.json(
          {
            type: 'about:blank',
            title: 'Listing not publishable',
            status: 422,
            code: 'MARKETPLACE_LISTING_NOT_PUBLISHABLE',
            errors: [{ field: 'images', message: 'at least one image is required' }],
          },
          { status: 422 },
        ),
      ),
    );
    renderApp({ path: '/sell', session: seller });

    await userEvent.click(await screen.findByRole('button', { name: /publish vintage camera/i }));

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent(/missing something it needs/i),
    );
  });

  it('AC-046 archives a live listing and shows the new status', async () => {
    let archived = false;
    server.use(
      http.get('/api/v1/categories', () => HttpResponse.json([category])),
      http.get('/api/v1/listings/mine', () =>
        HttpResponse.json(page([listing(archived ? 'ARCHIVED' : 'ACTIVE', archived ? 2 : 1)])),
      ),
      http.post('/api/v1/listings/:id/archive', () => {
        archived = true;
        return HttpResponse.json(listing('ARCHIVED', 2));
      }),
    );
    renderApp({ path: '/sell', session: seller });

    await userEvent.click(await screen.findByRole('button', { name: /archive vintage camera/i }));

    await waitFor(() => expect(screen.getByText(/ARCHIVED/)).toBeInTheDocument());
  });
});
