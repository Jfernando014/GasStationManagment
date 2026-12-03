import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { mkdtemp } from 'node:fs/promises';
import { createServer } from 'node:http';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';
import { createVisualIsolation } from './visual-isolation.mjs';

test('Chrome isolates dynamic API origins without sending API traffic to the local frontend server',
  { timeout: 60_000 }, async t => {
    const escaped = [], frontendReads = [], violations = [], mocked = [];
    // A static frontend test server, never a backend or a proxy.
    const frontend = createServer((request, response) => {
      if (request.url === '/') {
        frontendReads.push(request.url);
        response.writeHead(200, { 'Content-Type': 'text/html' });
        response.end('<!doctype html><title>Frontend isolation fixture</title>');
      } else if (request.url === '/favicon.ico') {
        response.writeHead(204).end();
      } else {
        escaped.push({ method: request.method, url: request.url });
        response.writeHead(500).end('A request escaped interception');
      }
    });
    frontend.listen(0, '127.0.0.1');
    await once(frontend, 'listening');
    t.after(() => {
      frontend.closeAllConnections();
      return new Promise(resolve => frontend.close(resolve));
    });
    const port = frontend.address().port;
    const frontendUrl = 'http://127.0.0.1:' + port;
    const profile = await mkdtemp(join(tmpdir(), 'gs-visual-isolation-'));
    const chrome = spawn(process.env.CHROME_PATH ?? 'C:/Program Files/Google/Chrome/Application/chrome.exe', [
      '--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check',
      '--disable-background-networking', '--disable-extensions', '--remote-debugging-port=0',
      '--user-data-dir=' + profile, 'about:blank'
    ], { windowsHide: true, stdio: ['ignore', 'ignore', 'pipe'] });
    t.after(async () => {
      if (chrome.exitCode === null) { const exited = once(chrome, 'exit'); chrome.kill(); await exited; }
    });
    const endpoint = await new Promise((resolve, reject) => {
      let log = '';
      const timer = setTimeout(() => reject(new Error('Chrome startup timeout')), 15_000);
      chrome.stderr.on('data', data => {
        log += data;
        const match = log.match(/DevTools listening on (ws:\/\/[^\s]+)/);
        if (match) { clearTimeout(timer); resolve(match[1]); }
      });
      chrome.once('error', error => { clearTimeout(timer); reject(error); });
    });
    const socket = new WebSocket(endpoint);
    t.after(() => socket.close());
    await new Promise((resolve, reject) => { socket.onopen = resolve; socket.onerror = reject; });
    let sequence = 0, isolation;
    const pending = new Map();
    const call = (method, params = {}, sessionId) => new Promise((resolve, reject) => {
      const id = ++sequence;
      const timer = setTimeout(() => { pending.delete(id); reject(new Error('CDP timeout: ' + method)); }, 10_000);
      pending.set(id, { resolve, reject, timer });
      socket.send(JSON.stringify({ id, method, params, sessionId }));
    });
    socket.onmessage = async event => {
      const message = JSON.parse(event.data), task = pending.get(message.id);
      if (task) {
        clearTimeout(task.timer); pending.delete(message.id);
        if (message.error) task.reject(new Error(JSON.stringify(message.error)));
        else task.resolve(message.result);
      }
      if (message.method === 'Fetch.requestPaused') {
        await isolation.handle(message.params, (method, params) => call(method, params, message.sessionId));
      }
      if (message.method === 'Target.attachedToTarget' && message.sessionId) {
        await isolation.blockTarget(message.params, (method, params) => call(method, params));
      }
    };
    const { targetId } = await call('Target.createTarget', { url: 'about:blank' });
    const { sessionId } = await call('Target.attachToTarget', { targetId, flatten: true });
    const send = (method, params) => call(method, params, sessionId);
    const evaluate = async expression => {
      const result = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
      assert.equal(result.exceptionDetails, undefined, JSON.stringify(result.exceptionDetails));
      return result.result.value;
    };
    for (const origin of ['http://localhost:' + port, frontendUrl, 'https://api.visual-test.invalid:9443']) {
      isolation = createVisualIsolation({
        frontendUrl, configuredApiOrigin: origin,
        routes: [{ path: /^\/api\/v1\/fixture$/, methods: ['GET', 'POST'] },
          { path: /^\/api\/v1\/broken$/, methods: ['GET'] }],
        respond(request, url) {
          if (url.pathname.endsWith('/broken')) throw new Error('Injected fixture failure');
          mocked.push({ origin: url.origin, method: request.method });
          return { status: 200, body: { fixture: true, method: request.method } };
        },
        onViolation: message => violations.push(message)
      });
      await isolation.enable(send);
      await send('Page.enable');
      await send('Page.navigate', { url: frontendUrl });
      for (let attempt = 0; attempt < 100; attempt++) {
        if (await evaluate("document.title === 'Frontend isolation fixture'")) break;
        await new Promise(resolve => setTimeout(resolve, 20));
      }
      assert.equal(await evaluate('document.title'), 'Frontend isolation fixture');
      const expression = [
        '(async () => {',
        "const config = await (await fetch('/config.json')).json();",
        "const api = config.apiProtocol + '//' + config.apiHost + ':' + config.apiPort;",
        "const get = await (await fetch(api + '/api/v1/fixture')).json();",
        "const post = await (await fetch(api + '/api/v1/fixture', {",
        "method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{\"test\":true}' })).json();",
        'const blocked = [];',
        'for (const [url, method] of [',
        "[api + '/api/v1/unplanned', 'GET'], [api + '/api/v1/fixture', 'DELETE'],",
        "[api + '/api/v1/broken', 'GET'], [location.origin + '/api/v1/unplanned', 'POST']]) {",
        'try { await fetch(url, { method }); blocked.push(false); } catch { blocked.push(true); }',
        '} return { api, get, post, blocked }; })()'
      ].join('\n');
      const result = await evaluate(expression);
      assert.equal(result.api, origin);
      assert.deepEqual(result.get, { fixture: true, method: 'GET' });
      assert.deepEqual(result.post, { fixture: true, method: 'POST' });
      assert.deepEqual(result.blocked, [true, true, true, true]);
      assert.ok(isolation.violations.length >= 4);
      assert.equal(escaped.length, 0, JSON.stringify(escaped));
    }
    assert.equal(frontendReads.length, 3);
    assert.equal(mocked.length, 6);
    assert.ok(violations.some(message => message.includes('Injected fixture failure')));
    await evaluate("new Worker(URL.createObjectURL(new Blob([\"fetch('/api/v1/unplanned')\"], {type:'text/javascript'}))); true");
    for (let attempt = 0; attempt < 100 && !violations.some(v => v.includes('child target')); attempt++) {
      await new Promise(resolve => setTimeout(resolve, 20));
    }
    assert.ok(violations.some(message => message.includes('child target blocked: worker')));
    assert.deepEqual(escaped, []);
  });
