import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';

export const emptyListingPage = { items: [], page: 1, size: 20, totalItems: 0 };

export const handlers = [
  http.get('/api/v1/catalog/listings', () => HttpResponse.json(emptyListingPage)),
  http.get('/api/v1/banners', () => HttpResponse.json([])),
  http.post('/api/v1/auth/refresh', () => HttpResponse.json({ accessToken: 'refreshed-access-token' })),
  http.post('/api/v1/auth/register', () =>
    HttpResponse.json(
      {
        accessToken: 'register-access-token',
        user: { id: 'u-2', email: 'new@example.com', displayName: 'Grace Hopper', roles: ['USER'], status: 'ACTIVE' },
      },
      { status: 201 },
    ),
  ),
  http.post('/api/v1/auth/password-reset/request', () =>
    HttpResponse.json({ status: 'accepted' }, { status: 202 }),
  ),
  http.post('/api/v1/auth/password-reset/confirm', () => new HttpResponse(null, { status: 204 })),
  http.get('/api/v1/me', () =>
    HttpResponse.json({
      user: { id: 'u-1', displayName: 'Ada', email: 'ada@example.com', roles: ['USER'], status: 'ACTIVE' },
      phone: '+4915112345678',
      city: 'Berlin',
      contactSharingEnabled: false,
      consents: [{ type: 'TERMS', documentVersion: '2026-01', grantedAt: '2026-01-01T00:00:00Z' }],
    }),
  ),
  http.patch('/api/v1/me', async ({ request }) => {
    const body = (await request.json()) as { contactSharingEnabled?: boolean };
    return HttpResponse.json({
      user: { id: 'u-1', displayName: 'Ada', email: 'ada@example.com', roles: ['USER'], status: 'ACTIVE' },
      phone: '+4915112345678',
      city: 'Berlin',
      contactSharingEnabled: body.contactSharingEnabled ?? false,
      consents: [{ type: 'CONTACT_SHARING', documentVersion: '1', grantedAt: '2026-01-01T00:00:00Z' }],
    });
  }),
  http.get('/api/v1/admin/users', () =>
    HttpResponse.json({
      items: [
        {
          id: 'u-2',
          email: 'target@example.com',
          displayName: 'Target User',
          roles: ['USER'],
          status: 'ACTIVE',
          createdAt: '2026-01-01T00:00:00Z',
          lastLoginAt: null,
        },
      ],
      page: 1,
      size: 20,
      totalItems: 1,
    }),
  ),
  http.post('/api/v1/auth/login', () =>
    HttpResponse.json({
      accessToken: 'login-access-token',
      user: { id: 'u-1', displayName: 'Ada', roles: ['USER'] },
    }),
  ),
];

export const server = setupServer(...handlers);
