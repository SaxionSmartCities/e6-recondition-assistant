import axios, {
  type AxiosInstance,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios';
import keycloak from '../lib/keycloak';
import { DefaultApi } from '@api/api/default-api';
import type { User } from '@api/model/user';

const backendUrl = import.meta.env.VITE_BACKEND_API_URL || import.meta.env.VITE_API_BASE_URL || '';
const BACKEND_URL = `${backendUrl.replace(/\/+$/, '').replace(/\/api\/v1$/, '')}/api/v1`;

// Axios instance all app requests should use
export const api: AxiosInstance = axios.create({
  baseURL: BACKEND_URL,
  withCredentials: false,
});

api.interceptors.request.use(
  async (config: InternalAxiosRequestConfig) => {
    if (keycloak.authenticated) {
      try {
        // Refresh token if within 30 seconds of expiration
        await keycloak.updateToken(30);
      } catch (e) {
        console.warn('Failed to update Keycloak token before request:', e);
      }
      if (keycloak.token) {
        config.headers.Authorization = `Bearer ${keycloak.token}`;
      }
    }
    return config;
  },
  (error: unknown) => {
    return Promise.reject(error);
  },
);

api.interceptors.response.use(
  (res: AxiosResponse) => {
    return res;
  },
  (error: unknown) => {
    return Promise.reject(error);
  },
);

export const appServerApi = new DefaultApi(undefined, undefined, api);

export interface BackendResponse<T> {
  response: {
    ok: boolean;
    data: T;
  };
}

function extractData<T>(response: unknown): T {
  if (response && typeof response === 'object' && 'response' in response) {
    const res = (response as { response: { ok?: boolean; data?: T } }).response;
    if (res && 'data' in res) {
      return res.data as T;
    }
  }
  return response as T;
}

export const whoAmI = (accessToken?: string | null): Promise<User> =>
  appServerApi.getUser('me', accessToken ? { headers: { Authorization: `Bearer ${accessToken}` } } : undefined).then((r) => {
    return extractData<User>(r.data);
  });
