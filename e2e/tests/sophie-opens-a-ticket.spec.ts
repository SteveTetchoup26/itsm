import { expect, test } from '@playwright/test';
import { expectNoAccessibilityViolations, signIn } from './support';

/**
 * Demonstration of increment I1 (§21): "Sophie se connecte et crée un ticket". The answers are
 * those of the US-01 scenario of the functional specification: "Poste de travail", one person
 * affected, blocked, so a NEW ticket with priority P3.
 */
test('Sophie se connecte, crée un incident et le retrouve dans ses tickets', async ({ page }) => {
  // Data created by the test itself (§16): a title found nowhere else.
  const title = `Écran noir au démarrage (e2e ${Date.now()})`;

  await test.step('connexion par Keycloak', async () => {
    await page.goto('/');
    await signIn(page, 'sophie');
    await expect(page.getByRole('heading', { name: 'Bonjour Sophie Martin' })).toBeVisible();
    await expectNoAccessibilityViolations(page);
  });

  await test.step('création du ticket', async () => {
    await page.getByRole('main').getByRole('link', { name: 'Créer un ticket' }).click();
    await expect(page.getByRole('heading', { name: 'Créer un ticket' })).toBeVisible();

    await page.getByRole('radio', { name: /Quelque chose ne fonctionne pas/ }).check();
    await page.getByRole('combobox', { name: 'Catégorie' }).click();
    await page.getByRole('option', { name: 'Matériel' }).click();
    await page.getByRole('combobox', { name: 'Précisez' }).click();
    await page.getByRole('option', { name: 'Poste de travail', exact: true }).click();
    await expect(page.getByText("traité par l'équipe « Poste de travail »")).toBeVisible();

    await page.getByLabel('Titre').fill(title);
    await page.getByLabel('Description').fill("L'écran reste noir après le logo du fabricant.");
    await page.getByRole('radio', { name: 'Moi seul' }).check();
    await page.getByRole('radio', { name: 'Non, je suis bloqué' }).check();
    await expect(page.getByRole('status')).toContainText('P3 Moyenne');
    await expectNoAccessibilityViolations(page);

    await page.getByRole('button', { name: 'Créer le ticket' }).click();
  });

  let reference = '';
  await test.step('détail du ticket créé', async () => {
    await expect(page).toHaveURL(/\/tickets\/INC-\d{4}-\d{6}$/);
    reference = page.url().split('/').pop()!;
    const main = page.getByRole('main');
    await expect(main.getByRole('heading', { level: 1 })).toHaveText(title);
    await expect(main).toContainText(reference);
    // Computed by the backend from the two answers (RG-01), not taken from the form.
    await expect(main).toContainText('Nouveau');
    await expect(main).toContainText('P3 Moyenne');
    await expect(main).toContainText('Matériel › Poste de travail');
    await expect(main.getByRole('listitem').filter({ hasText: 'Ticket créé' })).toContainText(
      'Statut Nouveau, priorité P3 Moyenne',
    );
    await expectNoAccessibilityViolations(page);
  });

  await test.step('le ticket figure dans « Mes tickets »', async () => {
    await page
      .getByRole('navigation', { name: 'Navigation principale' })
      .getByRole('link', {
        name: 'Mes tickets',
      })
      .click();
    const row = page.getByRole('row').filter({ hasText: title });
    await expect(row).toContainText(reference);
    await expect(row).toContainText('P3 Moyenne');
    await expect(row).toContainText('Nouveau');
    await expectNoAccessibilityViolations(page);
  });

  await test.step('déconnexion, aussi chez Keycloak', async () => {
    await page.getByRole('button', { name: 'Se déconnecter' }).click();
    await expect(page.locator('#username')).toBeVisible();
    // Without a Keycloak session, a protected page asks for the password again.
    await page.goto('/tickets');
    await expect(page.locator('#username')).toBeVisible();
  });
});
