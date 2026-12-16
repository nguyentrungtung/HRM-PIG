import { describe, expect, it } from 'vitest';
import lockText from '../../../package-lock.json?raw';

interface LockEntry {
  dependencies?: Record<string, string>;
  optionalDependencies?: Record<string, string>;
}

const lock = JSON.parse(lockText) as { packages: Record<string, LockEntry> };

/** Where npm would look for {@code name} when required from the package at {@code path}. */
function resolves(path: string, name: string): boolean {
  let dir = path;
  for (;;) {
    const candidate = dir ? `${dir}/node_modules/${name}` : `node_modules/${name}`;
    if (candidate in lock.packages) {
      return true;
    }
    if (!dir) {
      return false;
    }
    const cut = dir.lastIndexOf('/node_modules/');
    dir = cut < 0 ? '' : dir.slice(0, cut);
  }
}

// npm 10 (node:22-alpine image) refuses `npm ci` when a dependency of a locked package has no
// entry; npm 11 rewrites the lock without some of them (TASK-064, TASK-081).
describe('package-lock.json', () => {
  it('has an entry for every dependency of every locked package', () => {
    const missing: string[] = [];
    for (const [path, entry] of Object.entries(lock.packages)) {
      const names = Object.keys({ ...entry.dependencies, ...entry.optionalDependencies });
      for (const name of names) {
        if (!resolves(path, name)) {
          missing.push(`${path || '(root)'} → ${name}`);
        }
      }
    }
    expect(missing).toEqual([]);
  });
});
