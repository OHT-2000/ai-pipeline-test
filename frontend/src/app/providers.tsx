import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { createApiClient } from '../lib/apiClient';
import type { ApiClient } from '../lib/apiClient';
import { refreshSession } from '../lib/refresh';
import { tokenStore } from '../lib/session';
import type { Session } from '../lib/session';

interface SessionContextValue {
  session: Session | null;
  signIn: (session: Session) => void;
  signOut: () => void;
}

const SessionContext = createContext<SessionContextValue | null>(null);
const ApiContext = createContext<ApiClient | null>(null);

const browserPath = () => `${window.location.pathname}${window.location.search}`;

export function SessionProvider({
  children,
  initialSession = null,
}: {
  children: ReactNode;
  initialSession?: Session | null;
}) {
  const [session, setSession] = useState<Session | null>(() => {
    tokenStore.set(initialSession?.accessToken ?? null);
    return initialSession;
  });

  const signIn = useCallback((next: Session) => {
    tokenStore.set(next.accessToken);
    setSession(next);
  }, []);

  const signOut = useCallback(() => {
    tokenStore.set(null);
    setSession(null);
  }, []);

  const value = useMemo(() => ({ session, signIn, signOut }), [session, signIn, signOut]);

  return <SessionContext.Provider value={value}>{children}</SessionContext.Provider>;
}

export function useSession(): SessionContextValue {
  const context = useContext(SessionContext);
  if (!context) {
    throw new Error('useSession must be used inside SessionProvider');
  }
  return context;
}

export function ApiProvider({
  children,
  navigate,
  getCurrentPath = browserPath,
}: {
  children: ReactNode;
  navigate: (to: string) => void;
  getCurrentPath?: () => string;
}) {
  const { signOut } = useSession();

  const client = useMemo(
    () =>
      createApiClient({
        getToken: () => tokenStore.get(),
        refresh: () => refreshSession(),
        onUnauthenticated: () => {
          signOut();
          navigate(`/login?returnTo=${encodeURIComponent(getCurrentPath())}`);
        },
      }),
    [navigate, signOut, getCurrentPath],
  );

  return <ApiContext.Provider value={client}>{children}</ApiContext.Provider>;
}

export function useApi(): ApiClient {
  const context = useContext(ApiContext);
  if (!context) {
    throw new Error('useApi must be used inside ApiProvider');
  }
  return context;
}

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: 1, refetchOnWindowFocus: false },
    },
  });
}

export function AppProviders({
  children,
  navigate,
  initialSession = null,
}: {
  children: ReactNode;
  navigate: (to: string) => void;
  initialSession?: Session | null;
}) {
  const [queryClient] = useState(createQueryClient);
  return (
    <SessionProvider initialSession={initialSession}>
      <ApiProvider navigate={navigate}>
        <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
      </ApiProvider>
    </SessionProvider>
  );
}
