import axios from 'axios';
import { toast } from 'react-toastify';
import keycloak from '../lib/keycloak';
import { DefaultApi } from '@api/api/default-api';
import { ConfigurationSetsApi } from '@api/api/configuration-sets-api';
import { ConfigurationVersionsApi } from '@api/api/configuration-versions-api';
import { ConfigurationSectionsApi } from '@api/api/configuration-sections-api';
import { ConfigurationRulesApi } from '@api/api/configuration-rules-api';
import { RulesApi } from '@api/api/rules-api';
import { DeviceTypesApi } from '@api/api/device-types-api';
import { OrganizationsApi } from '@api/api/organizations-api';
import { Configuration } from '@api/configuration';

const backendUrl = import.meta.env.VITE_BACKEND_API_URL || import.meta.env.VITE_API_BASE_URL || '';
export const BACKEND_URL = `${backendUrl.replace(/\/+$/, '').replace(/\/api\/v1$/, '')}/api/v1`;

export class AuthenticationError extends Error {
  constructor() {
    super('Authentication required');
    this.name = 'AuthenticationError';
  }
}

export async function accessToken(): Promise<string> {
  if (!keycloak.authenticated) throw new AuthenticationError();
  try {
    await keycloak.updateToken(30);
  } catch {
    throw new AuthenticationError();
  }
  if (!keycloak.authenticated || !keycloak.token?.trim()) throw new AuthenticationError();
  return keycloak.token;
}

export const api = axios.create({ withCredentials: false });
api.interceptors.response.use(undefined, (error: unknown) => {
  if (axios.isAxiosError(error) && error.response?.status === 401) {
    if (error.response.data?.errorCode === 'MISSING_ORGANIZATION') {
      toast.error('Your account has no organization. Please contact your administrator.', {
        toastId: 'missing-organization',
      });
    } else {
      toast.error(error.response.data?.message, {
        toastId: 'invalid-organization',
      });
    }
  }
  return Promise.reject(error);
});
const config = new Configuration({ basePath: BACKEND_URL, accessToken });
export const appServerApi = Object.assign(new DefaultApi(config, undefined, api), {
  configurationSets: new ConfigurationSetsApi(config, undefined, api),
  configurationVersions: new ConfigurationVersionsApi(config, undefined, api),
  configurationSections: new ConfigurationSectionsApi(config, undefined, api),
  configurationRules: new ConfigurationRulesApi(config, undefined, api),
  rulesCatalog: new RulesApi(config, undefined, api),
  deviceTypes: new DeviceTypesApi(config, undefined, api),
  organizations: new OrganizationsApi(config, undefined, api),
});
