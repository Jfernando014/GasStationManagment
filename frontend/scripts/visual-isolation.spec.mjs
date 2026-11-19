import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { test } from 'node:test';
import { createVisualIsolation } from './visual-isolation.mjs';

const frontendUrl = 'http://127.0.0.1:4201/resultados/metas';
const routes = [{ path: /^\/api\/v1\/fixture$/, methods: ['GET', 'POST'] }];
function harness(overrides = {}) {
  const calls = [], observed = [];
  const isolation = createVisualIsolation({
    frontendUrl, routes, respond: () => ({ status: 200, body: { fixture: true } }),
    onRequest: request => observed.push(request), ...overrides
  });
  const send = async (method, params) => { calls.push({ method, params }); };
  const request = (url, method = 'GET', extras = {}) => isolation.handle({
    requestId: 'paused', resourceType: 'Fetch', request: { url, method, headers: {}, ...extras }
  }, send);
  return { isolation, calls, observed, send, request };
}
const origins = ['http://localhost:8080', 'http://127.0.0.1:8080', 'https://api.visual-test.invalid:9443'];

for (const origin of origins) {
  test('fixtures fulfill GET and POST without network access at ' + origin, async () => {
    const h = harness({ configuredApiOrigin: origin });
    await h.request(origin + '/api/v1/fixture?from=2026-08-01');
    await h.request(origin + '/api/v1/fixture', 'POST', { postData: '{"value":1}' });
    assert.deepEqual(h.calls.map(call => call.method), ['Fetch.fulfillRequest', 'Fetch.fulfillRequest']);
    assert.equal(h.observed.length, 2);
    assert.deepEqual(h.isolation.violations, []);
    assert.deepEqual(JSON.parse(Buffer.from(h.calls[0].params.body, 'base64')), { fixture: true });
  });
  test('unknown routes and methods fail closed at ' + origin, async () => {
    const h = harness();
    for (const [path, method] of [['/api/v1/unplanned', 'GET'], ['/api/v1/fixture', 'DELETE'],
      ['/api%2Fv1/unplanned', 'POST'], ['/api', 'GET']]) {
      await h.request(origin + path, method);
    }
    assert.equal(h.calls.length, 4);
    assert.ok(h.calls.every(call => call.method === 'Fetch.failRequest'));
    assert.equal(h.isolation.violations.length, 4);
    assert.equal(h.observed.length, 0);
  });
  test('config.json is simulated for the selected API origin ' + origin, async () => {
    const h = harness({ configuredApiOrigin: origin });
    await h.request('http://127.0.0.1:4201/config.json');
    const config = JSON.parse(Buffer.from(h.calls[0].params.body, 'base64'));
    assert.equal(config.apiProtocol + '//' + config.apiHost + ':' + config.apiPort, origin);
    assert.equal(h.calls[0].method, 'Fetch.fulfillRequest');
  });
}

test('interception covers every origin at Request stage and bypasses service workers/cache', async () => {
  const h = harness();
  await h.isolation.enable(h.send);
  assert.deepEqual(h.calls, [
    { method: 'Target.setAutoAttach', params: {
      autoAttach: true, waitForDebuggerOnStart: true, flatten: true,
      filter: [{ type: 'worker' }, { type: 'shared_worker' }, { type: 'service_worker' },
        { type: 'iframe' }, { exclude: true }]
    } },
    { method: 'Network.enable', params: undefined },
    { method: 'Network.setBypassServiceWorker', params: { bypass: true } },
    { method: 'Network.setCacheDisabled', params: { cacheDisabled: true } },
    { method: 'Fetch.enable', params: { patterns: [{ urlPattern: '*', requestStage: 'Request' }] } }
  ]);
});

test('unexpected child targets are closed without resuming even if closing fails', async () => {
  for (const fails of [false, true]) {
    const h = harness();
    await h.isolation.blockTarget({ targetInfo: { targetId: 'child', type: 'worker' } }, async method => {
      h.calls.push({ method });
      if (fails) throw new Error('Cannot close target');
    });
    assert.deepEqual(h.calls.map(call => call.method), ['Target.closeTarget']);
    assert.equal(h.isolation.violations.length, 1);
  }
});

test('preflight is simulated only for a permitted route and requested method', async () => {
  const h = harness();
  await h.request(origins[2] + '/api/v1/fixture', 'OPTIONS',
    { headers: { 'access-control-request-method': 'POST' } });
  assert.equal(h.calls[0].params.responseCode, 204);
  await h.request(origins[2] + '/api/v1/fixture', 'OPTIONS',
    { headers: { 'Access-Control-Request-Method': 'DELETE' } });
  await h.request(origins[2] + '/api/v1/unplanned', 'OPTIONS',
    { headers: { 'Access-Control-Request-Method': 'POST' } });
  assert.ok(h.calls.slice(1).every(call => call.method === 'Fetch.failRequest'));
});

