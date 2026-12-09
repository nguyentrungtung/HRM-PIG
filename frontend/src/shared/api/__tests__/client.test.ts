import { describe, expect, it } from 'vitest';
import { withCsrf } from '../client';

describe('withCsrf', () => {
  it('adds csrf header to unsafe requests', () => {
    const request = new Request('http://localhost/api/v1/things', { method: 'POST' });

    const result = withCsrf(request, 'other=1; XSRF-TOKEN=abc%3D; last=2');

    expect(result.headers.get('X-XSRF-TOKEN')).toBe('abc=');
  });

  it('leaves safe requests untouched', () => {
    const request = new Request('http://localhost/api/v1/health');

    expect(withCsrf(request, 'XSRF-TOKEN=abc').headers.has('X-XSRF-TOKEN')).toBe(false);
  });

  it('sends nothing when the cookie is missing', () => {
    const request = new Request('http://localhost/api/v1/things', { method: 'DELETE' });

    expect(withCsrf(request, '').headers.has('X-XSRF-TOKEN')).toBe(false);
  });
});
