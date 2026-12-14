import type { RouteObject } from 'react-router';
import { describe, expect, it } from 'vitest';
import spec from '../../../../docs/api/openapi.yaml?raw';
import { routes } from '../router';

/**
 * Page-only words a URL may use besides the API resources (frontend.md "URLs", TASK-056): `new` / `edit` for a create /
 * separate edit form, `labels` for a print sheet (TASK-060). The test guards the language and form of each segment; whether a page uses the right resource
 * word for what it shows is checked in review.
 */
const UI_WORDS = [
  'login',
  'activate',
  'me',
  'my-attendance',
  'my-assets',
  'new',
  'edit',
  'labels',
  'system-status',
];
const KEBAB = /^[a-z0-9]+(-[a-z0-9]+)*$/;

/** Every fixed segment of the API paths in the contract: `/companies/{companyId}/units` → companies, units. */
function apiResources(yaml: string): Set<string> {
  const words = new Set<string>();
  for (const [, path = ''] of yaml.matchAll(/^ {2}(\/\S*):\s*$/gm)) {
    for (const segment of path.split('/')) {
      if (segment !== '' && !segment.startsWith('{')) words.add(segment);
    }
  }
  return words;
}

/** Fixed segments of a route path that are not English REST words (params and `*` are skipped). */
function badSegments(path: string, allowed: ReadonlySet<string>): string[] {
  return path
    .split('/')
    .filter((segment) => segment !== '' && segment !== '*' && !segment.startsWith(':'))
    .filter((segment) => !KEBAB.test(segment) || !allowed.has(segment));
}

function routePaths(list: readonly RouteObject[]): string[] {
  return list.flatMap((route) => [
    ...(route.path === undefined ? [] : [route.path]),
    ...routePaths(route.children ?? []),
  ]);
}

const allowed = new Set([...apiResources(spec), ...UI_WORDS]);

describe('page URLs', () => {
  it('reads the API resources from the contract', () => {
    expect([...allowed]).toEqual(
      expect.arrayContaining(['employees', 'companies', 'units', 'roles', 'accounts', 'auth']),
    );
  });

  it('every route segment is an English REST resource', () => {
    const wrong = routePaths(routes).flatMap((path) =>
      badSegments(path, allowed).map((segment) => `${path} → ${segment}`),
    );

    expect(wrong).toEqual([]);
  });

  it('refuses Vietnamese or non-kebab segments', () => {
    expect(badSegments('/nhan-su/moi', allowed)).toEqual(['nhan-su', 'moi']);
    expect(badSegments('/Employees', allowed)).toEqual(['Employees']);
    expect(badSegments('/employee_list', allowed)).toEqual(['employee_list']);
    expect(badSegments('/employees/:id/*', allowed)).toEqual([]);
  });
});
