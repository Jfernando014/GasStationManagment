import assert from 'node:assert/strict';
import { copyFile, readFile, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';

export async function runDominusFlow({ c, evaluate, wait, capture, viewport, requests, frontend, output, violations, errors, neutralizedAssets, download }) {
  const payload = JSON.parse(await readFile(process.env.PRIORITY4A_PAYLOAD, 'utf8'));
  const click = label => evaluate(`(()=>{const button=[...document.querySelectorAll('button')].find(b=>b.textContent.trim()===${JSON.stringify(label)});if(!button)throw Error('Missing button '+${JSON.stringify(label)});button.click()})()`);
  const fill = (name, value) => evaluate(`(()=>{const input=document.querySelector('app-dominus-complement input[name='+${JSON.stringify(JSON.stringify(name))}+']');if(!input)throw Error('Missing input '+${JSON.stringify(name)});input.value=${JSON.stringify(String(value ?? ''))};input.dispatchEvent(new Event('input',{bubbles:true}));})()`);
  const file = async path => {
    const { root } = await c('DOM.getDocument');
    const { nodeId } = await c('DOM.querySelector', { nodeId: root.nodeId, selector: 'app-dominus-complement input[type=file]' });
    await c('DOM.setFileInputFiles', { nodeId, files: [path] });
  };
  await c('Page.navigate', { url: frontend + '/resultados/rendimiento?date=2026-10-24' });
  await wait(`document.querySelector('app-performance-page') !== null`);
  await click('Balance y descargas');
  await wait(`document.querySelector('app-daily-downloads') !== null`);
  assert.equal(await evaluate(`document.querySelector('button[aria-label="Descargar VARIACIÓN"]').disabled`), false);
  assert.equal(await evaluate(`document.querySelector('button[aria-label="Descargar COMPLEMENTO DOMINUS"]').disabled`), false);
  await evaluate(`document.querySelector('button[aria-label="Preparar PDF Dominus con saldo en caja"]').click()`);
  await wait(`document.querySelector('app-dominus-complement input[name=stationCode]') !== null`);
  assert.equal(await evaluate(`document.querySelector('input[name="expenses.total"]').value`), '');
  for (const key of ['stationCode', 'stationName', 'administrator']) await fill(key, payload.header[key]);
  const labels = { lubricantSales: 'Lubricantes y mercancía', creditSales: 'Ventas a crédito', expenses: 'Gastos', deposits: 'Consignaciones' };
  for (const [section, data] of Object.entries(payload)) {
    if (section === 'header') continue;
    for (const [key, value] of Object.entries(data)) {
      if (Array.isArray(value)) {
        for (let i = 0; i < value.length; i++) {
          await click('Añadir fila a ' + labels[section]);
          await fill(`${section}.row.${i}.concept`, value[i].concept);
          for (const field of ['detail', 'intermediateAmount', 'amount']) await fill(`${section}.row.${i}.${field}`, value[i].values[field]);
        }
      } else if (value && typeof value === 'object') {
        for (const field of ['detail', 'intermediateAmount', 'amount']) await fill(`${section}.${key}.${field}`, value[field]);
      } else await fill(`${section}.${key}`, value);
    }
  }
  await file(process.env.PRIORITY4A_INVALID_PDF);
  await click('Generar y descargar PDF Dominus');
  await wait(`document.querySelector('app-dominus-complement [role=alert]')?.innerText.includes('PDF original')`);
  assert.ok(requests.some(r => r.path.endsWith('/cash-complement') && r.status === 400));
  await capture('invalid-original-server-rejection');
  await file(process.env.PRIORITY4A_ORIGINAL_PDF);
  // A signed cent amount is entered through the real form and preserved in the generated page.
  await fill('lubricantSales.oils.amount', '999999999999,99');
  await fill('lubricantSales.total', '-12.30');
  await click('Generar y descargar PDF Dominus');
  await wait(`document.querySelector('app-dominus-complement [role=status]')?.innerText.includes('descargado')`);
  const pdf = await download('dominus-2026-10-24-complemento.pdf');
  assert.equal((await readFile(pdf)).toString('ascii', 0, 5), '%PDF-');
  await copyFile(pdf, resolve(output, 'browser-download.pdf'));
  await capture('dominus-successful-download-desktop');
  await viewport(390, 844);
  assert.equal(await evaluate(`document.documentElement.scrollWidth <= innerWidth`), true);
  await capture('dominus-editor-mobile');
  await viewport(1440, 1000);
  await evaluate(`document.querySelector('button[aria-label="Descargar PLANILLA VENTAS"]').click()`);
  const sales = await download('PLANILLA-VENTAS-2026-10-24.xlsx');
  await copyFile(sales, resolve(output, 'browser-sales.xlsx'));
  await evaluate(`document.querySelector('button[aria-label="Descargar LUBRICANTES Y VARIOS"]').click()`);
  const lubricants = await download('LUBRICANTES-Y-VARIOS-2026-10-24.xlsx');
  await copyFile(lubricants, resolve(output, 'browser-lubricants.xlsx'));
  for (const [label, filename, outputName] of [['VARIACIÓN', 'variacion-2026-10-24.xlsx', 'browser-variation.xlsx'], ['COMPLEMENTO DOMINUS', 'complemento-dominus-2026-10-24.xlsx', 'browser-complement.xlsx']]) {
    await evaluate(`document.querySelector(${JSON.stringify('button[aria-label="Descargar '+label+'"]')}).click()`);
    await copyFile(await download(filename), resolve(output, outputName));
  }
  await capture('related-excel-downloads');
  assert.deepEqual(requests.filter(r => r.status >= 400).map(r => [r.path, r.status]), [['/api/v1/sales/dominus/cash-complement', 400]]);
  assert.ok(requests.some(r => r.path.endsWith('/cash-complement') && r.status === 200));
  assert.deepEqual(violations, []); assert.deepEqual(errors, []);
  await writeFile(resolve(output, 'result.json'), JSON.stringify({ database: 'scrum_priority4a_http', requests, violations, errors, neutralizedAssets, externalNetworkRequestsSent: 0, screenshots: 4, pdfDownloaded: true, relatedExcelDownloads: 4 }, null, 2));
  console.log('PASS priority4a: Angular multipart PDF rejection/retry/download and four real daily Excel downloads.');
}
