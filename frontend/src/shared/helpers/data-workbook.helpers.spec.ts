import { dataWorkbook, performanceSheets, scenarioSheets } from './data-workbook.helpers';
import { fullPerformanceFixture } from './performance-report.test-data';
import { parsePerformanceReport } from './seller-performance-reports.helpers';

describe('Real queried data exports', () => {
  it('preserves exact decimals, unavailable cells and potentially formula-like names as text in a genuine XLSX', async () => {
    const blob = await dataWorkbook([{ name: 'Datos', columns: ['Nombre','Importe','Sin dato','Cero'], rows: [['=SUM(A1)', '999999999999999999.123456789012', null, '0']] }]);
    const buffer = await new Promise<ArrayBuffer>((resolve, reject) => { const reader = new FileReader(); reader.onload = () => resolve(reader.result as ArrayBuffer); reader.onerror = reject; reader.readAsArrayBuffer(blob); });
    const module = await import('exceljs'); const excel = module.default ?? module; const book = new excel.Workbook(); await book.xlsx.load(buffer);
    const sheet = book.getWorksheet('Datos')!;
    expect(sheet.getCell('A2').value).toBe('=SUM(A1)'); expect(sheet.getCell('A2').type).toBe(excel.ValueType.String);
    expect(sheet.getCell('B2').value).toBe('999999999999999999.123456789012'); expect(sheet.getCell('C2').value).toBeNull(); expect(sheet.getCell('D2').value).toBe('0');
  });
  it('exports the actual window, coverage, provenance and filtered scenarios without recalculating a baseline', () => {
    const query = { from: '2026-10-01', to: '2026-10-31', measure: 'FUEL_GALLONS' as const, outputScale: 2 };
    const report = parsePerformanceReport(JSON.stringify(fullPerformanceFixture(query)), query);
    const sheets = performanceSheets(report, 'no-match', { vendedor: 'explicit filter' });
    expect(sheets[0].rows).toContainEqual(['desde', '2026-10-01']); expect(sheets[0].rows).toContainEqual(['vendedor', 'explicit filter']);
    expect(sheets[1].rows).toHaveLength(report.compliance.coverage.length); expect(sheets[2].rows).toHaveLength(0);
    const scenarios = scenarioSheets(report, report.comparison.sellers, []);
    expect(scenarios[0].rows[0]).toContain(report.comparison.sellers[0].stationAverage); expect(scenarios[1].rows).toHaveLength(0);
  });
});
