import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { Session } from '../../lib/session';
import { renderApp } from '../../test/renderApp';

function sessionWith(roles: Session['user']['roles']): Session {
  return { accessToken: 'token', user: { id: 'u-1', displayName: 'Ada', roles } };
}

describe('AC-013 role-aware header', () => {
  it('shows Browse, Log in and Register for anonymous users', () => {
    renderApp();

    expect(screen.getByRole('link', { name: 'Browse' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Log in' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Register' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Moderation' })).toBeNull();
    expect(screen.queryByRole('link', { name: 'Administration' })).toBeNull();
  });

  it('shows moderation but not administration to a moderator', () => {
    renderApp({ session: sessionWith(['USER', 'MODERATOR']) });

    expect(screen.getByRole('link', { name: 'Moderation' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Administration' })).toBeNull();
  });

  it('shows both moderation and administration to an admin', () => {
    renderApp({ session: sessionWith(['USER', 'ADMIN']) });

    expect(screen.getByRole('link', { name: 'Moderation' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Administration' })).toBeInTheDocument();
  });
});
