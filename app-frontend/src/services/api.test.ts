import { AxiosError, type AxiosAdapter } from 'axios';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

const keycloak = vi.hoisted(() => ({
  authenticated: false,
  token: undefined as string | undefined,
  updateToken: vi.fn(),
}));

vi.mock('../lib/keycloak', () => ({ default: keycloak }));

const user = { subject: 'subject', email: 'user@example.com', issuer: 'issuer', displayName: 'User', status: 'ACTIVE' };

beforeEach(() => {
  vi.resetModules();
  vi.stubEnv('VITE_BACKEND_API_URL', '');
  vi.stubEnv('VITE_API_BASE_URL', '');
  keycloak.authenticated = false;
  keycloak.token = undefined;
  keycloak.updateToken.mockReset();
});

afterEach(() => {
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('app-server client', () => {
  it.each([
    ['', '', '/api/v1/users/me'],
    ['', 'https://example.com/ra/', 'https://example.com/ra/api/v1/users/me'],
    ['https://backend/ra/api/v1/', 'https://ignored', 'https://backend/ra/api/v1/users/me'],
    ['/ra/api/v1', '', '/ra/api/v1/users/me'],
  ])('normalizes backend %s and fallback %s', async (backend, fallback, expected) => {
    vi.stubEnv('VITE_BACKEND_API_URL', backend);
    vi.stubEnv('VITE_API_BASE_URL', fallback);
    const { api, whoAmI } = await import('./api');
    const adapter: AxiosAdapter = async (config) => {
      expect(api.getUri(config)).toBe(expected);
      return { data: user, status: 200, statusText: 'OK', headers: {}, config };
    };
    api.defaults.adapter = adapter;
    expect(await whoAmI()).toEqual(user);
  });

  it('refreshes the Keycloak token before sending generated requests', async () => {
    keycloak.authenticated = true;
    keycloak.token = 'old';
    keycloak.updateToken.mockImplementation(async () => { keycloak.token = 'refreshed'; });
    const { api, whoAmI } = await import('./api');
    api.defaults.adapter = async (config) => {
      expect(config.headers.Authorization).toBe('Bearer refreshed');
      return { data: { response: { data: user } }, status: 200, statusText: 'OK', headers: {}, config };
    };
    expect(await whoAmI('explicit')).toEqual(user);
    expect(keycloak.updateToken).toHaveBeenCalledWith(30);
  });

  it('continues with the existing token when refresh fails', async () => {
    keycloak.authenticated = true;
    keycloak.token = 'existing';
    keycloak.updateToken.mockRejectedValue(new Error('refresh failed'));
    const warning = vi.spyOn(console, 'warn').mockImplementation(() => {});
    const { api, whoAmI } = await import('./api');
    api.defaults.adapter = async (config) => {
      expect(config.headers.Authorization).toBe('Bearer existing');
      return { data: user, status: 200, statusText: 'OK', headers: {}, config };
    };
    expect(await whoAmI()).toEqual(user);
    expect(warning).toHaveBeenCalled();
  });

  it('retains the supplied token when Keycloak is not authenticated', async () => {
    const { api } = await import('./api');
    const { apiService } = await import('./api.service');
    api.defaults.adapter = async (config) => {
      expect(config.headers.Authorization).toBe('Bearer supplied');
      return { data: user, status: 200, statusText: 'OK', headers: {}, config };
    };
    expect(await apiService.getProtectedApiResponse('supplied')).toBe('☁ API Success for User subject user@example.com');
  });

  it('reports HTTP and network errors', async () => {
    const { api } = await import('./api');
    const { apiService } = await import('./api.service');
    api.defaults.adapter = async (config) => {
      throw new AxiosError('Forbidden', 'ERR_BAD_REQUEST', config, undefined,
        { data: {}, status: 403, statusText: 'Forbidden', headers: {}, config });
    };
    expect(await apiService.getProtectedApiResponse()).toBe('🌩 API Error: 403');
    api.defaults.adapter = async () => { throw new Error('offline'); };
    expect(await apiService.getProtectedApiResponse()).toBe('🌩 API Error: Network');
  });

  it('keeps the independent service-hub fetch and error messages', async () => {
    vi.stubEnv('VITE_SERVICE_HUB_API_URL', 'https://hub');
    const fetchMock = vi.fn().mockResolvedValueOnce({ ok: true, json: async () => [{}, {}] })
      .mockResolvedValueOnce({ ok: false, status: 503 }).mockRejectedValueOnce(new Error('offline'));
    vi.stubGlobal('fetch', fetchMock);
    const { apiService } = await import('./api.service');
    expect(await apiService.getDeviceCategories()).toBe('☁ API Success from 2 devices categories');
    expect(fetchMock).toHaveBeenCalledWith('https://hub/device-categories');
    expect(await apiService.getDeviceCategories()).toBe('🌩 API Error: 503');
    expect(await apiService.getDeviceCategories()).toBe('🌩 API Error: Network');
  });
});