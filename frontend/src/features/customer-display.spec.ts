import { customerDate, customerDocument, customerLabel, customerSource } from './customer-display';

describe('Customer presentation without modifying original values', () => {
  it('translates labels, provisional documents and Spanish dates', () => {
    expect(customerLabel('MONDAY / DAY / NIGHT / UNAVAILABLE')).toBe('Lunes / Día / Noche / No disponible');
    expect(customerDocument('SIN-ASIGNAR-1')).toBe('Documento no registrado');
    expect(customerDocument(null)).toBe('Documento no registrado');
    expect(customerDate('2026-08-20T15:30:00Z')).toContain('ago');
    expect(customerDate('2026-08-20')).toContain('20');
    expect(customerDate('2026-08')).toBe('agosto de 2026');
  });
  it('keeps commercial provenance and hides internal coordinates only for display', () => {
    const original = 'SR-17 Excel PARAMETROS!B5:B28';
    expect(customerSource(original)).toBe('Fuente de referencia del perfil');
    expect(original).toContain('PARAMETROS!B5');
    expect(customerSource('Acta aprobada')).toBe('Acta aprobada');
  });
});
