// Opt-in real-backend verification, called ONLY by SellerPerformanceRealHttpIntegrationTest.
// Existing fixture-only visual scripts keep their strict isolation unchanged.
import assert from 'node:assert/strict';
import { createServer } from 'node:http';
import { spawn } from 'node:child_process';
import { mkdir, readFile, readdir, stat, writeFile } from 'node:fs/promises';
import { runSr17Flow } from './sr17-real.flow.mjs';
import { dirname, extname, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const backend = new URL(process.argv[2]);
assert.equal(process.env.PRIORITY3_DISPOSABLE_DATABASE, 'scrum_priority3_http');
assert.equal(backend.protocol, 'http:');
assert.equal(backend.hostname, '127.0.0.1');
assert.ok(backend.port && !['8080', '5432'].includes(backend.port));
assert.equal(backend.pathname, '/');
assert.ok(!backend.username && !backend.password && !backend.search && !backend.hash);
const token = process.env.PRIORITY3_TEST_TOKEN;
assert.ok(token);
const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, '../dist/frontend-tmp/browser');
const output = resolve(here, '../../backend/target/sr17-real-browser');
const downloads = resolve(output, 'downloads-' + Date.now());
await mkdir(output, { recursive: true });
await mkdir(downloads, { recursive: true });
await stat(resolve(root, 'index.html'));
const requests = [], violations = [], errors = [], neutralizedAssets = [];
const types = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json',
  '.svg': 'image/svg+xml', '.png': 'image/png', '.ico': 'image/x-icon', '.woff2': 'font/woff2', '.webmanifest': 'application/manifest+json' };
// In-memory test runtime config + proxy to ONE known disposable backend. No HTTP fixtures or saved config changes.
const server = createServer(async (req, res) => {
  try {
    const url = new URL(req.url, frontend);
    if (url.pathname.startsWith('/api/')) {
      const readOnlyScenario = req.method === 'POST' && url.pathname === '/api/v1/sales/scenarios/compare';
      assert.ok(req.method === 'GET' || readOnlyScenario || (['POST','PUT'].includes(req.method) && /^\/api\/v1\/sales\/(targets|fuel-targets|distribution-profiles)(\/|$)/.test(url.pathname)), 'Only isolated SR17 target mutations and real reads permitted');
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
let socket, inspectPage = async () => null, captureFailure = async () => {};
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
  inspectPage = () => evaluate('document.body.innerText');
  captureFailure = () => capture('failure');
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
  await runSr17Flow({ c, call, evaluate, wait, capture, viewport, requests, backend, frontend, output, violations, errors, neutralizedAssets, download });
} catch (error) {
  await captureFailure().catch(() => {});
  await writeFile(resolve(output, 'failure.json'), JSON.stringify({ error: String(error), page: await inspectPage().catch(() => null), requests, violations, errors }, null, 2));
  throw error;
} finally {
  socket?.close(); chrome.kill(); await new Promise(resolve => server.close(resolve));
}
