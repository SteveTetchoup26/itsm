import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests (technical specification §16): few, but on the real application, from the
 * browser to Oracle through Keycloak. The same tests run against the development servers and
 * against the images of the pipeline (deploy/compose/compose.e2e.yml): both answer on port 4200.
 */
export default defineConfig({
  testDir: './tests',
  // A test.only left behind would silently skip the others in the pipeline.
  forbidOnly: !!process.env['CI'],
  // One retry in the pipeline; a test that passes only on retry is reported as flaky, to be fixed.
  retries: process.env['CI'] ? 1 : 0,
  reporter: process.env['CI']
    ? [['github'], ['html', { open: 'never' }]]
    : [['list'], ['html', { open: 'never' }]],
  timeout: 60_000,
  expect: { timeout: 10_000 },
  use: {
    baseURL: process.env['E2E_BASE_URL'] ?? 'http://localhost:4200',
    locale: 'fr-FR',
    timezoneId: 'Europe/Paris',
    // What happened, step by step, when a test fails: open it with "npx playwright show-trace".
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
