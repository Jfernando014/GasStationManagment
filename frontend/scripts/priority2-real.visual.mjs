// Opt-in real-backend verification, called ONLY by SalesRealSourcesHttpIntegrationTest.
// Existing fixture-only visual scripts keep their strict isolation unchanged.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { mkdir, readFile, readdir, stat, writeFile } from 'node:fs/promises';
import JSZip from 'jszip';
import { dirname, extname, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const backend = new URL(process.argv[2]);
assert.equal(process.env.PRIORITY2_DISPOSABLE_DATABASE, 'scrum_priority2_http');
assert.equal(backend.protocol, 'http:');
assert.equal(backend.hostname, '127.0.0.1');
assert.ok(backend.port && !['8080', '5432'].includes(backend.port));
assert.equal(backend.pathname, '/');
assert.ok(!backend.username && !backend.password && !backend.search && !backend.hash);
const token = process.env.PRIORITY2_TEST_TOKEN;
assert.ok(token);
const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '../dist/frontend-tmp/browser');
const output = resolve(here, '../../backend/target/priority2-real-browser');
const downloads = resolve(output, 'downloads-' + Date.now());
await mkdir(output, { recursive: true });
await mkdir(downloads, { recursive: true });
await stat(resolve(root, 'index.html'));
const requests = [], violations = [], errors = [], neutralizedAssets = [];
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
// In-memory test runtime config + proxy to ONE known Testcontainers backend. No fixtures or saved config changes.
const server = createServer(async (req, res) => {
  try {
    const url = new URL(req.url, frontend);
    if (url.pathname.startsWith('/api/')) {
      assert.ok(req.method === 'GET' || (req.method === 'POST' && url.pathname === '/api/v1/sales/scenarios/compare'), 'Only read queries permitted');
      const chunks = [];
      for await (const chunk of req) chunks.push(chunk);
      const reply = await fetch(new URL(url.pathname + url.search, backend), {
        method: req.method, body: chunks.length ? Buffer.concat(chunks) : undefined,
        redirect: 'manual', headers: { Authorization: req.headers.authorization ?? '', 'Content-Type': 'application/json' }
      });
      requests.push({ path: url.pathname + url.search, status: reply.status });
      res.writeHead(reply.status, { 'Content-Type': reply.headers.get('content-type') ?? 'application/json' });
      res.end(Buffer.from(await reply.arrayBuffer()));
      return;
    }
    assert.ok(['GET', 'HEAD'].includes(req.method));
    if (url.pathname === '/config.json') {
      res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' });
      res.end(JSON.stringify({ apiProtocol: 'http:', apiHost: '127.0.0.1', apiPort: String(server.address().port) }));
      return;
    }
    let filename = resolve(root, '.' + decodeURIComponent(url.pathname));
    assert.ok(filename === root || filename.startsWith(root + sep));
    try { if (!(await stat(filename)).isFile()) filename = resolve(root, 'index.html'); }
    catch { if (extname(url.pathname)) { res.writeHead(404).end(); return; } filename = resolve(root, 'index.html'); }
    res.writeHead(200, { 'Content-Type': types[extname(filename)] ?? 'application/octet-stream', 'Cache-Control': 'no-store' });
    res.end(await readFile(filename));
  } catch (error) { errors.push(String(error)); res.writeHead(500).end('Test verification failed'); }
});
let frontend;
await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
frontend = 'http://127.0.0.1:' + server.address().port;
const chrome = spawn(process.env.CHROME_PATH ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe', [
  '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check', '--disable-background-networking',
  '--disable-extensions', '--remote-debugging-port=0', '--user-data-dir=' + resolve(output, 'chrome-profile'), 'about:blank'
], { windowsHide: true, stdio: ['ignore', 'ignore', 'pipe'] });
let socket;
try {
  const endpoint = await new Promise((resolve, reject) => {
    let log = ''; const timer = setTimeout(() => reject(new Error('Chrome timeout')), 20000);
    chrome.stderr.on('data', data => { log += data; const match = log.match(/DevTools listening on (ws:\/\/[^\s]+)/);
      if (match) { clearTimeout(timer); resolve(match[1]); } });
    chrome.on('error', reject);
  });
  socket = new WebSocket(endpoint);
  await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
  let next = 0; const pending = new Map();
  const call = (method, params = {}, sessionId) => new Promise((resolve, reject) => {
    const id = ++next; pending.set(id, { resolve, reject }); socket.send(JSON.stringify({ id, method, params, sessionId }));
  });
  socket.onmessage = async event => {
    const message = JSON.parse(event.data), task = pending.get(message.id);
    if (task) { pending.delete(message.id); message.error ? task.reject(new Error(JSON.stringify(message.error))) : task.resolve(message.result); }
    try {
      if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails);
      if (message.method === 'Target.attachedToTarget' && message.sessionId) {
        violations.push('Child target blocked: ' + message.params.targetInfo.type);
        await call('Target.closeTarget', { targetId: message.params.targetInfo.targetId });
      }
      if (message.method === 'Fetch.requestPaused') {
        const { requestId, request } = message.params;
        const url = new URL(request.url);
        if (url.origin === frontend && ['http:'].includes(url.protocol) && !url.username && !url.password) {
          await call('Fetch.continueRequest', { requestId }, message.sessionId);
        } else if (request.method === 'GET' && (
          (url.origin === 'http://gc.kis.v2.scr.kaspersky-labs.com' && /^\/[0-9a-f-]{36}\/main\.js$/i.test(url.pathname))
          || (url.origin === 'https://fonts.gstatic.com' && /^\/s\/(inter|plusjakartasans)\/.+\.woff2$/.test(url.pathname))
        )) {
          // Known non-business assets are made inert locally; no external code or font is downloaded.
          neutralizedAssets.push(url.origin + url.pathname);
          await call('Fetch.fulfillRequest', { requestId, responseCode: 200, body: '', responseHeaders: [
            { name: 'Content-Type', value: url.pathname.endsWith('.js') ? 'text/javascript' : 'font/woff2' },
            { name: 'Access-Control-Allow-Origin', value: '*' }
          ] }, message.sessionId);
        } else {
          violations.push('Blocked request: ' + url.origin + url.pathname);
          await call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' }, message.sessionId);
        }
      }
    } catch (error) { errors.push(String(error)); }
  };
  const { targetId } = await call('Target.createTarget', { url: 'about:blank' });
  const { sessionId } = await call('Target.attachToTarget', { targetId, flatten: true });
  await call('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: downloads });
  const c = (method, params) => call(method, params, sessionId);
  await c('Target.setAutoAttach', { autoAttach: true, waitForDebuggerOnStart: true, flatten: true,
    filter: [{ type: 'worker' }, { type: 'shared_worker' }, { type: 'service_worker' }, { type: 'iframe' }, { exclude: true }] });
  await c('Network.enable'); await c('Network.setBypassServiceWorker', { bypass: true });
  await c('Fetch.enable', { patterns: [{ urlPattern: '*', requestStage: 'Request' }] });
  await c('Page.enable'); await c('Runtime.enable');
  await c('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  // Exercise current HTTP data without a PWA cache or worker target; PWA has its separate regression suite.
  await c('Page.addScriptToEvaluateOnNewDocument', { source: `delete Navigator.prototype.serviceWorker;
    localStorage.setItem('token', ${JSON.stringify(token)});` });
  const evaluate = async expression => {
    const result = await c('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
    if (result.exceptionDetails) throw new Error(JSON.stringify(result.exceptionDetails));
    return result.result.value;
  };
  const wait = async expression => {
    for (let i = 0; i < 200; i++) { if (await evaluate(expression)) return; await new Promise(resolve => setTimeout(resolve, 100)); }
    throw new Error('Timed out: ' + expression);
  };
  const capture = async name => {
    await new Promise(resolve => setTimeout(resolve, 500));
    const result = await c('Page.captureScreenshot', { format: 'png' });
    await writeFile(resolve(output, name + '.png'), Buffer.from(result.data, 'base64'));
  };
  const download = async extension => {
    for (let i = 0; i < 200; i++) {
      const file = (await readdir(downloads)).find(name => name.endsWith(extension));
      if (file && (await stat(resolve(downloads, file))).size > 1000) return resolve(downloads, file);
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    throw new Error('Download timeout: ' + extension);
  };
  const viewport = (width, height) => c('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: width < 500 });
  await viewport(1440, 1000);
  const click = text => evaluate(`(() => { const button = [...document.querySelectorAll('button')].find(b => !b.closest('[hidden]') && b.textContent.trim() === ${JSON.stringify(text)}); if(!button) throw Error('Missing button: '+${JSON.stringify(text)}); button.click(); })()`);
  const set = (selector, value, event = 'input') => evaluate(`(() => { const element = document.querySelector(${JSON.stringify(selector)}); if(!element) throw Error('Missing field: '+${JSON.stringify(selector)}); element.value = ${JSON.stringify(value)}; element.dispatchEvent(new Event(${JSON.stringify(event)}, {bubbles:true})); })()`);
  const year = async value => {
    await evaluate(`document.querySelector('#goals-fiscal-year').click()`);
    await evaluate(`(() => { const option = [...document.querySelectorAll('#goals-fiscal-year-listbox [role=option]')].find(b=>b.textContent.trim()===${JSON.stringify(String(value))}); if(!option) throw Error('Missing year'); option.click(); })()`);
  };
  await c('Page.navigate', { url: frontend + '/resultados/estadisticas' });
  await wait(`document.querySelector('input[name=from]') !== null`);
  await set('input[name=from]', '2026-08-01'); await set('input[name=to]', '2026-08-28'); await click('CONSULTAR');
  await wait(`document.querySelectorAll('app-shift-averages tbody tr').length > 20`);
  assert.ok((await evaluate(`document.querySelector('app-shift-averages').innerText`)).includes('Histórico confirmado'));
  await capture('august-averages-desktop');
  await viewport(390, 844); await capture('august-averages-mobile');
  const layout = await evaluate(`(() => { const header = document.querySelector('.rs-tabs-acciones').getBoundingClientRect(); const breadcrumb = document.querySelector('.trail-active').getBoundingClientRect(); return { overlaps: header.left < breadcrumb.right && header.right > breadcrumb.left && header.top < breadcrumb.bottom && header.bottom > breadcrumb.top, overflow:document.documentElement.scrollWidth > innerWidth }; })()`);
  assert.equal(layout.overlaps, false); assert.equal(layout.overflow, false);
  await viewport(1440, 1000); await click('Ver gráficas');
  await wait(`document.querySelector('app-statistics-chart svg') !== null`); await capture('august-historical-chart');
  assert.ok((await evaluate(`document.querySelector('dialog').innerText`)).includes('Histórico confirmado'));
  await click('Descargar Gráfica (PNG)');
  const png = await readFile(await download('.png')); assert.equal(png.toString('hex', 0, 8), '89504e470d0a1a0a');
  await click('Volver al reporte'); await click('Exportar balance (.pptx)');
  await wait(`document.querySelector('app-statistics-balance select') !== null`);
  await set('app-statistics-balance select', '2026-08', 'change');
  await wait(`[...document.querySelectorAll('app-statistics-balance button')].some(b=>b.textContent.includes('EXPORTAR A ARCHIVO') && !b.disabled)`);
  await evaluate(`[...document.querySelectorAll('app-statistics-balance button')].find(b=>b.textContent.includes('EXPORTAR A ARCHIVO')).click()`);
  const presentation = await JSZip.loadAsync(await readFile(await download('.pptx')));
  const slide = await presentation.file('ppt/slides/slide1.xml').async('string');
  assert.ok(slide.includes('HISTÓRICO CONFIRMADO POR TURNO')); assert.ok(slide.includes('2026-08-28'));
  assert.equal(Object.keys(presentation.files).filter(name=>/^ppt\/slides\/slide\d+\.xml$/.test(name)).length, 4);
  await evaluate(`document.querySelector('dialog .btn-dialog-close').click()`);
  await click('Escenarios'); await click('COMPARAR');
  await wait(`document.querySelectorAll('.stats-scenario-result strong')[0].innerText.trim() !== '—'`);
  await capture('august-scenarios');
  await click('Promedios por turno'); await set('input[name=to]', '2026-08-31'); await click('CONSULTAR');
  await wait(`document.querySelector('.stats-page').innerText.includes('fechas sin historial confirmado')`);
  await capture('august-incomplete-coverage');
  await click('Lubricantes y otros');
  await evaluate(`document.querySelector('input[name=rangeMode]').click()`);
  await set('input[name=basketFrom]', '2026-08-01'); await set('input[name=basketTo]', '2026-08-28'); await click('CONSULTAR');
  await wait(`document.querySelector('app-basket-statistics').innerText.includes('no el detalle completo de productos')`);
  await capture('august-basket-insufficient-detail');
  await set('input[name=basketFrom]', '2026-08-29'); await set('input[name=basketTo]', '2026-08-29'); await click('CONSULTAR');
  await wait(`document.querySelector('.stats-basket-table tbody .stats-seller') !== null`);
  assert.ok((await evaluate(`document.querySelector('.stats-basket-table').innerText`)).includes('25'));
  await capture('august-29-recorded-basket');
  await evaluate(`document.querySelector('.stats-basket-table tbody button').click()`);
  await wait(`document.querySelector('dialog').innerText.includes('ADITIVO')`);
  assert.ok((await evaluate(`document.querySelector('dialog').innerText`)).includes('2'));
  await capture('august-29-recorded-category-quantity');
  await c('Page.navigate', { url: frontend + '/resultados/metas' });
  await wait(`document.querySelector('#tab-metas') !== null`); await click('Metas');
  await wait(`document.querySelector('select[name=distributionProfile] option[value="1"]') !== null`);
  await year('2026');
  await evaluate(`(() => { const select = document.querySelector('app-annual-goals-page .goals-period-toolbar select:not(#goals-fiscal-year)'); select.value='08'; select.dispatchEvent(new Event('change',{bubbles:true})); })()`);
  await wait(`document.querySelector('select[name=distributionProfile] option[value="1"]') !== null`);
  await set('select[name=distributionProfile]', '1', 'change'); await click('CALCULAR REPARTO');
  await wait(`document.querySelector('app-scheduled-distribution [role=alert]') !== null`);
  assert.ok((await evaluate(`document.querySelector('app-scheduled-distribution').innerText`)).includes('role'));
  await capture('august-distribution-inconsistent-role');
  const fixtureYear = process.env.PRIORITY2_FIXTURE_YEAR;
  assert.match(fixtureYear, /^20\d{2}$/);
  await year(fixtureYear);
  await wait(`document.querySelector('app-annual-goals-page').innerText.includes('26.920')`);
  await wait(`document.querySelector('select[name=distributionProfile] option[value="1"]') !== null`);
  await set('select[name=distributionProfile]', '1', 'change'); await click('CALCULAR REPARTO');
  await wait(`document.querySelectorAll('app-scheduled-distribution tbody tr').length > 1`);
  assert.ok((await evaluate(`document.querySelector('app-scheduled-distribution').innerText`)).includes('malla persistida'));
  await capture('configured-test-month-real-distribution');
  await viewport(390, 844); await capture('configured-test-month-real-distribution-mobile');
  assert.ok(requests.some(r => r.path.includes('/averages?from=2026-08-01') && r.status === 200));
  assert.ok(requests.some(r => r.path.includes('/scenarios/compare') && r.status === 200));
  assert.ok(requests.some(r => r.path.includes('/distribution/scheduled') && r.status === 200));
  assert.deepEqual(requests.filter(r => r.status >= 400 && !(r.status === 400 && r.path.includes('/distribution/scheduled'))), []);
  assert.deepEqual(violations, []);
  assert.deepEqual(errors, []);
  await writeFile(resolve(output, 'result.json'), JSON.stringify({ backend: backend.origin,
    database: process.env.PRIORITY2_DISPOSABLE_DATABASE, requests, violations, errors, neutralizedAssets,
    externalNetworkRequestsSent: 0, screenshots: 11, fixtureYear, layout, exports: { png: true, pptxSlides: 4, historicalSource: true } }, null, 2));
  console.log('Priority 2 real frontend: historical averages, scenarios, coverage, recorded basket and stored distribution, no external requests.');
} catch (error) {
  await writeFile(resolve(output, 'failure.json'), JSON.stringify({ error: String(error), requests, violations, errors }, null, 2));
  throw error;
} finally {
  socket?.close(); chrome.kill(); await new Promise(resolve => server.close(resolve));
}
