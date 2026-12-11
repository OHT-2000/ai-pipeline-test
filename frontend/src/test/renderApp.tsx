import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render } from '@testing-library/react';
import { useEffect } from 'react';
import { MemoryRouter, useLocation, useNavigate, useRoutes } from 'react-router-dom';
import type { Location } from 'react-router-dom';
import { ApiProvider, SessionProvider } from '../app/providers';
import { routes } from '../app/router';
import type { Session } from '../lib/session';

function AppRoutes() {
  return useRoutes(routes);
}

function NavigationBridge({
  navigateRef,
  locationRef,
}: {
  navigateRef: { current: (to: string) => void };
  locationRef: { current: Location };
}) {
  const navigate = useNavigate();
  const location = useLocation();

  useEffect(() => {
    navigateRef.current = (to: string) => {
      void navigate(to);
    };
  }, [navigate, navigateRef]);

  useEffect(() => {
    locationRef.current = location;
  }, [location, locationRef]);

  return null;
}

/**
 * Renders the real route table inside a memory router. A non-data router is used so tests do not
 * depend on react-router's internal fetch for navigations; the application code path is identical.
 */
export function renderApp({
  path = '/',
  session = null,
}: {
  path?: string;
  session?: Session | null;
} = {}) {
  const navigateRef: { current: (to: string) => void } = { current: () => undefined };
  const locationRef: { current: Location } = {
    current: { pathname: path, search: '', hash: '', state: null, key: 'initial' },
  };
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 } },
  });

  const view = render(
    <SessionProvider initialSession={session}>
      <ApiProvider
        navigate={(to) => {
          navigateRef.current(to);
        }}
        getCurrentPath={() => `${locationRef.current.pathname}${locationRef.current.search}`}
      >
        <QueryClientProvider client={queryClient}>
          <MemoryRouter initialEntries={[path]}>
            <NavigationBridge navigateRef={navigateRef} locationRef={locationRef} />
            <AppRoutes />
          </MemoryRouter>
        </QueryClientProvider>
      </ApiProvider>
    </SessionProvider>,
  );

  return { ...view, queryClient, getLocation: () => locationRef.current };
}
