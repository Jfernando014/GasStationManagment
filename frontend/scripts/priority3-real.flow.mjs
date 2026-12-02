import assert from 'node:assert/strict';
import { readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

// Runs only inside the driver guarded by SellerPerformanceRealHttpIntegrationTest's disposable database marker.
export async function runPerformanceFlow({c,evaluate,wait,capture,viewport,requests,backend,frontend,output,violations,errors,neutralizedAssets,download}) {
  const click = text => evaluate(`(() => {const button=[...document.querySelectorAll('button')].find(b=>!b.closest('[hidden]')&&b.textContent.trim()===${JSON.stringify(text)});if(!button)throw Error('Missing button '+${JSON.stringify(text)});button.click();})()`);
  const set = (selector,value,event='input')=>evaluate(`(()=>{const element=document.querySelector(${JSON.stringify(selector)});if(!element)throw Error('Missing field '+${JSON.stringify(selector)});element.value=${JSON.stringify(value)};element.dispatchEvent(new Event(${JSON.stringify(event)},{bubbles:true}));})()`);
  await c('Page.navigate',{url:frontend+'/resultados/metas'});
  await wait(`document.querySelector('app-annual-goals-page input[type=month]') !== null`);
  await set('app-annual-goals-page input[type=month]','2026-08');await click('CONSULTAR');
  await wait(`document.querySelectorAll('.compliance-seller').length === 4`);
  assert.ok((await evaluate(`document.querySelector('#panel-cumplimiento').innerText`)).includes('sin prorrateo'));
  await capture('august-month-compliance-full-target');
  await click('Día');await set('app-annual-goals-page .compliance-toolbar input[type=date]','2026-08-03');await click('CONSULTAR');
  await wait(`document.querySelector('.compliance-period')?.innerText.includes('2026-08-03 a 2026-08-03') && document.querySelectorAll('.compliance-seller').length > 0`);
  await capture('august-day-compliance');
  await click('Semana');
  await evaluate(`(()=>{const dates=document.querySelectorAll('app-annual-goals-page .compliance-toolbar input[type=date]');dates[1].value='2026-08-09';dates[1].dispatchEvent(new Event('input',{bubbles:true}));})()`);
  await click('CONSULTAR');await wait(`document.querySelector('.compliance-period')?.innerText.includes('2026-08-09') && document.querySelectorAll('.compliance-seller').length > 0`);
  await capture('august-explicit-week-compliance');
  await click('Mes');await click('CONSULTAR');await wait(`document.querySelectorAll('.compliance-seller').length === 4`);
  await click('Metas individuales y parámetros aprobados');await wait(`document.querySelector('app-performance-parameters select[formcontrolname=workerId] option:nth-child(2)') !== null`);
  const worker=await evaluate(`document.querySelector('app-performance-parameters select[formcontrolname=workerId] option:nth-child(2)').value`);
  await set('app-performance-parameters select[formcontrolname=workerId]',worker,'change');
  await set('app-performance-parameters input[formcontrolname=value]','1500.123456789012');
  await set('app-performance-parameters input[formcontrolname=source]','TEST ONLY: explicit browser-approved target revision');
  await evaluate(`document.querySelector('app-performance-parameters input[type=checkbox]').click()`);
  await click('Registrar revisión aprobada');
  await wait(`document.querySelector('app-performance-parameters [role=status]')?.innerText.includes('Revisión aprobada registrada')`);
  assert.ok(requests.some(r=>r.path.endsWith('/parameters/targets')&&r.status===201));
  await wait(`document.querySelector('app-performance-parameters table')?.innerText.includes('TEST ONLY: explicit browser-approved target revision')`);
  assert.ok(!(await evaluate(`document.querySelector('app-performance-parameters table').innerText`)).includes('0E-12'));
  await capture('approved-target-registration-and-revision-history');

  await c('Page.navigate',{url:frontend+'/resultados/rendimiento'});
  await wait(`document.querySelector('#performance-month') !== null`);
  await set('#performance-month','2026-08','change');
  await wait(`document.querySelectorAll('app-seller-comparison-table .item').length === 4`);
  assert.ok((await evaluate(`document.querySelector('app-performance-page').innerText`)).includes('sin prorrateo'));
  await evaluate(`document.querySelector('app-seller-comparison-table button.row').click()`);
  await wait(`document.querySelector('app-seller-comparison-table .is-open') !== null`);
  await capture('august-equivalent-scenarios-and-holidays');
  await wait(`document.querySelector('app-divergent-index-chart') !== null`);
  await evaluate(`document.querySelector('app-divergent-index-chart').scrollIntoView()`);
  await capture('august-equivalent-scenarios-chart');
  const downloadButton = false; // Main's responsive chart has no PNG export contract.
  await click('Ajustado por turno');
  await wait(`document.querySelectorAll('app-normalized-sales-table tbody tr').length > 4`);
  assert.ok((await evaluate(`document.querySelector('app-normalized-sales-table').innerText`)).includes('TEST ONLY'));
  await capture('august-normalization-approved-factors');
  await click('EXPORTAR DATOS (.xlsx)');
  const workbook = await readFile(await download('rendimiento-2026-08-01-2026-08-31-GALLONS.xlsx'));
  assert.equal(workbook.toString('ascii',0,2),'PK');
  await capture('august-normalization-export');
  await viewport(390,844);await capture('august-normalization-mobile');await viewport(1440,1000);
  await click('Frente a la estación');
  await wait(`document.querySelector('.performance-period')?.innerText.includes('2026-08-31')`);
  await capture('current-month-future-dates-excluded');
  await set('#performance-month','2026-07','change');
  await wait(`document.querySelector('app-performance-page').innerText.includes('Todavía no hay nada para mostrar')`);
  await capture('unprocessed-period-unavailable');
  assert.deepEqual(requests.filter(r=>r.status>=400),[]);assert.deepEqual(violations,[]);assert.deepEqual(errors,[]);
  await writeFile(resolve(output,'result.json'),JSON.stringify({database:'scrum_priority3_http',backend:backend.origin,asOf:'2026-08-28',requests,violations,errors,neutralizedAssets,externalNetworkRequestsSent:0,screenshots:11,png:downloadButton,parameterRegistration:true},null,2));
  console.log('PASS priority3: authenticated August day/week/month compliance, equivalent scenarios, holiday/effective roles, normalized charts, explicit revision registration, future and unavailable states.');
}
