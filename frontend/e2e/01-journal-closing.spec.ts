import { expect, test } from '@playwright/test';
import { findFirstOpenDateInMonth, loginThroughUi } from './helpers/e2e-session.helper';

test.describe('Critical E2E Flow 1: Login and Journal Closing (SR-13)', () => {
  test('authenticates admin, records observation, closes journal, and enforces read-only mode', async ({
    page,
    request
  }) => {
    const pageErrors: string[] = [];
    page.on('pageerror', err => pageErrors.push(err.message));

    // 1. Unauthenticated route must redirect to /login
    await page.goto('/jornada');
    await expect(page).toHaveURL(/\/login$/);

    // 2. Authenticate via the real Login screen
    const token = await loginThroughUi(page);

    // 3. Open a deterministic unclosed operational date on Step 6
    const closeDate = await findFirstOpenDateInMonth(request, token, '2026-09', 1, 20);
    await page.goto(`/jornada/cierre?date=${closeDate}`);

    await expect(page.getByRole('heading', { name: 'Jornada del día' })).toBeVisible();
    await expect(page.locator('.status-open')).toHaveText('Abierta');
    await expect(page.locator('.date')).toHaveText(closeDate);
    await expect(page.getByRole('heading', { name: 'Cierre de jornada' })).toBeVisible();

    // 4. Record an operational observation in the UI before closing
    const obsToggle = page.locator('#jr-obs-toggle-btn');
    await expect(obsToggle).toBeVisible();
    if ((await obsToggle.getAttribute('aria-expanded')) !== 'true') {
      await obsToggle.click();
    }
    const observationText = `Cierre verificado E2E (${closeDate})`;
    await page.locator('#jr-obs-textarea').fill(observationText);
    await page.locator('#jr-obs-save-btn').click();
    await expect(page.locator('.jr-obs-feedback')).toBeVisible();

    // 5. Close the journal via the confirmation modal
    await page.locator('#jr-btn-cerrar-jornada').click();
    const dialog = page.locator('#jr-p6-dialogo');
    await expect(dialog).toBeVisible();
    await page.locator('#btn-confirmar-cierre').click();

    // 6. Verify read-only state after closing (handles both inline Step 6 banner and /jornada/cerrada redirect)
    await expect(page.locator('.status-closed')).toHaveText('Cerrada');
    await expect(page.locator('.readonly-banner')).toContainText('Jornada cerrada · solo lectura.');
    await expect(page.locator('#jr-btn-cerrar-jornada')).toHaveCount(0);

    // 7. Verify closed summary view options
    if (!page.url().includes('/jornada/cerrada')) {
      await page.locator('#link-ver-pantalla-cierre').click();
    }
    await expect(page).toHaveURL(/\/jornada\/cerrada/);
    await expect(page.locator('#btn-opcion-rendimiento')).toBeVisible();
    await expect(page.locator('#btn-opcion-inventario')).toBeVisible();
    await expect(page.locator('#btn-opcion-jornada-completa')).toBeVisible();

    // 8. Navigate back to Step 2 and confirm destructive/save buttons are locked
    await page.goto(`/jornada/vendedores?date=${closeDate}`);
    await expect(page.locator('.status-closed')).toHaveText('Cerrada');
    await expect(page.locator('#btn-guardar-cierres')).toBeDisabled();
    await expect(page.locator('#btn-guardar-cierres')).toContainText('Solo lectura');
    await expect(page.locator('#btn-restablecer-cierres')).toBeDisabled();

    expect(pageErrors, 'Unexpected uncaught browser errors').toEqual([]);
  });
});
