import { toApiError } from './errors';
import type { ApiError } from './errors';

export interface ApiClientOptions {
  getToken: () => string | null;
  refresh: () => Promise<boolean>;
  onUnauthenticated: () => void;
  fetchImpl?: typeof fetch;
  correlationIdFactory?: () => string;
}

export interface ApiClient {
  get<T>(path: string): Promise<T>;
  post<T>(path: string, body?: unknown, headers?: Record<string, string>): Promise<T>;
  patch<T>(path: string, body?: unknown): Promise<T>;
  put<T>(path: string, body?: unknown): Promise<T>;
  delete<T>(path: string): Promise<T>;
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

const CORRELATION_HEADER = 'X-Correlation-Id';

/**
 * Single typed entry point for the API. Guarantees from FEAT-002:
 * bearer token when present, correlation id on every call, exactly one refresh-and-retry on 401,
 * and every failure surfaced as ApiError (FR-204, FR-205).
 */
export function createApiClient(options: ApiClientOptions): ApiClient {
  const doFetch = options.fetchImpl ?? fetch;
  const newCorrelationId = options.correlationIdFactory ?? defaultCorrelationId;
  let refreshInFlight: Promise<boolean> | null = null;

  function refreshOnce(): Promise<boolean> {
    refreshInFlight ??= options.refresh().finally(() => {
      refreshInFlight = null;
    });
    return refreshInFlight;
  }

  async function send(method: Method, path: string, body: unknown, correlationId: string,
                      extraHeaders: Record<string, string> = {}): Promise<Response> {
    const headers: Record<string, string> = {
      Accept: 'application/json, application/problem+json',
      [CORRELATION_HEADER]: correlationId,
      ...extraHeaders,
    };
    const token = options.getToken();
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    return doFetch(path, {
      method,
      headers,
      credentials: 'include',
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  }

  async function request<T>(method: Method, path: string, body?: unknown,
                            headers?: Record<string, string>): Promise<T> {
    const correlationId = newCorrelationId();
    let response = await send(method, path, body, correlationId, headers);

    if (response.status === 401) {
      const refreshed = await refreshOnce();
      if (!refreshed) {
        options.onUnauthenticated();
        throw await errorFrom(response, correlationId);
      }
      response = await send(method, path, body, correlationId, headers);
      if (response.status === 401) {
        options.onUnauthenticated();
        throw await errorFrom(response, correlationId);
      }
    }

    if (!response.ok) {
      throw await errorFrom(response, correlationId);
    }
    return parseBody<T>(response);
  }

  async function errorFrom(response: Response, correlationId: string): Promise<ApiError> {
    const headerId = response.headers.get(CORRELATION_HEADER) ?? correlationId;
    let body: unknown = null;
    try {
      body = await response.json();
    } catch {
      body = null;
    }
    return toApiError(response.status, body, headerId);
  }

  return {
    get: <T>(path: string) => request<T>('GET', path),
    post: <T>(path: string, body?: unknown, headers?: Record<string, string>) =>
      request<T>('POST', path, body, headers),
    patch: <T>(path: string, body?: unknown) => request<T>('PATCH', path, body),

    put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body),
    delete: <T>(path: string) => request<T>('DELETE', path),
  };
}

async function parseBody<T>(response: Response): Promise<T> {
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

function defaultCorrelationId(): string {
  const globalCrypto = globalThis.crypto as Crypto | undefined;
  if (globalCrypto && typeof globalCrypto.randomUUID === 'function') {
    return globalCrypto.randomUUID();
  }
  return `corr-${Date.now()}-${Math.random().toString(16).slice(2)}`;
}
