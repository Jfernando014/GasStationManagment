const gallons = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 3 });
const pesos = new Intl.NumberFormat('es-CO', {
  style: 'currency', currency: 'COP', maximumFractionDigits: 2, minimumFractionDigits: 0
});
const percentages = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });
const dates = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'short', timeZone: 'UTC' });

export function goalAmount(amount: string | null, unit = 'GALLONS'): string {
  if (amount === null) return '—';
  return unit === 'COP' ? pesos.format(Number(amount)) : gallons.format(Number(amount)) + ' gal';
}

export function goalPercent(value: string | null): string {
  return value === null ? '—' : percentages.format(Number(value)) + ' %';
}

export function goalDate(date: string): string {
  return dates.format(new Date(date + 'T00:00:00Z'));
}

export function nextGoalDate(date: string): string {
  const result = new Date(date + 'T00:00:00Z');
  result.setUTCDate(result.getUTCDate() + 1);
  return result.toISOString().slice(0, 10);
}
