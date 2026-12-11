import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';

export const emptyListingPage = { items: [], page: 1, size: 20, totalItems: 0 };

export const handlers = [
  http.get('/api/v1/catalog/listings', () => HttpResponse.json(emptyListingPage)),
  http.post('/api/v1/auth/refresh', () => HttpResponse.json({ accessToken: 'refreshed-access-token' })),
  http.post('/api/v1/auth/login', () =>
    HttpResponse.json({
      accessToken: 'login-access-token',
      user: { id: 'u-1', displayName: 'Ada', roles: ['USER'] },
    }),
  ),
];

export const server = setupServer(...handlers);
