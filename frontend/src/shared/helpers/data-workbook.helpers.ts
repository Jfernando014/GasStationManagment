import { FullSellerPerformanceResponse, SellerPerformanceResponse } from '../models/dtos/seller-performance.dto';

export interface DataSheet { name: string; columns: string[]; rows: (string | number | null)[][] }

/** Technical data export: text cells retain exact decimals and never execute spreadsheet formulas. */
export async function dataWorkbook(sheets: DataSheet[]): Promise<Blob> {
  const module = await import('exceljs');
  const excel = module.default ?? module;
  const book = new excel.Workbook();
  book.creator = 'GasStationManagment';
  for (const source of sheets) {
    const sheet = book.addWorksheet(source.name);
    sheet.addRow(source.columns);
    sheet.getRow(1).font = { bold: true };
    for (const row of source.rows) sheet.addRow(row.map(value => value === null ? null : String(value)));
    sheet.views = [{ state: 'frozen', ySplit: 1 }];
    sheet.columns.forEach(column => { column.width = 26; });
    sheet.autoFilter = { from: { row: 1, column: 1 }, to: { row: Math.max(1, source.rows.length + 1), column: source.columns.length } };
  }
  const buffer = await book.xlsx.writeBuffer();
  return new Blob([new Uint8Array(buffer)], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' });
}

export function performanceSheets(report: SellerPerformanceResponse, search = '', filters: Record<string, string> = {}): DataSheet[] {
  const compliance = report.compliance;
  const normalize = (value: string) => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toLocaleLowerCase('es-CO');
  const sheets: DataSheet[] = [
    { name: 'Consulta', columns: ['Campo', 'Valor'], rows: Object.entries({ fuente: report.source, desde: compliance.window.from, hasta: compliance.window.to,
      observableHasta: report.asOf ?? null, medida: compliance.measure, unidad: report.unit, redondeo: report.roundingMode, escala: report.outputScale,
      disponibilidad: compliance.availability, motivo: compliance.reason, búsqueda: search, ...filters,
      precisión: 'Valores decimales exportados como texto exacto; vacío significa no disponible, nunca cero.', alcance: 'Cobertura de toda la consulta; tablas según filtros indicados. Sin ranking combinado ni prorrateos.' }) },
    { name: 'Cobertura', columns: ['Fecha', 'Estado'], rows: compliance.coverage.map(day => [day.date, day.status]) },
    { name: 'Cumplimiento', columns: ['ID vendedor', 'Nombre registrado', 'Ventas', 'Meta', 'Porcentaje', 'Numerador', 'Denominador', 'Disponibilidad', 'Motivo', 'Fuente meta'],
      rows: compliance.sellers.filter(row => normalize(`${row.recordedName} ${row.workerId}`).includes(normalize(search))).map(row => [row.workerId, row.recordedName, row.sales, row.target, row.percent,
        row.ratio?.numerator ?? null, row.ratio?.denominator ?? null, row.availability, row.reason, row.targetSource]) }
  ];
  return sheets;
}

export function scenarioSheets(report: FullSellerPerformanceResponse, comparison: FullSellerPerformanceResponse['comparison']['sellers'], normalization: FullSellerPerformanceResponse['normalization']['sellers']): DataSheet[] {
  const columns = ['ID vendedor', 'Nombre registrado', 'Día semana', 'Franja', 'Tipo día', 'Código turno', 'Rol efectivo', 'Ventas', 'Observaciones', 'Disponibilidad', 'Motivo'];
  const base = (row: typeof comparison[number] | typeof normalization[number]) => [row.workerId, row.recordedName, row.scenario.weekday, row.scenario.period, row.scenario.dayType,
    row.scenario.workedCode, row.scenario.effectiveRole, row.sales, row.observations, row.availability, row.reason];
  return [
    { name: 'Comparación', columns: [...columns, 'Promedio vendedor', 'Ventas estación', 'Observaciones estación', 'Promedio estación', 'Índice relativo %', 'Numerador', 'Denominador'], rows: comparison.map(row => [...base(row), row.sellerAverage, row.stationSales, row.stationObservations, row.stationAverage, row.relativePercent, row.relativeAverage?.numerator ?? null, row.relativeAverage?.denominator ?? null]) },
    { name: 'Normalización', columns: [...columns, 'Factor', 'Ventas normalizadas', 'Fuente factor'], rows: normalization.map(row => [...base(row), row.multiplier, row.normalizedSales, row.multiplierSource]) },
    { name: 'Fuentes escenarios', columns: ['Reporte', 'Disponibilidad', 'Motivo', 'Definición base'], rows: [['Comparación', report.comparison.availability, report.comparison.reason, report.comparison.baselineDefinition], ['Normalización', report.normalization.availability, report.normalization.reason, null]] }
  ];
}
