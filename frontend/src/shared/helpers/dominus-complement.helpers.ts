import { validDate } from './sales-statistics.helpers';
import { ApiError } from '../models/api-error.model';

export interface DominusValue { detail: string; intermediateAmount: string; amount: string }
export interface DominusRow { concept: string; values: DominusValue }
export interface DominusSection { values: Record<string, DominusValue>; amounts: Record<string, string>; rows: DominusRow[] }
export interface DominusDraft {
  header: { reportDate: string; stationCode: string; stationName: string; administrator: string };
  sections: Record<string, DominusSection>;
}
export const DOMINUS_SECTIONS = [
  { key: 'lubricantSales', label: 'Lubricantes y mercancía', values: [['oils', 'Aceites'], ['additivesWaterLiquids', 'Aditivos, agua y líquidos'], ['miscellaneousGoods', 'Mercancía varia']], amounts: [['total', 'Total lubricantes y mercancía']], rows: 'additionalRows' },
  { key: 'creditSales', label: 'Ventas a crédito', values: [['sotracauca', 'Sotracauca'], ['puntosColombia', 'Puntos Colombia']], amounts: [['total', 'Total créditos']], rows: 'additionalRows' },
  { key: 'expenses', label: 'Gastos', values: [], amounts: [['total', 'Total gastos']], rows: 'rows' },
  { key: 'deposits', label: 'Consignaciones', values: [['credibanco', 'Credibanco'], ['bancolombiaPrimax', 'Bancolombia Primax'], ['qr', 'QR']], amounts: [['total', 'Total consignaciones']], rows: 'additionalRows' },
  { key: 'dailyBalance', label: 'Saldo del día', values: [], amounts: [['dailySales', 'Ventas del día'], ['expenses', 'Gastos del día'], ['credibancos', 'Credibancos'], ['credits', 'Créditos'], ['qr', 'QR del día'], ['dailyCash', 'Efectivo del día']], rows: null },
  { key: 'accumulatedCash', label: 'Efectivo acumulado', values: [], amounts: [['previousCash', 'Efectivo anterior'], ['dailyCash', 'Efectivo del día (acumulado)'], ['deposit', 'Consignación'], ['accumulatedBalance', 'Saldo acumulado']], rows: null }
] as const;

export const emptyDominusValue = (): DominusValue => ({ detail: '', intermediateAmount: '', amount: '' });
export function createDominusDraft(date: string): DominusDraft {
  return { header: { reportDate: date, stationCode: '', stationName: '', administrator: '' }, sections: Object.fromEntries(
    DOMINUS_SECTIONS.map(section => [section.key, { values: Object.fromEntries(section.values.map(([key]) => [key, emptyDominusValue()])), amounts: Object.fromEntries(section.amounts.map(([key]) => [key, ''])), rows: [] }])
  ) };
}

/** Preserve supplied scale and signed COP cents. Never calculate totals or pass money through Number. */
function money(value: string, required: boolean, label: string): string {
  const text = value.trim().replace(',', '.');
  if (!text && !required) return 'null';
  if (!/^-?\d{1,12}(?:\.\d{1,2})?$/.test(text)) throw new Error(`${label}: ingresa hasta 12 dígitos enteros y 2 decimales, sin separadores de miles.`);
  return text.replace(/^(-?)0+(?=\d)/, '$1');
}
function text(value: string, required: boolean, maximum: number, label: string): string {
  const clean = value.trim();
  if ((required && !clean) || clean.length > maximum) throw new Error(`${label}: ${required ? 'obligatorio, ' : ''}máximo ${maximum} caracteres.`);
  return JSON.stringify(clean || null);
}
function values(value: DominusValue, label: string): string {
  if (value.detail.trim() && value.intermediateAmount.trim()) throw new Error(`${label}: usa detalle o importe intermedio, no ambos.`);
  return `{"detail":${text(value.detail, false, 80, label)},"intermediateAmount":${money(value.intermediateAmount, false, label)},"amount":${money(value.amount, false, label)}}`;
}
export function serializeDominusComplement(draft: DominusDraft): string {
  const header = draft.header;
  if (!validDate(header.reportDate)) throw new Error('Selecciona una fecha de jornada válida.');
  const sections = DOMINUS_SECTIONS.map(definition => {
    const section = draft.sections[definition.key];
    const fields = definition.values.map(([key, label]) => `${JSON.stringify(key)}:${values(section.values[key], label)}`);
    fields.push(...definition.amounts.map(([key, label]) => `${JSON.stringify(key)}:${money(section.amounts[key], true, label)}`));
    if (definition.rows) {
      if (section.rows.length > 20) throw new Error('Cada sección admite hasta 20 filas adicionales.');
      fields.push(`${JSON.stringify(definition.rows)}:[${section.rows.map(row => `{"concept":${text(row.concept, false, 80, 'Concepto')},"values":${values(row.values, 'Fila adicional')}}`).join(',')}]`);
    }
    return `${JSON.stringify(definition.key)}:{${fields.join(',')}}`;
  });
  return `{"header":{"reportDate":${JSON.stringify(header.reportDate)},"stationCode":${text(header.stationCode, true, 30, 'Código de estación')},"stationName":${text(header.stationName, true, 80, 'Nombre de estación')},"administrator":${text(header.administrator, false, 80, 'Administrador')}},${sections.join(',')}}`;
}
export function validateDominusFile(file: File | null): void {
  if (!file || file.size === 0) throw new Error('Selecciona un PDF original no vacío.');
  if (file.size > 25 * 1024 * 1024) throw new Error('El PDF original supera el límite de 25 MiB.');
  if (!/\.pdf$/i.test(file.name) || file.type.toLowerCase() !== 'application/pdf') throw new Error('Selecciona un archivo .pdf de tipo application/pdf.');
}
export function dominusError(error: unknown): string {
  if (!(error instanceof ApiError)) return error instanceof Error ? error.message : 'No se pudo generar el PDF.';
  switch (error.status) {
    case 0: return 'No se pudo conectar con el servidor. Intenta de nuevo.';
    case 400: return 'Revisa los datos y el PDF original: debe ser válido, contener páginas y no estar cifrado.';
    case 401: return 'Tu sesión expiró. Inicia sesión de nuevo.';
    case 403: return 'Se requiere una sesión de administrador para generar el PDF Dominus.';
    case 413: return 'El documento o la solicitud superan el tamaño permitido (25 MiB por PDF).';
    case 415: return 'El servidor requiere un PDF original y datos del complemento en el formato admitido.';
    case 422: return 'El complemento no cabe en una página o contiene caracteres no admitidos. Reduce filas o textos y vuelve a intentar.';
    default: return 'No se pudo generar el PDF. Conserva el original e intenta de nuevo.';
  }
}
