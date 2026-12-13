import { screen, waitFor, within } from '@testing-library/react';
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

const banner = {
  id: 'b-1',
  title: 'Spring sale',
  mediaId: null,
  imageUrl: 'https://cdn.example.com/banner.png',
  altText: 'Spring sale, up to 50% off',
  targetUrl: 'https://example.com/sale',
  slot: 'HOME_HERO',
  startsAt: '2026-12-01T00:00:00Z',
  endsAt: '2026-12-31T00:00:00Z',
  active: true,
  version: 1,
  createdAt: '2026-12-01T00:00:00Z',
};

const publicBanner = {
  id: banner.id,
  title: banner.title,
  imageUrl: banner.imageUrl,
  altText: banner.altText,
  targetUrl: banner.targetUrl,
  slot: banner.slot,
};

describe('FEAT-011 marketing banners UI', () => {
  it('AC-120 serves the hero banner on the home page and counts one impression', async () => {
    let impressions = 0;
    server.use(
      http.get('/api/v1/banners', () => HttpResponse.json([publicBanner])),
      http.post('/api/v1/banners/:id/impression', () => {
        impressions += 1;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderApp({ path: '/' });

    expect(await screen.findByAltText(/spring sale, up to 50% off/i)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /spring sale/i })).toHaveAttribute(
      'href',
      '/api/v1/banners/b-1/click',
    );
    await waitFor(() => expect(impressions).toBe(1));
  });

  it('AC-120 lets an admin create a banner with the active flag', async () => {
    let posted: Record<string, unknown> | null = null;
    server.use(
      http.get('/api/v1/admin/banners', () => HttpResponse.json({ items: [], page: 1, size: 50, totalItems: 0 })),
      http.post('/api/v1/admin/banners', async ({ request }) => {
        posted = (await request.json()) as Record<string, unknown>;
        return HttpResponse.json(banner, { status: 201 });
      }),
    );
    renderApp({ path: '/admin/banners', session: admin });

    await userEvent.type(await screen.findByLabelText(/^title$/i), 'Spring sale');
    await userEvent.type(screen.getByLabelText(/image url/i), banner.imageUrl);
    await userEvent.type(screen.getByLabelText(/alt text/i), banner.altText);
    await userEvent.clear(screen.getByLabelText(/target url/i));
    await userEvent.type(screen.getByLabelText(/target url/i), banner.targetUrl);
    await userEvent.click(screen.getByRole('button', { name: /create banner/i }));

    await waitFor(() => expect(posted).not.toBeNull());
    expect(posted).toMatchObject({
      title: 'Spring sale',
      imageUrl: banner.imageUrl,
      altText: banner.altText,
      targetUrl: banner.targetUrl,
      slot: 'HOME_HERO',
      active: true,
    });
  });

  it('AC-125 lists banners, reads their statistics and deletes one', async () => {
    let deleted = 0;
    server.use(
      http.get('/api/v1/admin/banners', () => HttpResponse.json({ items: [banner], page: 1, size: 50, totalItems: 1 })),
      http.get('/api/v1/admin/banners/:id/stats', () =>
        HttpResponse.json([{ date: '2026-12-11', impressions: 42, clicks: 7 }]),
      ),
      http.delete('/api/v1/admin/banners/:id', () => {
        deleted += 1;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderApp({ path: '/admin/banners', session: admin });

    await userEvent.click(await screen.findByRole('button', { name: /stats spring sale/i }));
    const stats = await screen.findByRole('region', { name: /banner statistics/i });
    expect(await within(stats).findByText('42')).toBeInTheDocument();
    expect(within(stats).getByText('7')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: /delete spring sale/i }));
    await waitFor(() => expect(deleted).toBe(1));
  });

  it('AC-121 keeps the banner screen away from a plain user', async () => {
    const user: Session = {
      accessToken: 'user-token',
      user: { id: 'u-1', displayName: 'Ada', roles: ['USER'] },
    };
    renderApp({ path: '/admin/banners', session: user });

    expect(await screen.findByText(/does not have permission/i)).toBeInTheDocument();
  });
});
