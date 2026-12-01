import { APIRequestContext, Page, expect } from '@playwright/test';

export const API_BASE_URL = process.env['E2E_API_URL'] ?? 'http://localhost:8080';
export const ADMIN_USERNAME = process.env['E2E_ADMIN_USERNAME'] ?? 'admin';
export const ADMIN_PASSWORD = process.env['E2E_ADMIN_PASSWORD'] ?? 'admin123';

export interface E2eAdditiveProduct {
  id: number;
  code: string;
  name: string;
}

/**
 * Signs in through the real Login UI and returns the JWT persisted in localStorage.
 */
export async function loginThroughUi(page: Page): Promise<string> {
  await page.goto('/login');
  await expect(page.locator('#login-username')).toBeVisible();
  await page.locator('#login-username').fill(ADMIN_USERNAME);
  await page.locator('#login-password').fill(ADMIN_PASSWORD);
  await page.getByRole('button', { name: 'Iniciar sesión' }).click();

  await expect(page).not.toHaveURL(/\/login$/);
  const token = await page.evaluate(() => {
    for (let i = 0; i < window.localStorage.length; i++) {
      const key = window.localStorage.key(i);
      const value = key ? window.localStorage.getItem(key) : null;
      if (value && value.split('.').length === 3 && value.startsWith('eyJ')) {
        return value;
      }
    }
    return '';
  });
  expect(token, 'Expected a valid JWT token in localStorage after UI login').not.toBe('');
  return token;
}

/**
 * Finds the first non-closed operational date inside a month so tests stay deterministic in CI
 * and safe across repeated local runs against a persistent database.
 */
export async function findFirstOpenDateInMonth(
  request: APIRequestContext,
  token: string,
  yearMonth: string,
  startDay: number,
  endDay: number
): Promise<string> {
  const response = await request.get(`${API_BASE_URL}/api/v1/journals/history?yearMonth=${yearMonth}`, {
    headers: { Authorization: `Bearer ${token}` }
  });
  expect(response.ok()).toBeTruthy();
  const body = (await response.json()) as { days?: { date: string; state?: string }[] };
  const closedDates = new Set(
    (body.days ?? []).filter(day => day.state === 'CLOSED').map(day => day.date)
  );

  for (let day = startDay; day <= endDay; day++) {
    const candidate = `${yearMonth}-${String(day).padStart(2, '0')}`;
    if (!closedDates.has(candidate)) {
      return candidate;
    }
  }
  throw new Error(`No open date available in ${yearMonth} between days ${startDay} and ${endDay}`);
}

/**
 * Ensures an active additive product exists for E2E incentive rule verification.
 */
export async function ensureAdditiveProduct(
  request: APIRequestContext,
  token: string
): Promise<E2eAdditiveProduct> {
  const targetCode = 'E2E-ADT-01';
  const targetName = 'Aditivo E2E Calibracion';

  const listResponse = await request.get(`${API_BASE_URL}/api/v1/inventory/products`, {
    headers: { Authorization: `Bearer ${token}` }
  });
  expect(listResponse.ok()).toBeTruthy();
  const products = (await listResponse.json()) as {
    id: number;
    code: string;
    name: string;
    category: string;
    active: boolean;
  }[];

  const existing = products.find(p => p.code === targetCode && p.active);
  if (existing) {
    return { id: existing.id, code: existing.code, name: existing.name };
  }

  const createResponse = await request.post(`${API_BASE_URL}/api/v1/inventory/products`, {
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json'
    },
    data: {
      code: targetCode,
      name: targetName,
      category: 'ADITIVO',
      price: 18000,
      cost: 12000,
      active: true
    }
  });
  expect(createResponse.status()).toBe(201);
  const created = (await createResponse.json()) as { id: number; code: string; name: string };
  return { id: created.id, code: created.code, name: created.name };
}

export interface NextRuleDraft {
  validFrom: string;
  valuePerUnit: number;
  formattedValue: string;
}

/**
 * Picks a future date strictly after today and a value different from the previous scheduled rule
 * so repeated runs always create a genuine rule change instead of triggering the no-op guard.
 */
export async function pickNextFutureRule(
  request: APIRequestContext,
  token: string,
  productId: number
): Promise<NextRuleDraft> {
  const historyResponse = await request.get(`${API_BASE_URL}/api/v1/incentives/rules/${productId}/history`, {
    headers: { Authorization: `Bearer ${token}` }
  });
  expect(historyResponse.ok()).toBeTruthy();
  const rules = (await historyResponse.json()) as { validFrom?: string; valuePerUnit?: number }[];
  const usedDates = new Set(rules.map(r => r.validFrom).filter((d): d is string => Boolean(d)));

  const sortedRules = [...rules]
    .filter(r => Boolean(r.validFrom))
    .sort((a, b) => (a.validFrom ?? '').localeCompare(b.validFrom ?? ''));
  const latestValue = sortedRules.length > 0 ? Number(sortedRules[sortedRules.length - 1].valuePerUnit ?? 0) : 0;
  const valuePerUnit = latestValue === 2000 ? 2500 : 2000;
  const formattedValue = valuePerUnit === 2500 ? '2.500' : '2.000';

  const base = new Date();
  base.setHours(12, 0, 0, 0);
  base.setDate(base.getDate() + 45);

  for (let offset = 0; offset < 365; offset++) {
    const candidate = new Date(base);
    candidate.setDate(base.getDate() + offset);
    const iso = candidate.toISOString().slice(0, 10);
    if (!usedDates.has(iso)) {
      return { validFrom: iso, valuePerUnit, formattedValue };
    }
  }
  throw new Error('Could not find an unused future rule date for E2E test');
}
