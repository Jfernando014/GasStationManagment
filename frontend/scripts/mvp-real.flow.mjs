import assert from 'node:assert/strict';
import { copyFile, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

export async function runMvpFlow({ c, evaluate, wait, capture, viewport, requests, frontend, output, violations, errors, neutralizedAssets, download }) {
  const click = (label, scope = 'document') => evaluate(`(()=>{const button=[...${scope}.querySelectorAll('button')].find(b=>b.textContent.trim()===${JSON.stringify(label)});if(!button||button.disabled)throw Error('Missing/enabled button '+${JSON.stringify(label)});button.click()})()`);
  const fill = (selector, value, event = 'input') => evaluate(`(()=>{const input=document.querySelector(${JSON.stringify(selector)});if(!input)throw Error('Missing input '+${JSON.stringify(selector)});input.value=${JSON.stringify(String(value))};input.dispatchEvent(new Event(${JSON.stringify(event)},{bubbles:true}));})()`);
  const name = (field, value, event) => fill(`[name="${field}"]`, value, event);
  const tick = selector => evaluate(`document.querySelector(${JSON.stringify(selector)}).click()`);
  const save = async (filename, outputName) => { const file = await download(filename); assert.equal((await readFile(file)).toString('ascii', 0, 2), 'PK'); await copyFile(file, resolve(output, outputName)); };

  await c('Page.navigate', { url: frontend + '/resultados/metas' });
  await wait(`document.querySelector('#tab-metas') !== null`);
  await click('Metas');
  await wait(`document.querySelector('app-target-registration') !== null`);
  await evaluate(`(()=>{const option=document.querySelector('select option[value="10"]');option.parentElement.value='10';option.parentElement.dispatchEvent(new Event('change',{bubbles:true}));})()`);
  await wait(`document.querySelector('app-target-registration')?.textContent.includes('2026-10')`);
  for (const [category, value] of [['FUEL_AGGREGATE','600'], ['BASKET','1200']]) {
    await evaluate(`document.querySelector('app-target-registration details').open=true`);
    await name('targetCategory', category, 'change'); await name('targetValue', value); await tick('[name=targetApproval]');
    await wait(`!document.querySelector('app-target-registration button[type=submit]').disabled`);
    await click('REGISTRAR META');
    await wait(`document.querySelector('app-target-registration')?.textContent.includes('Meta registrada')`);
  }
  await name('targetPeriod', 'annual', 'change'); await name('targetValue', '2000'); await name('targetMaximum', '3000'); await tick('[name=targetApproval]');
  await click('REGISTRAR META'); await wait(`document.querySelector('app-target-registration')?.textContent.includes('Meta registrada')`);
  // A reload proves GET persistence, rather than relying on a transient POST response.
  await c('Page.reload'); await wait(`document.querySelector('#tab-metas') !== null`); await click('Metas');
  await wait(`document.querySelector('app-distribution-profile-form') !== null`);
  await evaluate(`(()=>{const option=document.querySelector('select option[value="10"]');option.parentElement.value='10';option.parentElement.dispatchEvent(new Event('change',{bubbles:true}));})()`);
  await wait(`document.querySelector('app-target-registration')?.textContent.includes('2026-10')`);
  await evaluate(`document.querySelector('app-distribution-profile-form details').open=true`);
  await name('profileName','TEST ONLY Angular profile'); await name('profileSource','TEST ONLY explicit synthetic approval; no production defaults');
  await name('profileHourly',Array(24).fill('1').join(';'));
  for (const day of ['MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY']) await name('profileDay'+day,'100');
  for (const field of ['profileTitular','profileReferenceTitular']) await name(field,'1');
  for (const field of ['profileSupport','profileReferenceSupport']) await name(field,'0');
  await tick('[name=profileApproval]'); await click('REGISTRAR PERFIL');
  await wait(`document.querySelector('select[name=distributionProfile]')?.innerText.includes('TEST ONLY Angular profile')`);
  await evaluate(`(()=>{const select=document.querySelector('select[name=distributionProfile]');select.value=[...select.options].find(o=>o.textContent.includes('TEST ONLY Angular profile')).value;select.dispatchEvent(new Event('change',{bubbles:true}));})()`);
  await click('CALCULAR REPARTO');
  await wait(`document.querySelectorAll('app-scheduled-distribution tbody tr').length === 2`);
  assert.ok(!(await evaluate(`document.querySelector('app-scheduled-distribution').innerText`)).includes('Cobertura parcial'));
  await click('EXPORTAR REPARTO (.xlsx)');
  const distribution = requests.find(row => row.path.includes('/distribution/scheduled?'));
  const targetId = distribution.path.match(/targets\/(\d+)/)[1], profileId = new URL(distribution.path,frontend).searchParams.get('profileId');
  // Both targets are valid; filename belongs to the fuel target (first created).
  const fuelId = targetId;
  await save(`reparto-${fuelId}-${profileId}.xlsx`,'browser-distribution.xlsx');
  await click('Revisar meta de combustible');
  await wait(`document.querySelector('app-scheduled-distribution app-performance-parameters input[formcontrolname=source]') !== null`);
  assert.equal(await evaluate(`document.querySelector('app-scheduled-distribution app-performance-parameters input[formcontrolname=from]').value`),'2026-10-01');
  assert.equal(await evaluate(`document.querySelector('app-scheduled-distribution app-performance-parameters input[formcontrolname=to]').value`),'2026-10-31');
  assert.equal(await evaluate(`document.querySelector('app-scheduled-distribution app-performance-parameters input[formcontrolname=approved]').checked`),false);
  await fill('app-scheduled-distribution app-performance-parameters input[formcontrolname=source]','TEST ONLY: approved monthly projection review');
  await tick('app-scheduled-distribution app-performance-parameters input[formcontrolname=approved]');
  await click('Registrar revisión aprobada');
  await wait(`document.querySelector('app-scheduled-distribution app-performance-parameters')?.innerText.includes('Revisión aprobada registrada')`);
  await capture('goals-persisted-distribution');
  await click('Cumplimiento'); await click('Día');
  await fill('#goals-panel-cumplimiento input[type=date]', '2026-10-24'); await click('CONSULTAR',`document.querySelector('#goals-panel-cumplimiento')`);
  await wait(`document.querySelectorAll('.compliance-seller').length === 2`);
  await click('EXPORTAR CUMPLIMIENTO (.xlsx)'); await save('cumplimiento-2026-10-24-2026-10-24-GALLONS.xlsx','browser-compliance.xlsx');
  await capture('compliance-day-real');

  await c('Page.navigate', { url: frontend+'/resultados/rendimiento?date=2026-10-24' });
  await wait(`document.querySelector('app-performance-page .performance-period') !== null`);
  assert.ok((await evaluate(`document.querySelector('app-performance-page').innerText`)).includes('12,35'));
  await click('EXPORTAR DATOS (.xlsx)'); await save('rendimiento-2026-10-24-2026-10-24-GALLONS.xlsx','browser-performance.xlsx');
  await click('Ver descuadres y productos registrados del día');
  await wait(`document.querySelector('app-daily-recorded-closes')?.innerText.includes('TEST ONLY recorded additive')`);
  const daily = await evaluate(`document.querySelector('app-daily-recorded-closes').innerText`);
  assert.ok(/12,50? COP/.test(daily)); assert.ok(!daily.includes('999,99 COP')); assert.ok(daily.includes('FALTA'));
  await click('EXPORTAR CIERRES CONSULTADOS (.xlsx)'); await save('cierres-registrados-2026-10-24.xlsx','browser-closes.xlsx');
  await click('Consultar incentivos reales de aditivos');
  await wait(`document.querySelector('app-monthly-earned-incentives app-vendor-incentives-table') !== null`);
  assert.ok((await evaluate(`document.querySelector('app-monthly-earned-incentives').innerText`)).includes('2.000'));
  await evaluate(`(()=>{const select=document.querySelector('select[name=historyWorker]');select.value=select.options[1].value;select.dispatchEvent(new Event('change',{bubbles:true}));})()`);
  await click('Ver turnos, promedios y venta máxima históricos');
  await wait(`document.querySelector('app-worker-profile-performance-table') !== null`);
  await capture('performance-recorded-day-and-incentives');
  await viewport(390,844); assert.equal(await evaluate(`document.documentElement.scrollWidth <= innerWidth`),true); await capture('performance-mobile'); await viewport(1440,1000);

  await c('Page.navigate', { url: frontend+'/resultados/estadisticas' });
  await wait(`document.querySelector('app-statistics-page') !== null`);
  await click('Exportar balance (.pptx)'); await wait(`document.querySelector('app-statistics-balance select') !== null`);
  await fill('app-statistics-balance select','2026-10','change');
  await click('DESCARGAR BALANCE OPERATIVO (.pptx)'); await save('balance-2026-10-01-2026-10-31.pptx','browser-operational.pptx');
  await wait(`document.querySelector('app-statistics-balance [role=status]')?.innerText.includes('Balance operativo descargado') || document.querySelector('app-statistics-balance').innerText.includes('Balance operativo descargado')`);
  await capture('operational-balance-downloaded');
  assert.deepEqual(requests.filter(row=>row.status>=400),[]); assert.deepEqual(violations,[]); assert.deepEqual(errors,[]);
  await writeFile(resolve(output,'result.json'),JSON.stringify({ database:'scrum_mvp_http',postgres:'16-alpine',requests,violations,errors,neutralizedAssets, externalNetworkRequestsSent:0, targetsRegisteredFromAngular:3, profilesRegisteredFromAngular:1, individualMonthlyTargetsExplicitlyApproved:1, genuineDownloads:5, screenshots:5, recordedPricesPreserved:true, monthlyEarnedIncentiveCop:2000 },null,2));
  console.log('PASS MVP: real Angular targets, profile, persisted schedule distribution, C14/C09 exports, recorded closes, incentives, historical worker indicators and operational PPTX.');
}