test('only local frontend static reads continue; even same-origin API documents are intercepted', async () => {
  const h = harness();
  await h.isolation.handle({
    requestId: 'asset', resourceType: 'Script',
    request: { url: 'http://127.0.0.1:4201/main.js', method: 'GET' }
  }, h.send);
  assert.equal(h.calls[0].method, 'Fetch.continueRequest');
  await h.isolation.handle({
    requestId: 'redirect', resourceType: 'Document',
    request: { url: 'http://127.0.0.1:4201/api/v1/unplanned', method: 'GET' }
  }, h.send);
  await h.request('http://127.0.0.1:4201/not-an-asset', 'POST');
  await h.request('https://other.visual-test.invalid/main.js');
  await h.request('https://other.visual-test.invalid/not-even-an-api-prefix', 'POST');
  assert.ok(h.calls.slice(1).every(call => call.method === 'Fetch.failRequest'));
});

test('fixture exceptions, missing responses and malformed URLs fail without continuing', async () => {
  for (const respond of [() => { throw new Error('Broken fixture'); }, () => undefined]) {
    const h = harness({ respond });
    await h.request(origins[0] + '/api/v1/fixture');
    assert.equal(h.calls[0].method, 'Fetch.failRequest');
    assert.equal(h.isolation.violations.length, 1);
  }
  const h = harness();
  await h.request('not a URL');
  await h.request(origins[0] + '/%zz/api');
  assert.ok(h.calls.every(call => call.method === 'Fetch.failRequest'));
});

test('browser-initiated PWA metadata and icons remain local even with resource type Other', async () => {
  const h = harness();
  for (const path of ['/manifest.webmanifest', '/icons/bellavista.svg', '/icons/icon-192.png']) {
    await h.isolation.handle({ requestId: path, resourceType: 'Other',
      request: { url: 'http://127.0.0.1:4201' + path, method: 'GET' } }, h.send);
  }
  assert.ok(h.calls.every(call => call.method === 'Fetch.continueRequest'));
  await h.request('https://other.visual-test.invalid/manifest.webmanifest');
  await h.request('http://127.0.0.1:4201/unplanned.json');
  assert.ok(h.calls.slice(3).every(call => call.method === 'Fetch.failRequest'));
});

test('the environment antivirus injection is inert while other vendor requests stay blocked', async () => {
  const h = harness();
  const origin = 'http://gc.kis.v2.scr.kaspersky-labs.com';
  await h.request(origin + '/FD126C42-EBFA-4E12-B309-BB3FDD723AC1/main.js?attr=test');
  assert.equal(h.calls[0].method, 'Fetch.fulfillRequest');
  assert.equal(h.calls[0].params.body, '');
  await h.request(origin + '/unplanned');
  await h.request('https://other.visual-test.invalid/FD126C42-EBFA-4E12-B309-BB3FDD723AC1/main.js');
  assert.ok(h.calls.slice(1).every(call => call.method === 'Fetch.failRequest'));
});

test('CDP fulfillment failures also fail closed', async () => {
  const h = harness();
  await h.isolation.handle({
    requestId: 'failed-fulfillment', resourceType: 'Fetch',
    request: { url: origins[0] + '/api/v1/fixture', method: 'GET' }
  }, async (method, params) => {
    h.calls.push({ method, params });
    if (method === 'Fetch.fulfillRequest') throw new Error('Injected CDP failure');
  });
  assert.deepEqual(h.calls.map(call => call.method), ['Fetch.fulfillRequest', 'Fetch.failRequest']);
  assert.equal(h.isolation.violations.length, 1);
});

test('reference CDN dependencies are simulated instead of downloaded', async () => {
  const h = harness();
  await h.request('https://fonts.googleapis.com/css2?family=Inter');
  await h.request('https://cdnjs.cloudflare.com/ajax/libs/pdf-lib/1.17.1/pdf-lib.min.js');
  assert.ok(h.calls.every(call => call.method === 'Fetch.fulfillRequest'));
  assert.deepEqual(h.isolation.violations, []);
});

test('remote frontend URLs and invalid API configuration are rejected before launching Chrome', () => {
  assert.throws(() => harness({ frontendUrl: 'https://real-server.invalid/' }), /local frontend/);
  for (const configuredApiOrigin of ['file:///tmp/api', 'https://user:secret@api.invalid', 'https://api.invalid/api']) {
    assert.throws(() => harness({ configuredApiOrigin }), /origin/);
  }
});

test('all three visual scripts install isolation before navigation and use no direct Fetch bypass', async () => {
  for (const name of ['statistics', 'compliance', 'performance']) {
    const source = await readFile(new URL('./' + name + '.visual.mjs', import.meta.url), 'utf8');
    assert.match(source, /import \{ createVisualIsolation \} from '\.\/visual-isolation\.mjs'/);
    assert.ok(source.indexOf('await isolation.enable(c)') < source.indexOf("await c('Page.navigate'"));
    assert.match(source, /await isolation\.handle\(/);
    assert.doesNotMatch(source, /Fetch\.(?:enable|continueRequest|disable)/);
  }
});
