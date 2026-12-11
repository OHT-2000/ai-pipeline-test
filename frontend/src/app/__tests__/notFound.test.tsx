import { screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { renderApp } from '../../test/renderApp';

describe('AC-011 unknown route', () => {
  it('renders the not-found page with a link home and no console error', async () => {
    const consoleError = vi.spyOn(console, 'error').mockImplementation(() => {});

    renderApp({ path: '/nope' });

    expect(await screen.findByRole('heading', { name: /page not found/i })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /go to the home page/i })).toHaveAttribute('href', '/');
    expect(consoleError).not.toHaveBeenCalled();
  });
});
