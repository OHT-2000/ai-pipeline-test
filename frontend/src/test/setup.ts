import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { afterAll, afterEach, beforeAll } from 'vitest';
import { server } from './server';

/**
 * jsdom has a location but Node's fetch does not resolve relative URLs. Browser code relies on
 * relative paths, so the test environment resolves them against the jsdom origin. No production
 * behaviour is stubbed: MSW still intercepts every request.
 */
const nodeFetch = globalThis.fetch.bind(globalThis);
globalThis.fetch = ((input: RequestInfo | URL, init?: RequestInit) => {
  if (typeof input === 'string' && input.startsWith('/')) {
    return nodeFetch(new URL(input, window.location.origin), init);
  }
  return nodeFetch(input, init);
}) as typeof fetch;

beforeAll(() => server.listen({ onUnhandledRequest: 'error' }));
afterEach(() => {
  cleanup();
  server.resetHandlers();
});
afterAll(() => server.close());
