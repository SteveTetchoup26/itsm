import AxeBuilder from '@axe-core/playwright';
import { expect, type Page } from '@playwright/test';

/** Test users of the realm (deploy/compose/keycloak/realm/nordal-realm.json). */
export type TestUser = 'sophie' | 'karim' | 'julie' | 'marc';

/** Signs in on the Keycloak page: the application never sees the password (ADR-007). */
export async function signIn(page: Page, username: TestUser): Promise<void> {
  const password = process.env['ITSM_TEST_USER_PASSWORD'];
  if (!password) {
    throw new Error(
      'ITSM_TEST_USER_PASSWORD is not set: run "set -a; source ../deploy/compose/.env; set +a" first',
    );
  }
  // Field identifiers of the Keycloak login theme.
  await page.locator('#username').fill(username);
  await page.locator('#password').fill(password);
  await page.locator('#kc-login').click();
}

/** WCAG 2.1 A and AA rules that axe-core can check automatically (§20 of the specification). */
export async function expectNoAccessibilityViolations(page: Page): Promise<void> {
  const results = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  const violations = results.violations.map(
    (violation) =>
      `${violation.id}: ${violation.nodes.map((node) => node.target.join(' ')).join(', ')}`,
  );
  expect(violations, 'accessibility violations').toEqual([]);
}
