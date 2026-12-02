import { fileURLToPath } from 'node:url';
import { relative, isAbsolute } from 'node:path';

export const DEFAULT_VISUAL_API_ORIGIN = 'http://visual-api.invalid:8080';
const referenceRoot = fileURLToPath(new URL('../../docs/references/prototipo/css/', import.meta.url));
const staticTypes = new Set(['Document', 'Script', 'Stylesheet', 'Image', 'Font', 'Manifest']);
// Chrome can label browser-initiated PWA metadata/icon reads as Other.
const browserAssets = new Set(['/favicon.ico', '/manifest.webmanifest',
  '/icons/bellavista.svg', '/icons/icon-192.png']);

function apiOrigin(value) {
  const url = new URL(value);
  if (!['http:', 'https:'].includes(url.protocol) || url.username || url.password
      || url.pathname !== '/' || url.search || url.hash) {
    throw new Error('VISUAL_API_ORIGIN must be an HTTP(S) origin without credentials or a path.');
  }
  return url;
}

/** Pause every request before network access. Only local frontend assets may continue. */
export function createVisualIsolation({
  frontendUrl, routes, respond, onRequest = () => {}, onViolation = () => {},
  configuredApiOrigin = process.env.VISUAL_API_ORIGIN ?? DEFAULT_VISUAL_API_ORIGIN
}) {
  const frontend = new URL(frontendUrl);
  if (!['http:', 'https:'].includes(frontend.protocol)
      || !['localhost', '127.0.0.1', '[::1]'].includes(frontend.hostname)
      || frontend.username || frontend.password) {
    throw new Error('Visual checks require a local frontend URL.');
  }
  const api = apiOrigin(configuredApiOrigin);
  const violations = [];
  const record = error => {
    const message = String(error);
    violations.push(message);
    onViolation(message);
  };
  const headers = [
    { name: 'Content-Type', value: 'application/json' },
    { name: 'Access-Control-Allow-Origin', value: frontend.origin },
    { name: 'Access-Control-Allow-Headers', value: 'Authorization, Content-Type' },
    { name: 'Access-Control-Allow-Methods', value: 'GET, HEAD, POST, OPTIONS' },
    { name: 'Cache-Control', value: 'no-store' }
  ];
  const fulfill = (send, requestId, body, status = 200, responseHeaders = headers) =>
    send('Fetch.fulfillRequest', {
      requestId, responseCode: status, responseHeaders,
      body: Buffer.from(typeof body === 'string' ? body : JSON.stringify(body)).toString('base64')
    });

  return {
    apiOrigin: api.origin,
    violations,
    async enable(send) {
      // Related workers/frames must not create an unguarded network context.
      await send('Target.setAutoAttach', {
        autoAttach: true, waitForDebuggerOnStart: true, flatten: true,
        filter: [{ type: 'worker' }, { type: 'shared_worker' }, { type: 'service_worker' },
          { type: 'iframe' }, { exclude: true }]
      });
      await send('Network.enable');
      await send('Network.setBypassServiceWorker', { bypass: true });
      await send('Network.setCacheDisabled', { cacheDisabled: true });
      await send('Fetch.enable', { patterns: [{ urlPattern: '*', requestStage: 'Request' }] });
    },
    async blockTarget({ targetInfo }, send) {
      try {
        await send('Target.closeTarget', { targetId: targetInfo.targetId });
      } catch {
        // The target remains paused before its code runs; never resume it on failure.
      }
      record('Unexpected child target blocked: ' + targetInfo.type);
    },
    async handle({ requestId, request, resourceType }, send) {
      try {
        const url = new URL(request.url);
        const path = decodeURIComponent(url.pathname);
        const isApi = /(?:^|\/)api(?:\/|$)/i.test(path);
        if (isApi) {
          const requestedMethod = request.method === 'OPTIONS'
            ? Object.entries(request.headers ?? {}).find(([name]) =>
              name.toLowerCase() === 'access-control-request-method')?.[1]
            : request.method;
          const route = routes.find(route => route.path.test(path) && route.methods.includes(requestedMethod));
          if (!['http:', 'https:'].includes(url.protocol) || !route) {
            throw new Error('Unplanned API request blocked: ' + request.method + ' ' + url.origin + path);
          }
          onRequest(request, url);
          if (request.method === 'OPTIONS') {
            await fulfill(send, requestId, '', 204);
          } else {
            const response = await respond(request, url);
            if (!response || !Number.isInteger(response.status) || response.body === undefined) {
              throw new Error('Missing fixture response: ' + request.method + ' ' + path);
            }
            await fulfill(send, requestId, response.body, response.status);
          }
          return;
        }
        if (url.origin === frontend.origin && path === '/config.json' && request.method === 'GET') {
          await fulfill(send, requestId, {
            apiProtocol: api.protocol, apiHost: api.hostname, apiPort: api.port
          });
          return;
        }
        // Supply inert responses for reference CDNs and the environment's injected
        // antivirus script. Their remote content must never be downloaded or run.
        if (request.method === 'GET'
            && ((url.origin === 'https://fonts.googleapis.com' && path === '/css2')
              || (url.origin === 'http://gc.kis.v2.scr.kaspersky-labs.com'
                && /^\/[0-9a-f-]{36}\/main\.js$/i.test(path))
              || (url.origin === 'https://cdnjs.cloudflare.com'
                && ['/ajax/libs/pdf-lib/1.17.1/pdf-lib.min.js',
                  '/ajax/libs/xlsx/0.18.5/xlsx.full.min.js'].includes(path)))) {
          await fulfill(send, requestId, '', 200, [{
            name: 'Content-Type', value: resourceType === 'Stylesheet' ? 'text/css' : 'text/javascript'
          }]);
          return;
        }
        const localAsset = url.origin === frontend.origin
          && (staticTypes.has(resourceType) || browserAssets.has(path));
        let referenceAsset = false;
        if (url.protocol === 'file:') {
          const file = relative(referenceRoot, fileURLToPath(url));
          referenceAsset = file !== '..' && !file.startsWith('../') && !file.startsWith('..\\')
            && !isAbsolute(file);
        }
        if (['GET', 'HEAD'].includes(request.method) && (localAsset || referenceAsset)) {
          await send('Fetch.continueRequest', { requestId });
          return;
        }
        throw new Error('Non-frontend request blocked: ' + request.method + ' ' + request.url);
      } catch (error) {
        // A bad fixture or CDP fulfillment failure must never release the request.
        try { await send('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' }); }
        catch (failure) { record('Could not fail paused request (it remains paused): ' + String(failure)); }
        record(error);
      }
    }
  };
}
