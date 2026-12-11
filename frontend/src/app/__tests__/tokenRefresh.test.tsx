import { screen, waitFor } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../lib/session';
import { emptyListingPage, server } from '../../test/server';
import { renderApp } from '../../test/renderApp';

const session: Session = {
  accessToken: 'expired-token',
  user: { id: 'u-1', displayName: 'Ada', roles: ['USER'] },
};

describe('AC-014 single refresh and retry', () => {
  it('refreshes exactly once and retries the original request', async () => {
    let listingCalls = 0;
    let refreshCalls = 0;

    server.use(
      http.get('/api/v1/catalog/listings', () => {
        listingCalls += 1;
        return listingCalls === 1 ? new HttpResponse(null, { status: 401 }) : HttpResponse.json(emptyListingPage);
      }),
      http.post('/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return HttpResponse.json({ accessToken: 'fresh-token' });
      }),
    );

    renderApp({ path: '/catalog', session });

    expect(await screen.findByText(/no listings yet/i)).toBeInTheDocument();
    expect(refreshCalls).toBe(1);
    expect(listingCalls).toBe(2);
  });

  it('redirects without a second refresh when the retried request is unauthorized again', async () => {
    let listingCalls = 0;
    let refreshCalls = 0;

    server.use(
      http.get('/api/v1/catalog/listings', () => {
        listingCalls += 1;
        return new HttpResponse(null, { status: 401 });
      }),
      http.post('/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return HttpResponse.json({ accessToken: 'fresh-token' });
      }),
    );

    const { getLocation } = renderApp({ path: '/catalog', session });

    await waitFor(() => expect(getLocation().pathname).toBe('/login'));
    expect(refreshCalls).toBe(1);
    expect(listingCalls).toBe(2);
  });

  it('redirects to login without a second refresh when the refresh fails', async () => {
    let listingCalls = 0;
    let refreshCalls = 0;

    server.use(
      http.get('/api/v1/catalog/listings', () => {
        listingCalls += 1;
        return new HttpResponse(null, { status: 401 });
      }),
      http.post('/api/v1/auth/refresh', () => {
        refreshCalls += 1;
        return new HttpResponse(null, { status: 401 });
      }),
    );

    const { getLocation } = renderApp({ path: '/catalog', session });

    await waitFor(() => expect(getLocation().pathname).toBe('/login'));
    expect(getLocation().search).toContain('returnTo=%2Fcatalog');
    expect(refreshCalls).toBe(1);
    expect(listingCalls).toBe(1);
    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument();
  });
});
