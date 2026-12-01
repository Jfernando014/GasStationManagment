import { expect, test } from '@playwright/test';
import {
  ensureAdditiveProduct,
  loginThroughUi,
  pickNextFutureRule
} from './helpers/e2e-session.helper';

test.describe('Critical E2E Flow 3: Additive Incentive Rules and Monthly Calculation (SR-13)', () => {
  test('creates a scheduled additive incentive rule and loads monthly incentive calculations cleanly', async ({
    page,
    request
  }) => {
    const pageErrors: string[] = [];
    const serverErrors: string[] = [];
    page.on('pageerror', err => pageErrors.push(err.message));
    page.on('response', response => {
      if (response.status() >= 500) {
        serverErrors.push(`${response.status()} ${response.url()}`);
      }
    });

    const token = await loginThroughUi(page);
    const additive = await ensureAdditiveProduct(request, token);
    const nextRule = await pickNextFutureRule(request, token, additive.id);
    const reason = `Regla E2E ${nextRule.validFrom}`;

    // 1. Navigate to Incentives -> Additives tab and verify catalog renders
    await page.goto('/resultados/incentivos');
    await expect(page).toHaveURL(/\/resultados\/incentivos\/aditivos/);
    await expect(page.getByRole('heading', { name: 'Incentivos' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Incentivo por unidad vendida' })).toBeVisible();

    const additiveItem = page.locator(`li.item[data-additive-id="${additive.id}"]`);
    await expect(additiveItem).toBeVisible();

    // 2. Open "Nueva regla" side dialog, create a future rule, and verify it persists in history
    await page.getByRole('button', { name: 'Nueva regla' }).click();
    const dialog = page.locator('dialog[open]');
    await expect(dialog).toBeVisible();

    await page.locator('#rule-additive').selectOption(String(additive.id));
    await page.locator('#rule-value').fill(String(nextRule.valuePerUnit));
    await page.locator('#rule-date').fill(nextRule.validFrom);
    await page.locator('#rule-reason').fill(reason);

    const createButton = page.getByRole('button', { name: 'Crear regla' });
    await expect(createButton).toBeEnabled();
    await createButton.click();

    await expect(dialog).toHaveCount(0);

    // Expand additive row history and verify persisted rule details
    const chevron = additiveItem.locator('button.chevron');
    if ((await chevron.getAttribute('aria-expanded')) !== 'true') {
      await additiveItem.locator('.grid.row').click();
    }
    const historyRegion = page.locator(`#history-${additive.id}`);
    await expect(historyRegion).toContainText(reason);
    await expect(historyRegion).toContainText(nextRule.formattedValue);

    // 3. Switch to "Cálculo del mes" tab and verify seeded month (2026-08) loads without errors
    await page.getByRole('link', { name: /Cálculo/i }).click();
    await expect(page).toHaveURL(/\/resultados\/incentivos\/calculo/);
    await expect(page.getByRole('heading', { name: 'Cálculo del mes' })).toBeVisible();

    const monthCombobox = page.locator('#incentives-month');
    await expect(monthCombobox).toBeVisible();
    await monthCombobox.click();
    await page
      .locator('#incentives-month-listbox')
      .getByRole('option', { name: /agosto.*2026/i })
      .click();
    await expect(monthCombobox).toContainText(/agosto.*2026/i);

    await expect(page.getByText('No se pudo cargar el cálculo')).toHaveCount(0);
    await expect(
      page.locator('app-month-summary, app-empty-state').first()
    ).toBeVisible();

    expect(serverErrors, 'Unexpected 5xx responses during incentives E2E').toEqual([]);
    expect(pageErrors, 'Unexpected uncaught browser errors').toEqual([]);
  });
});
