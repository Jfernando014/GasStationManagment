import { APIRequestContext, expect } from '@playwright/test';
import { API_BASE_URL } from './e2e-session.helper';

interface Journal {
  id: number;
  date: string;
  status: string;
  steps: { stepNumber: number; status: string; observations: string | null }[];
}

interface AssignedVendor {
  document: string;
  name: string;
  shiftName: string;
  pumpNumber: number;
}

/** Real API preparation, including the roster absent from the clean CI seed outside August. */
export async function prepareJournalForClosing(request: APIRequestContext, token: string) {
  const headers = { Authorization: `Bearer ${token}` };
  async function api<T>(method: 'GET' | 'POST' | 'PUT', path: string, data?: unknown): Promise<T> {
    const response = await request.fetch(`${API_BASE_URL}${path}`, { method, headers, data });
    const body = await response.text();
    expect(response.status(), `${method} ${path}: ${body}`).toBe(200);
    return JSON.parse(body) as T;
  }

  // Schedule writes require today or later. Tomorrow in Bogota also avoids today's live roster.
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Bogota' }).format(new Date());
  const candidate = new Date(`${today}T12:00:00Z`);
  const unavailable = new Set<string>();
  let loadedMonth = '';
  let date = '';
  // Cross month boundaries too: a successful first attempt may close the month's last day.
  for (let offset = 0; offset < 31; offset++) {
    candidate.setUTCDate(candidate.getUTCDate() + 1);
    const iso = candidate.toISOString().slice(0, 10);
    const month = iso.slice(0, 7);
    if (loadedMonth !== month) {
      const history = await api<{ days: { date: string; state: string }[] }>(
        'GET', `/api/v1/journals/history?yearMonth=${month}`
      );
      history.days.filter(d => d.state === 'CLOSED' || d.state === 'MIGRATED')
        .forEach(d => unavailable.add(d.date));
      loadedMonth = month;
    }
    if (!unavailable.has(iso)) {
      date = iso;
      break;
    }
  }
  expect(date, 'No available test journal in the next 31 days').not.toBe('');
  const journal = await api<Journal>('POST', `/api/v1/journals/open?date=${date}`);
  expect(journal.status).toBe('OPEN');
  const completed = (step: number) => journal.steps.some(s => s.stepNumber === step && s.status === 'COMPLETED');

  let staff = await api<AssignedVendor[]>('GET', `/api/v1/sales/vendor-closes/assigned-staff?date=${date}`);
  if (staff.length === 0) {
    const workers = await api<{ id: string; roleName: string }[]>('GET', '/api/workers?active=true');
    const worker = workers.find(w => w.roleName === 'TITULAR');
    expect(worker, 'Clean CI seed must provide an active titular worker').toBeDefined();
    await api('PUT', '/api/shifts/schedule/assignments', {
      workerId: worker!.id, date, shiftCode: 'DIA', note: 'E2E journal closing fixture'
    });
    staff = await api<AssignedVendor[]>('GET', `/api/v1/sales/vendor-closes/assigned-staff?date=${date}`);
  }
  expect(staff.length, 'The closing fixture requires assigned vendors').toBeGreaterThan(0);

  if (!completed(1)) {
    await api('POST', `/api/shifts/day-staff/${date}/confirmation`, { novelties: [] });
  }
  if (!completed(2)) {
    await api('POST', `/api/v1/sales/vendor-closes?date=${date}`, {
      journalDate: date,
      closes: staff.map(row => ({
        vendorDocument: row.document, vendorName: row.name,
        shiftName: row.shiftName, pumpNumber: row.pumpNumber,
        cash: 100, dominusTirilla: 100, gallonsMotor: 12.345,
        ga: 0, credibanco: 0, qr: 0, redemptions: 0,
        gallonsDiesel: 0, gallonsExtra: 0, gallonsMaxpro: 0,
        basketDominusAmount: 0, products: []
      }))
    });
  }
  for (const step of [2, 3]) {
    if (!completed(step)) {
      const result = await api<{ status: string }>('POST', `/api/v1/journals/${journal.id}/steps/${step}/complete`);
      expect(result.status).toBe('COMPLETED');
    }
  }
  if (!completed(4)) {
    const cash = await api<{ table: { planillaCashBalance: number | null } }>('GET', `/api/v1/sales/cash-balance/${date}`);
    expect(typeof cash.table.planillaCashBalance, 'Seed must supply the initial cash balance').toBe('number');
    await api('PUT', `/api/v1/sales/cash-balance/${date}/dominus`, {
      accumulatedBalance: cash.table.planillaCashBalance
    });
  }
  for (const step of [4, 5]) {
    if (!completed(step)) {
      const result = await api<{ status: string }>('POST', `/api/v1/journals/${journal.id}/steps/${step}/complete`);
      expect(result.status).toBe('COMPLETED');
    }
  }
  const prepared = await api<Journal>('POST', `/api/v1/journals/open?date=${date}`);
  expect(prepared.steps.filter(s => s.stepNumber <= 5 && s.status === 'COMPLETED')).toHaveLength(5);
  return prepared;
}
