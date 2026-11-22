import axios from 'axios';
import keycloak from '../lib/keycloak';
import { DefaultApi } from '@api/api/default-api';
import { Configuration } from '@api/configuration';

const backendUrl = import.meta.env.VITE_BACKEND_API_URL || import.meta.env.VITE_API_BASE_URL || '';
const BACKEND_URL = `${backendUrl.replace(/\/+$/, '').replace(/\/api\/v1$/, '')}/api/v1`;

export class AuthenticationError extends Error {
  constructor() {
    super('Authentication required');
    this.name = 'AuthenticationError';
  }
}

async function accessToken(): Promise<string> {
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
export const appServerApi = new DefaultApi(new Configuration({ basePath: BACKEND_URL, accessToken }), undefined, api);
