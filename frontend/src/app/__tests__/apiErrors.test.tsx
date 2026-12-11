import { screen } from '@testing-library/react';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import { server } from '../../test/server';
import { renderApp } from '../../test/renderApp';

function problemResponse(code: string, correlationId: string) {
  return HttpResponse.json(
    {
      type: 'https://marketplace.example/problems/conflict',
      title: 'Conflict',
      status: 409,
      detail: 'The bid is below the current amount',
      code,
      instance: correlationId,
    },
    { status: 409, headers: { 'Content-Type': 'application/problem+json', 'X-Correlation-Id': correlationId } },
  );
}

describe('AC-012 problem+json rendering', () => {
  it('renders the mapped message and exposes the code and correlation id', async () => {
    server.use(http.get('/api/v1/catalog/listings', () => problemResponse('MARKETPLACE_BID_TOO_LOW', 'corr-abc-123')));

    renderApp({ path: '/catalog' });

    expect(await screen.findByText(/your bid must be higher than the current bid/i)).toBeInTheDocument();
    expect(screen.getByText('MARKETPLACE_BID_TOO_LOW')).toBeInTheDocument();
    expect(screen.getByText('corr-abc-123')).toBeInTheDocument();
  });

  it('falls back to the generic message for an unmapped code while keeping the code visible', async () => {
    server.use(
      http.get('/api/v1/catalog/listings', () => problemResponse('MARKETPLACE_SOMETHING_UNMAPPED', 'corr-xyz-999')),
    );

    renderApp({ path: '/catalog' });

    expect(await screen.findByText(/something went wrong/i)).toBeInTheDocument();
    expect(screen.getByText('MARKETPLACE_SOMETHING_UNMAPPED')).toBeInTheDocument();
    expect(screen.getByText('corr-xyz-999')).toBeInTheDocument();
  });
});
