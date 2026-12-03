import JSZip from 'jszip';
import { buildStatisticsBalance } from './statistics-balance';
import { averagesFixture, basketFixture, observationRequest } from './statistics-test-data';

describe('Customer-facing PowerPoint', () => {
  it('exports Spanish dates, labels, availability and actual counts without internal calculation terminology', async () => {
    const averages = averagesFixture(); averages.series[0].label = 'MONDAY / DAY';
    const presentation = await buildStatisticsBalance({ month: '2026-08', sales: observationRequest, averages, basket: basketFixture('AVAILABLE') });
    const archive = await JSZip.loadAsync(await presentation.write({ outputType: 'base64' }) as string, { base64: true });
    const xml = (await Promise.all(Object.values(archive.files).filter(file => /^ppt\/slides\/slide\d+\.xml$/.test(file.name)).map(file => file.async('string')))).join('');
    expect(xml).not.toMatch(/HALF_EVEN|backend|UNAVAILABLE|AVAILABLE|MONDAY|\bDAY\b/);
    expect(xml).toContain('Lunes / Día');
    expect(xml).toContain('1 observación');
    expect(xml).toContain('Se muestran 1 de 1 vendedor.');
    expect(xml).toContain('ago');
  });
});
