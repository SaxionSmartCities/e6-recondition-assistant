import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AxiosAdapter } from 'axios';

vi.mock('../lib/keycloak', () => ({ default: { authenticated: true, token: 'old', updateToken: vi.fn() } }));
vi.mock('react-toastify', () => ({ toast: { error: vi.fn() } }));
import keycloak from '../lib/keycloak';
import { toast } from 'react-toastify';
import { api, appServerApi, AuthenticationError } from './api';

const auth = vi.mocked(keycloak);
const adapter = vi.fn<AxiosAdapter>(async (config) => ({ data: {}, status: 200, statusText: 'OK', headers: {}, config }));

beforeEach(() => {
  auth.authenticated = true;
  auth.token = 'old';
  vi.mocked(auth.updateToken).mockReset().mockResolvedValue(false);
  adapter.mockClear();
  api.defaults.adapter = adapter;
});
afterEach(() => { delete api.defaults.adapter; });

describe('generated authentication', () => {
  it('sends domain queue filters without an execution status', async () => {
    await appServerApi.listJobs(undefined, 'OPEN', undefined, undefined, 1, 100);
    await appServerApi.listJobs(['COMPLETED', 'SCRAPPED'], 'CLOSED', undefined, undefined, 0, 100);
    await appServerApi.listJobs(undefined, 'ALL');
    await appServerApi.listEscalations('OPEN', undefined, undefined, 0, 100);
    const urls = adapter.mock.calls.map(([config]) => new URL(config.url!, 'http://localhost'));
    expect(urls.map((url) => url.searchParams.get('executionState'))).toEqual(['OPEN', 'CLOSED', 'ALL', 'OPEN']);
    expect(urls[0].searchParams.get('offset')).toBe('1');
    expect(urls[1].searchParams.getAll('status')).toEqual(['COMPLETED', 'SCRAPPED']);
    expect(urls[3].pathname).toBe('/api/v1/jobs/escalations');
    for (const url of urls) expect(url.searchParams.has('executionStatus')).toBe(false);
  });
  it('uses the latest refreshed token for each protected request', async () => {
    vi.mocked(auth.updateToken).mockImplementation(async () => { auth.token = 'fresh'; return true; });
    await appServerApi.getUser('me');
    expect(auth.updateToken).toHaveBeenCalledWith(30);
    expect(adapter.mock.calls[0][0].headers.Authorization).toBe('Bearer fresh');
    vi.mocked(auth.updateToken).mockResolvedValue(false);
    auth.token = 'changed';
    await appServerApi.getUser('me');
    expect(adapter.mock.calls[1][0].headers.Authorization).toBe('Bearer changed');
  });

  it('does not request or attach a token to public operations', async () => {
    await appServerApi.searchDeviceFamilies();
    expect(auth.updateToken).not.toHaveBeenCalled();
    expect(adapter.mock.calls[0][0].headers.Authorization).toBeUndefined();
  });

  it.each(['unauthenticated', 'missing', 'refresh failure', 'logout'])('fails closed on %s', async (scenario) => {
    if (scenario === 'unauthenticated') auth.authenticated = false;
    if (scenario === 'missing') auth.token = '';
    if (scenario === 'refresh failure') vi.mocked(auth.updateToken).mockRejectedValue(new Error('failed'));
    if (scenario === 'logout') vi.mocked(auth.updateToken).mockImplementation(async () => { auth.authenticated = false; return false; });
    await expect(appServerApi.getUser('me')).rejects.toBeInstanceOf(AuthenticationError);
    expect(adapter).not.toHaveBeenCalled();
  });
});

describe('backend authentication errors', () => {
  it('displays the missing organization reason and preserves the rejection', async () => {
    const error = { isAxiosError: true, response: { status: 401, data: { errorCode: 'MISSING_ORGANIZATION', message: 'Your account has no organization. Please contact your administrator.' } } };
    api.defaults.adapter = vi.fn().mockRejectedValue(error);
    await expect(appServerApi.getUser('me')).rejects.toBe(error);
    expect(toast.error).toHaveBeenCalledWith(error.response.data.message, { toastId: 'missing-organization' });
  });

  it('does not display arbitrary server error messages', async () => {
    vi.mocked(toast.error).mockClear();
    api.defaults.adapter = vi.fn().mockRejectedValue({ isAxiosError: true, response: { status: 401, data: { errorCode: 'INVALID_TOKEN_CLAIMS', message: 'sensitive' } } });
    await expect(appServerApi.getUser('me')).rejects.toBeDefined();
    expect(toast.error).not.toHaveBeenCalled();
  });
});

describe('backend URL configuration', () => {
  afterEach(() => { vi.unstubAllEnvs(); vi.resetModules(); });

  it.each([
    ['', '', '/api/v1/users/me'],
    ['', 'https://fallback.example/prefix/', 'https://fallback.example/prefix/api/v1/users/me'],
    ['https://preferred.example/api/v1/', 'https://fallback.example', 'https://preferred.example/api/v1/users/me'],
  ])('normalizes and selects the configured base path', async (preferred, fallback, expected) => {
    vi.stubEnv('VITE_BACKEND_API_URL', preferred);
    vi.stubEnv('VITE_API_BASE_URL', fallback);
    vi.resetModules();
    const client = await import('./api');
    client.api.defaults.adapter = adapter;
    await client.appServerApi.getUser('me');
    expect(adapter.mock.calls[0][0].url).toBe(expected);
  });
});
