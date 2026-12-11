import { Navigate, useLocation } from 'react-router-dom';
import type { ReactNode } from 'react';
import { useSession } from '../app/providers';
import type { Role } from '../lib/session';
import { NoAccessPage } from './noAccessPage';

/** Client-side affordance only; the server remains the enforcement point (FR-203). */
export function RequireRole({ roles, children }: { roles: Role[]; children: ReactNode }) {
  const { session } = useSession();
  const location = useLocation();

  if (!session) {
    const returnTo = encodeURIComponent(`${location.pathname}${location.search}`);
    return <Navigate to={`/login?returnTo=${returnTo}`} replace />;
  }
  const allowed = roles.some((role) => session.user.roles.includes(role));
  return allowed ? <>{children}</> : <NoAccessPage />;
}
