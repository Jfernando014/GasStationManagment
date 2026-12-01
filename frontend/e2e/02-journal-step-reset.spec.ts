import { expect, test } from '@playwright/test';
import { findFirstOpenDateInMonth, loginThroughUi } from './helpers/e2e-session.helper';

test.describe('Critical E2E Flow 2: Reset Open Journal Step (SR-13)', () => {
  test('saves Dominus cash balance on an open journal and resets Step 4 via confirmation dialog', async ({
    page,
    request
  }) => {
    const pageErrors: string[] = [];
    page.on('pageerror', err => pageErrors.push(err.message));

    const token = await loginThroughUi(page);

    // Dedicated open date range (25..28) never closed by Flow 1
    const openDate = await findFirstOpenDateInMonth(request, token, '2026-09', 25, 28);
    await page.goto(`/jornada/caja?date=${openDate}`);

    await expect(page.locator('.status-open')).toHaveText('Abierta');
    await expect(page.getByRole('heading', { name: 'Consolidado y saldo en caja' })).toBeVisible();

    const dominusInput = page.locator('#cb-dominus');
    const saveButton = page.getByRole('button', { name: 'Guardar saldo' });
    await expect(dominusInput).toBeEnabled();

    // 1. Save a Dominus balance and verify it persists in PostgreSQL across a full page reload
    await dominusInput.fill('25000000');
    await expect(saveButton).toBeEnabled();
    await saveButton.click();
    await expect(saveButton).toBeDisabled();

    await page.reload();
    await expect(page.locator('#cb-dominus')).toHaveValue(/25\.?000\.?000/);

    // 2. Trigger Reset -> confirm inline alertdialog -> verify cleared state
    const resetButton = page.locator('#btn-restablecer-caja');
    await expect(resetButton).toBeEnabled();
    await resetButton.click();

    const confirmDialog = page.getByRole('alertdialog', { name: 'Confirmar restablecimiento del paso 4' });
    await expect(confirmDialog).toBeVisible();
    await expect(confirmDialog).toContainText('¿Restablecer los campos de esta jornada?');
    await page.locator('#btn-confirmar-restablecer-caja').click();

    await expect(page.locator('.cb-banner--ok')).toContainText(
      'El saldo de Dominus de esta jornada fue restablecido.'
    );
    await expect(page.locator('#cb-dominus')).toHaveValue('');

    // 3. Reload once more to confirm backend deletion persisted cleanly
    await page.reload();
    await expect(page.locator('#cb-dominus')).toHaveValue('');

    expect(pageErrors, 'Unexpected uncaught browser errors').toEqual([]);
  });
});
