import { defineConfig, devices } from '@playwright/test';

/** Browser checks run locally only (TASK-012 Q3): `npm run e2e`. The API is mocked per test. */
export default defineConfig({
  testDir: './e2e',
  forbidOnly: true,
  reporter: 'list',
  use: { baseURL: 'http://127.0.0.1:4173', locale: 'vi-VN' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: {
    command: 'npm run build && npx vite preview --host 127.0.0.1 --port 4173 --strictPort',
    url: 'http://127.0.0.1:4173',
    reuseExistingServer: true,
    timeout: 120_000,
  },
});
