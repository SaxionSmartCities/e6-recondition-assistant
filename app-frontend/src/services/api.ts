import axios, { type AxiosInstance, type InternalAxiosRequestConfig, type AxiosResponse } from 'axios';
import keycloak from '../lib/keycloak';
import User from '../models/user';

const BACKEND_URL: string = (import.meta.env.VITE_BACKEND_API_URL as string) || 'http://localhost:4010';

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

export const whoAmI = (): Promise<User> =>
  api.get('/api/v1/users/me').then((r) => {
    const data = extractData<unknown>(r.data);
    return data instanceof User ? data : new User(data as ConstructorParameters<typeof User>[0])
  });

