import axios from 'axios';
import { toast } from 'react-toastify';
import keycloak from '../lib/keycloak';
import { WorkflowJobsApi } from '@api/api/workflow-jobs-api';
import { StagedWorkflowEvidenceApi } from '@api/api/staged-workflow-evidence-api';
import { WorkflowEvidenceAssociationsApi } from '@api/api/workflow-evidence-associations-api';
import { WorkflowDashboardApi } from '@api/api/workflow-dashboard-api';
import { WorkflowPreviewsApi } from '@api/api/workflow-previews-api';
import { UsersApi } from '@api/api/users-api';
import { DeviceFamiliesApi } from '@api/api/device-families-api';
import { ConfigurationSetsApi } from '@api/api/configuration-sets-api';
import { ConfigurationPayloadsApi } from '@api/api/configuration-payloads-api';
import { ConfigurationVersionsApi } from '@api/api/configuration-versions-api';
import { RulesApi } from '@api/api/rules-api';
import { RiskManagementApi } from '@api/api/risk-management-api';
import { DeviceTypesApi } from '@api/api/device-types-api';
import { OrganizationsApi } from '@api/api/organizations-api';
import { Configuration } from '@api/configuration';

const basePath = import.meta.env.BASE_URL ? import.meta.env.BASE_URL.replace(/\/+$/, '') : '';
const backendUrl =
  import.meta.env.VITE_BACKEND_API_URL || import.meta.env.VITE_API_BASE_URL || basePath;

export const BACKEND_URL = `${backendUrl.replace(/\/+$/, '').replace(/\/api\/v1$/, '')}/api/v1`;
export const API_DOCS_URL = `${backendUrl.replace(/\/+$/, '').replace(/\/api\/v1$/, '')}/api-docs/index.html`;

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
    await keycloak.clearToken?.();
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
    }
  }
  return Promise.reject(error);
});
const config = new Configuration({ basePath: BACKEND_URL, accessToken });
export const appServerApi = {
  users: new UsersApi(config, undefined, api),
  deviceFamilies: new DeviceFamiliesApi(config, undefined, api),
  deviceTypes: new DeviceTypesApi(config, undefined, api),
  configurationPayloads: new ConfigurationPayloadsApi(config, undefined, api),
  configurationSets: new ConfigurationSetsApi(config, undefined, api),
  configurationVersions: new ConfigurationVersionsApi(config, undefined, api),
  rulesCatalog: new RulesApi(config, undefined, api),
  riskManagement: new RiskManagementApi(config, undefined, api),
  organizations: new OrganizationsApi(config, undefined, api),
  workflowJobs: new WorkflowJobsApi(config, undefined, api),
  stagedWorkflowEvidence: new StagedWorkflowEvidenceApi(config, undefined, api),
  workflowEvidenceAssociations: new WorkflowEvidenceAssociationsApi(config, undefined, api),
  workflowDashboard: new WorkflowDashboardApi(config, undefined, api),
  workflowPreviews: new WorkflowPreviewsApi(config, undefined, api),
};
