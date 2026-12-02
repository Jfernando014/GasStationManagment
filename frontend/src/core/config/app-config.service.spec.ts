import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AppConfigService } from './app-config.service';
import { getApiBaseUrl, setApiBaseUrl } from './api-base';

describe('AppConfigService runtime configuration', () => {
  let previousApiBaseUrl: string;

  beforeEach(() => {
    previousApiBaseUrl = getApiBaseUrl();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    setApiBaseUrl(previousApiBaseUrl);
  });

  function mockConfig(config: object) {
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, json: async () => config });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
  }

  function browserApiBaseUrl(): string {
    return `${window.location.protocol}//${window.location.hostname}`;
  }

  it('loads config.json without cache and trims the configured protocol, host and port', async () => {
    const fetchMock = mockConfig({
      apiProtocol: ' https: ', apiHost: ' api.fixture.invalid ', apiPort: ' 9443 '
    });

    await new AppConfigService().load();

    expect(fetchMock).toHaveBeenCalledWith('config.json', { cache: 'no-store' });
    expect(getApiBaseUrl()).toBe('https://api.fixture.invalid:9443');
  });

  it('uses the current LAN host and protocol with the configured API port', async () => {
    vi.stubGlobal('window', { location: new URL('http://192.168.1.50:4201') });
    mockConfig({ apiProtocol: '', apiHost: '', apiPort: '8080' });

    await new AppConfigService().load();

    expect(getApiBaseUrl()).toBe('http://192.168.1.50:8080');
  });

  it('omits an empty API port instead of copying the frontend port', async () => {
    vi.stubGlobal('window', { location: new URL('https://station.lan:4201') });
    mockConfig({ apiProtocol: '', apiHost: '', apiPort: '' });

    await new AppConfigService().load();

    expect(getApiBaseUrl()).toBe('https://station.lan');
  });

  it('falls back to the browser host when config.json returns a non-OK response', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({ ok: false }));

    await new AppConfigService().load();

    expect(getApiBaseUrl()).toBe(browserApiBaseUrl());
  });

  it('falls back to the browser host when fetching config.json fails', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('Configuration fixture unavailable')));

    await new AppConfigService().load();

    expect(getApiBaseUrl()).toBe(browserApiBaseUrl());
  });

  it('falls back to the browser host when config.json cannot be parsed', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
      ok: true,
      json: async () => { throw new Error('Invalid configuration fixture'); }
    }));

    await new AppConfigService().load();

    expect(getApiBaseUrl()).toBe(browserApiBaseUrl());
  });
});
