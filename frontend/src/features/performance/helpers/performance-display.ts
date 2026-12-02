const amount = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 3 });
const percent = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 2 });
const factor = new Intl.NumberFormat('es-CO', { minimumFractionDigits: 2, maximumFractionDigits: 4 });
const pesos = new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', minimumFractionDigits: 0, maximumFractionDigits: 2 });
const date = new Intl.DateTimeFormat('es-CO', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' });

export function performanceAmount(value: string | null, unit = 'gal'): string {
  if (value === null) return '—';
  return unit === 'COP' ? pesos.format(Number(value)) : amount.format(Number(value)) + ' gal';
}

export function performancePercent(value: string | null): string {
  return value === null ? '—' : percent.format(Number(value)) + ' %';
}

export function performanceFactor(value: string | null): string {
  if (value === null) return '—';
  const number = Number(value);
  return number > 0 && number < .0001 ? '< 0,0001 ×' : factor.format(number) + ' ×';
}

export function performanceDate(value: string): string {
  return date.format(new Date(value + 'T00:00:00Z'));
}

export function vendorName(recorded: string | undefined, canonical?: string): string {
  const uuid = /^[\da-f]{8}(?:-[\da-f]{4}){3}-[\da-f]{12}$/i;
  return [recorded?.trim(), canonical?.trim()].find(name => name && !uuid.test(name)) || 'Vendedor sin nombre registrado';
}

export function factorOrigin(source: string | null): string {
  if (!source) return 'Sin factor disponible';
  if (source.startsWith('CALCULATED_FROM_QUERIED_WINDOW_HISTORY')) {
    return source.endsWith('PARTIAL_HISTORY') ? 'Estimado con cobertura parcial' : 'Estimado con ventas confirmadas';
  }
  return 'Factor configurado';
}

export function coverageLabel(status: string): string {
  return ({
    PROCESSED: 'Procesadas', PROCESSED_EMPTY: 'Procesadas sin ventas', PENDING: 'Pendientes de procesamiento',
    ABSENT: 'Sin jornada registrada', FUTURE: 'Fechas futuras', ABSENT_JOURNAL: 'Sin jornada registrada',
    OPEN_JOURNAL: 'Jornadas abiertas', ABSENT_SYNC: 'Sin sincronizar', PENDING_SYNC: 'Sincronización pendiente',
    INVALID_SYNC: 'Sincronización por revisar'
  } as Record<string, string>)[status] ?? 'Estado por confirmar';
}

export function coverageSummary(days: ReadonlyArray<{ date: string; status: string }>) {
  const byStatus = new Map<string, { count: number; ranges: { from: string; to: string }[] }>();
  for (const day of [...days].sort((a, b) => a.date.localeCompare(b.date))) {
    const group = byStatus.get(day.status) ?? { count: 0, ranges: [] };
    const last = group.ranges.at(-1);
    if (last && Date.parse(day.date) - Date.parse(last.to) === 86_400_000) last.to = day.date;
    else group.ranges.push({ from: day.date, to: day.date });
    group.count++;
    byStatus.set(day.status, group);
  }
  return [...byStatus].map(([status, group]) => ({ status, label: coverageLabel(status), ...group }));
}
