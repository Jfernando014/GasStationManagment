import { ApiError } from '../models/api-error.model';
import { createDominusDraft, DOMINUS_SECTIONS, dominusError, serializeDominusComplement, validateDominusFile } from './dominus-complement.helpers';

export function validDominusDraft() {
  const draft = createDominusDraft('2026-10-24');
  draft.header.stationCode = 'TEST'; draft.header.stationName = 'Estación de prueba';
  for (const section of DOMINUS_SECTIONS) for (const [key] of section.amounts) draft.sections[section.key].amounts[key] = '0';
  return draft;
}
describe('Dominus explicit complement contract', () => {
  it('starts with blank amounts and no fabricated station or totals', () => {
    const draft = createDominusDraft('2026-10-24');
    expect(draft.header.stationName).toBe(''); expect(draft.sections['expenses'].amounts['total']).toBe('');
    expect(() => serializeDominusComplement(draft)).toThrow();
  });
  it('preserves signed cents, blank cells, independent totals, Unicode text and row order', () => {
    const draft = validDominusDraft();
    draft.sections['lubricantSales'].values['oils'].amount = '999999999999,99';
    draft.sections['expenses'].amounts['total'] = '-0.01';
    draft.sections['dailyBalance'].amounts['dailyCash'] = '12.30';
    draft.sections['accumulatedCash'].amounts['dailyCash'] = '45.60';
    draft.sections['expenses'].rows.push({concept:'Prueba "ñ"',values:{detail:'Documento verificado',intermediateAmount:'',amount:'-1.00'}});
    const json = serializeDominusComplement(draft), data = JSON.parse(json);
    expect(json).toContain('999999999999.99'); expect(json).toContain('"dailyCash":12.30'); expect(json).toContain('"dailyCash":45.60');
    expect(data.lubricantSales.total).toBe(0); expect(data.lubricantSales.additivesWaterLiquids.amount).toBeNull();
    expect(data.expenses.rows[0].concept).toBe('Prueba "ñ"'); expect(data.expenses.total).toBe(-0.01);
  });
  it.each(['1.001','1e2','1.000,00','1000000000000','NaN',''])('rejects invalid required money %s', value => {
    const draft=validDominusDraft();draft.sections['expenses'].amounts['total']=value;expect(()=>serializeDominusComplement(draft)).toThrow();
  });
  it('rejects ambiguous middle cells, excessive rows, missing station and invalid dates', () => {
    const draft=validDominusDraft();draft.sections['creditSales'].values['sotracauca']={detail:'text',intermediateAmount:'1',amount:''};expect(()=>serializeDominusComplement(draft)).toThrow('no ambos');
    draft.sections['creditSales'].values['sotracauca'].detail='';draft.sections['expenses'].rows=Array.from({length:21},()=>({concept:'x',values:{detail:'',intermediateAmount:'',amount:''}}));expect(()=>serializeDominusComplement(draft)).toThrow('20');
    draft.sections['expenses'].rows=[];draft.header.stationName='';expect(()=>serializeDominusComplement(draft)).toThrow('estación');
    draft.header.reportDate='2026-02-30';expect(()=>serializeDominusComplement(draft)).toThrow('fecha');
  });
  it('rejects missing, empty, incompatible and oversized files', () => {
    for (const file of [null,new File([],'x.pdf',{type:'application/pdf'}),new File(['x'],'x.txt',{type:'text/plain'}),new File([new Uint8Array(25*1024*1024+1)],'x.pdf',{type:'application/pdf'})]) expect(()=>validateDominusFile(file)).toThrow();
    expect(()=>validateDominusFile(new File(['%PDF-'],'x.PDF',{type:'application/pdf'}))).not.toThrow();
  });
  it.each([0,400,401,403,413,415,422,500])('provides an actionable error for HTTP %s', status=>expect(dominusError(new ApiError(status,{}))).not.toBe(''));
});
