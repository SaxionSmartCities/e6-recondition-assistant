import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AxiosAdapter } from 'axios';

vi.mock('../lib/keycloak', () => ({
  default: { authenticated: true, token: 'token', updateToken: vi.fn() },
}));
import keycloak from '../lib/keycloak';
import { api, appServerApi, AuthenticationError } from './api';
import {
  configurationSets,
  configurationVersions,
  rulesCatalog,
  riskManagement,
  sectionDefinitions,
  publicationImpact,
  publishVersion,
} from './configurations.service';

const adapter = vi.fn<AxiosAdapter>(async (config) => ({
  data: [],
  status: 200,
  statusText: 'OK',
  headers: {},
  config,
}));
beforeEach(() => {
  vi.mocked(keycloak).authenticated = true;
  vi.mocked(keycloak).token = 'token';
  vi.mocked(keycloak.updateToken).mockReset().mockResolvedValue(false);
  adapter.mockClear();
  api.defaults.adapter = adapter;
});
afterEach(() => {
  delete api.defaults.adapter;
});

describe('configuration clients', () => {
  it('uses the shared app server clients', () => {
    expect(configurationSets).toBe(appServerApi.configurationSets);
    expect(configurationVersions).toBe(appServerApi.configurationVersions);
    expect(rulesCatalog).toBe(appServerApi.rulesCatalog);
    expect(riskManagement).toBe(appServerApi.riskManagement);
  });
  it('uses refreshed authentication for the generated and catalog endpoints', async () => {
    vi.mocked(keycloak.updateToken).mockImplementation(async () => {
      vi.mocked(keycloak).token = 'fresh';
      return true;
    });
    await configurationSets.listConfigurationSets();
    await sectionDefinitions(42);
    expect(adapter.mock.calls[0][0].headers.Authorization).toBe('Bearer fresh');
    expect(adapter.mock.calls[1][0].headers.Authorization).toBe('Bearer fresh');
    expect(adapter.mock.calls[1][0].url).toMatch(
      /\/configuration-versions\/42\/section-definitions$/,
    );
  });

  it('does not request the catalog without authentication', async () => {
    vi.mocked(keycloak).authenticated = false;
    await expect(sectionDefinitions(42)).rejects.toBeInstanceOf(AuthenticationError);
    expect(adapter).not.toHaveBeenCalled();
  });

  it('returns the server catalog response without changing its contract', async () => {
    const data = [
      {
        key: 'inspection',
        displayName: 'Inspection',
        phaseType: 'INSPECTION',
        organizationId: null,
      },
    ];
    adapter.mockImplementationOnce(async (config) => ({
      data,
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    }));
    await expect(sectionDefinitions(42)).resolves.toEqual(data);
  });

  it('uses the generated authenticated publication endpoints and reviewed tokens', async () => {
    await publicationImpact(42);
    await publishVersion(7, 42, { candidateRevision: 3, fingerprint: 'review', confirmGaps: true });
    expect(adapter.mock.calls[0][0].url).toMatch(
      /\/configuration-versions\/42\/publication-impact$/,
    );
    expect(adapter.mock.calls[1][0].url).toMatch(/\/configuration-sets\/7\/versions\/42\/publish$/);
    expect(adapter.mock.calls[1][0].headers.Authorization).toBe('Bearer token');
    expect(JSON.parse(adapter.mock.calls[1][0].data)).toEqual({
      candidateRevision: 3,
      fingerprint: 'review',
      confirmGaps: true,
    });
  });
});
