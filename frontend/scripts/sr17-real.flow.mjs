// Opt-in acceptance against the owned disposable backend supplied by the Java integration test.
import assert from 'node:assert/strict';
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import ExcelJS from 'exceljs';

export async function runSr17Flow({ c, evaluate, wait, capture, viewport, requests, frontend, output, violations, errors, download }) {
  const outcomes = [];
  const text = (selector = 'body') => evaluate(`document.querySelector(${JSON.stringify(selector)})?.innerText ?? ''`);
  const set = async (selector, value, event = 'input') => {
    await wait(`document.querySelector(${JSON.stringify(selector)}) !== null`);
    if (await evaluate(`document.querySelector(${JSON.stringify(selector)}).getAttribute('role') === 'combobox'`)) {
      await evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
      const month = /^\d{4}-\d{2}$/.test(value) ? new Intl.DateTimeFormat('es-CO', { month: 'long' }).format(new Date(value + '-01T12:00:00Z')) : null;
      await wait(`(()=>{const trigger=document.querySelector(${JSON.stringify(selector)}),menu=document.getElementById(trigger.getAttribute('aria-controls'));const option=[...menu.querySelectorAll('[role=option]')].find(el=>el.textContent.trim()===${JSON.stringify(value)} || (${JSON.stringify(month)} && el.textContent.toLowerCase().includes(${JSON.stringify(month)}) && el.textContent.includes(${JSON.stringify(String(value).slice(0,4))})));if(!option)return false;option.click();return true;})()`);
      return;
    }
    await evaluate(`(()=>{const el=document.querySelector(${JSON.stringify(selector)}),value=${JSON.stringify(String(value))};el.value=el.tagName==='SELECT'?([...el.options].find(option=>option.value===value||option.value.endsWith(': '+value))?.value??value):value;el.dispatchEvent(new Event(${JSON.stringify(event)},{bubbles:true}));})()`);
  };
  const click = async (label, root = 'body') => {
    const expression = `(()=>{const el=[...document.querySelector(${JSON.stringify(root)}).querySelectorAll('button,[role=tab]')].find(el=>el.getClientRects().length && !el.disabled && el.textContent.trim().includes(${JSON.stringify(label)}));if(!el)return false;el.click();return true;})()`;
    await wait(expression);
  };
  const open = selector => evaluate(`document.querySelector(${JSON.stringify(selector)}).open=true`);
  const saveTarget = async label => {
    await evaluate(`document.querySelector('app-target-registration').dataset.sr17Saving='yes'`);
    await click(label, 'app-target-registration');
    await wait(`(()=>{const el=document.querySelector('app-target-registration');return !!el && el.dataset.sr17Saving!=='yes';})()`);
  };
  const check = selector => evaluate(`(()=>{const el=document.querySelector(${JSON.stringify(selector)});if(!el.checked)el.click();})()`);
  const visit = async (path, selector) => { await c('Page.navigate', { url: frontend + path }); await wait(`document.querySelector(${JSON.stringify(selector)}) !== null`); };
  const workbook = async suffix => {
    const bytes = await readFile(await download(suffix)); assert.equal(bytes.toString('ascii', 0, 2), 'PK');
    const book = new ExcelJS.Workbook(); await book.xlsx.load(bytes); return book;
  };
  const responsive = async name => {
    await viewport(390, 844); await capture(name);
    assert.ok(await evaluate('document.documentElement.scrollWidth <= innerWidth + 2'), name + ': page must not overflow horizontally');
    await viewport(1440, 1000);
  };

  await visit('/resultados/estadisticas', 'app-shift-averages');
  await set('app-shift-averages input[type=date]', '2026-08-01');
  await evaluate(`(()=>{const inputs=document.querySelectorAll('app-shift-averages input[type=date]');inputs[1].value='2026-08-28';inputs[1].dispatchEvent(new Event('input',{bubbles:true}));})()`);
  await click('CONSULTAR', 'app-shift-averages');
  await wait(`document.querySelector('app-statistics-page').innerText.includes('564,99')`);
  assert.ok(requests.some(row => row.path.includes('/sales/averages?') && row.status === 200));
  await click('Ver gráficas'); await wait(`document.querySelector('dialog app-statistics-chart') !== null`); await capture('statistics-trends');
  await click('Descargar Gráfica'); assert.equal((await readFile(await download('.png'))).readUInt32BE(0), 0x89504e47);
  await click('Volver al reporte');
  await evaluate(`document.querySelector('#statistics-tab-escenarios').click()`);
  await evaluate(`(()=>{const selects=document.querySelectorAll('app-statistics-scenarios select');for(const index of [0,2]){selects[index].value='MONDAY';selects[index].dispatchEvent(new Event('change',{bubbles:true}));}})()`);
  await click('COMPARAR', 'app-statistics-scenarios');
  await wait(`document.querySelector('app-statistics-scenarios').innerText.includes('573,74')`);
  await evaluate(`document.querySelector('#statistics-tab-canastas').click()`); await capture('statistics-incomplete-products');
  await evaluate(`document.querySelector('#statistics-tab-competencia').click()`); await wait(`document.querySelector('app-competition-statistics table') !== null`);
  await click('Ver gráficas'); await wait(`document.querySelector('dialog app-statistics-chart') !== null`); await capture('statistics-price-history'); await click('Volver al reporte');
  await click('Exportar balance'); await wait(`document.querySelector('app-statistics-balance') !== null`);
  await set('app-statistics-balance select', '2026-08', 'change');
  await click('DESCARGAR BALANCE OPERATIVO', 'app-statistics-balance'); assert.equal((await readFile(await download('.pptx'))).toString('ascii', 0, 2), 'PK');
  await evaluate(`document.querySelector('dialog button[aria-label]')?.click()`);
  // Navigate instead of depending on a dialog-specific close affordance.
  await visit('/resultados/estadisticas', 'app-shift-averages'); await responsive('statistics-mobile');
  outcomes.push('Statistics: confirmed averages, server trends, equivalent scenarios, basket insufficiency, competition history, PNG and operational PPTX');

  await visit('/resultados/metas', '#goals-tab-metas'); await evaluate(`document.querySelector('#goals-tab-metas').click()`);
  await set('#goals-fiscal-year', '2027', 'change');
  await set('#goals-panel-metas > .goals-period-toolbar > label select', '8', 'change');
  await wait(`document.querySelector('app-target-registration') !== null`);
  const register = async (period, category, value, maximum = '') => {
    await open('app-target-registration details'); await set('select[name=targetPeriod]', period, 'change'); await set('select[name=targetCategory]', category, 'change');
    await set('input[name=targetValue]', value); await set('input[name=targetMaximum]', maximum); await check('input[name=targetApproval]');
    await saveTarget('REGISTRAR META');
  };
  await register('annual', 'FUEL_AGGREGATE', '100', '200');
  await open('app-target-registration details'); await set('select[name=targetPeriod]', 'annual', 'change');
  await set('input[name=targetValue]', '120'); await set('input[name=reason]', 'TEST ONLY browser revision'); await check('input[name=targetApproval]');
  await saveTarget('GUARDAR REVISIÓN');
  await open('app-target-registration details'); await set('select[name=targetPeriod]', 'annual', 'change'); await click('CONSULTAR REVISIONES', 'app-target-registration');
  await wait(`document.querySelector('app-target-registration table')?.innerText.includes('TEST ONLY browser revision')`);
  await register('monthly', 'FUEL_AGGREGATE', '100'); await register('monthly', 'BASKET', '200');
  await click('EXPORTAR METAS'); const configured = (await workbook('metas-2027.xlsx')).getWorksheet('Metas configuradas'); assert.ok(configured.rowCount >= 4);
  let annualId;
  configured.eachRow((row, index) => { if (index > 1 && row.getCell(3).value === null) { annualId = row.getCell(1).value; assert.equal(row.getCell(8).value, '1'); assert.equal(row.getCell(6).value, '120'); } });
  assert.ok(annualId);
  const conflict = await evaluate(`(async()=>{const headers={'Content-Type':'application/json',Authorization:'Bearer '+localStorage.getItem('token')};const reply=await fetch('/api/v1/sales/targets/'+${JSON.stringify(annualId)},{method:'PUT',headers,body:JSON.stringify({expectedRevision:0,value:999,maximumSale:1000,reason:'TEST ONLY stale revision'})});return reply.status;})()`);
  assert.equal(conflict, 409);

  await open('app-monthly-fuel-budgets details');
  for (const fuel of ['MOTOR', 'DIESEL', 'EXTRA', 'MAX_PRO']) {
    await set('app-monthly-fuel-budgets select[name=fuel]', fuel, 'change'); await set('app-monthly-fuel-budgets input[name=amount]', '25');
    await set('app-monthly-fuel-budgets input[name=source]', 'TEST ONLY monthly fuel budget'); await check('app-monthly-fuel-budgets input[name=approved]');
    await click('REGISTRAR', 'app-monthly-fuel-budgets'); await wait(`document.querySelector('app-monthly-fuel-budgets input[name=source]')?.value === ''`);
  }
  await wait(`document.querySelector('app-monthly-fuel-budgets').innerText.includes('Presupuestos consistentes')`);
  await set('app-monthly-fuel-budgets select[name=fuel]', 'MOTOR', 'change'); await set('app-monthly-fuel-budgets input[name=amount]', '26'); await set('app-monthly-fuel-budgets input[name=source]', 'TEST ONLY mismatch review'); await check('app-monthly-fuel-budgets input[name=approved]');
  await click('GUARDAR REVISIÓN', 'app-monthly-fuel-budgets'); await wait(`document.querySelector('app-monthly-fuel-budgets').innerText.includes('difiere del agregado')`);
  await click('CONSULTAR HISTORIAL', 'app-monthly-fuel-budgets'); await wait(`document.querySelector('app-monthly-fuel-budgets table')?.innerText.includes('TEST ONLY mismatch review')`);
  await click('EXPORTAR PRESUPUESTOS'); assert.equal((await workbook('presupuestos-2027-8.xlsx')).getWorksheet('Presupuestos').rowCount, 5);

  const profile = 'app-distribution-profile-form'; await open(profile + ' details');
  await set('input[name=profileName]', 'TEST ONLY SR17 browser profile'); await set('input[name=profileSource]', 'TEST ONLY explicit fixture approval'); await set('textarea[name=profileHourly]', Array(24).fill('1').join(';'));
  for (const day of ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']) await set('input[name=profileDay' + day + ']', '1');
  for (const [field, value] of [['profileTitular', '.7'], ['profileSupport', '.3'], ['profileReferenceTitular', '.5'], ['profileReferenceSupport', '.5']]) await set('input[name=' + field + ']', '0' + value);
  await set('input[name=profileCodes]', '6-9am'); await check('input[name=profileApproval]'); await click('REGISTRAR PERFIL', profile);
  await wait(`document.querySelector('select[name=profile]')?.innerText.includes('TEST ONLY SR17 browser profile')`);
  const profileId = await evaluate(`[...document.querySelector('select[name=profile]').options].find(row=>row.text.includes('TEST ONLY SR17')).value`);
  await set('select[name=profile]', profileId, 'change'); await click('CONSULTAR PROYECCIÓN', 'app-scheduled-distribution');
  await wait(`document.querySelector('app-scheduled-distribution').innerText.includes('Proyección completa')`);
  await click('REVISAR APROBACIÓN', 'app-scheduled-distribution'); await set('input[name=approvalReason]', 'TEST ONLY explicit SR17 browser approval'); await check('input[name=confirmed]');
  await click('APROBAR META INDIVIDUAL', 'app-scheduled-distribution'); await wait(`document.querySelector('app-scheduled-distribution').innerText.includes('Meta individual aprobada y persistida')`);
  const projectionPath = requests.filter(row => row.path.includes('/distribution/view')).at(-1).path; const targetId = projectionPath.match(/targets\/(\d+)/)[1];
  await click('EXPORTAR REPARTO'); const distribution = await workbook(`reparto-${targetId}-2027-08-01-2027-08-31.xlsx`); assert.equal(distribution.getWorksheet('Aprobadas').rowCount, 2);
  await capture('goals-approved-projection'); await responsive('goals-mobile');
  outcomes.push('Goals: annual/monthly create, optimistic revision/history, four fuel budgets and mismatch, stored profile, complete planned projection, explicit seller approval, XLSX');

  await visit('/resultados/rendimiento', 'app-approved-compliance'); await set('#performance-month', '2026-08', 'change');
  await wait(`document.querySelector('app-approved-compliance table')?.innerText.includes('1000') || document.querySelector('app-approved-compliance table')?.innerText.includes('1.000')`);
  await click('EXPORTAR CUMPLIMIENTO'); assert.ok((await workbook('cumplimiento-aprobado-2026-08-01-2026-08-31.xlsx')).getWorksheet('Cumplimiento').rowCount > 1);
  await set('#performance-scope-role', 'APOYO', 'change');
  await wait(`document.querySelector('app-approved-compliance').innerText.includes('Quita') || document.querySelector('app-approved-compliance').innerText.includes('Selecciona «Todos los roles»')`);
  await capture('performance-role-scope-mismatch'); await set('#performance-scope-role', '', 'change');
  await evaluate(`document.querySelector('#performance-tab-estacion').click()`); await wait(`document.querySelector('table[aria-label="Escenarios equivalentes del período"] tbody tr') !== null && document.querySelector('.performance-period')?.innerText.includes('2026-08-31')`);
  assert.ok((await text('app-performance-page')).includes('approved') || requests.some(row => row.path.includes('/statistics/seller-performance?') && row.status === 200));
  await capture('performance-equivalent-scenarios'); await evaluate(`document.querySelector('#performance-tab-ajustado').click()`); await wait(`document.querySelector('app-normalized-sales-table tbody tr') !== null`);
  await click('EXPORTAR ESCENARIOS'); const report = await workbook('rendimiento-2026-08-01-2026-08-31-GALLONS.xlsx'); assert.ok(report.getWorksheet('Normalización').rowCount > 1);
  await responsive('performance-mobile');
  await click('Consultar incentivos mensuales'); await wait(`document.querySelector('app-monthly-earned-incentives') !== null`);
  const document = await evaluate(`document.querySelector('#performance-scope-worker option:nth-child(2)').textContent.split('·').at(-1).trim()`);
  await set('input[name=incentiveMonth]', '2026-08'); await set('input[name=vendorDocument]', document); await click('CONSULTAR INCENTIVOS', 'app-monthly-earned-incentives');
  await wait(`document.querySelector('app-monthly-earned-incentives table') !== null`); await click('EXPORTAR INCENTIVOS'); assert.equal((await workbook(`incentivos-${document}-2026-08.xlsx`)).getWorksheet('Incentivos').rowCount, 3);
  await capture('performance-certified-incentive-states');
  await set('#performance-month', '2026-07', 'change'); await wait(`document.querySelector('.performance-period')?.innerText.includes('2026-07-31')`); await capture('performance-empty-period');
  outcomes.push('Performance: approved ranking, role mismatch, equivalent scenarios, normalization/provenance, incomplete/empty periods, monthly and accumulated incentive states, XLSX');

  assert.deepEqual(requests.filter(row => row.status >= 500), []); assert.deepEqual(violations, []); assert.deepEqual(errors, []);
  await writeFile(resolve(output, 'result.json'), JSON.stringify({ database: 'scrum_priority3_http', outcomes, requests, violations, errors, externalNetworkRequestsSent: 0 }, null, 2));
  console.log('PASS SR17: ' + outcomes.join(' | '));
}
