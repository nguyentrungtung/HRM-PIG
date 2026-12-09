import createClient, { type Middleware } from 'openapi-fetch';
import type { paths } from './schema';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);
const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';

function readCookie(cookies: string, name: string): string | undefined {
  for (const part of cookies.split(';')) {
    const [key, ...rest] = part.trim().split('=');
    if (key === name) {
      return decodeURIComponent(rest.join('='));
    }
  }
  return undefined;
}

/** Copies the CSRF cookie into the request header for state-changing requests (ADR-0013). */
export function withCsrf(request: Request, cookies: string): Request {
  if (SAFE_METHODS.has(request.method)) {
    return request;
  }
  const token = readCookie(cookies, CSRF_COOKIE);
  if (token) {
    request.headers.set(CSRF_HEADER, token);
  }
  return request;
}

const csrfMiddleware: Middleware = {
  onRequest({ request }) {
    return withCsrf(request, document.cookie);
  },
};

/** Typed client generated from docs/api/openapi.yaml; sends the session cookie on every call. */
export const api = createClient<paths>({
  baseUrl: `${window.location.origin}/api/v1`,
  credentials: 'include',
  // Resolve fetch per call (not at import), so test interceptors and polyfills installed later apply.
  fetch: (request: Request) => globalThis.fetch(request),
});
api.use(csrfMiddleware);

/** Makes sure the XSRF-TOKEN cookie exists before a state-changing call (ADR-0013). */
export async function ensureCsrf(): Promise<void> {
  if (readCookie(document.cookie, CSRF_COOKIE) === undefined) {
    await api.GET('/auth/csrf');
  }
}

/** A failed API call carrying the backend problem (`code`, extra properties such as `employeeCount`). */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
    readonly properties: Readonly<Record<string, unknown>> = {},
  ) {
    super(code ?? `HTTP_${String(status)}`);
  }
}
