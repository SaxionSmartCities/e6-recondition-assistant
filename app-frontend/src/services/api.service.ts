import axios from 'axios';
import { whoAmI } from './api';

export interface DeviceCategory {
  id: number;
  urn: string;
  name: string;
  unukey: string;
  is_electrical: boolean;
}

export interface User {
  id: number;
  email: string;
  subject: string;
  issuer: string;
}

const SERVICE_HUB_URL: string =
  (import.meta.env.VITE_SERVICE_HUB_API_URL as string) || 'http://localhost:4030';
export class ApiService {
  async getDeviceCategories(): Promise<string> {
    try {
      const response = await fetch(`${SERVICE_HUB_URL}/device-categories`);
      if (!response.ok) {
        return `🌩 API Error: ${response.status}`;
      }
      const data: DeviceCategory[] = await response.json();
      return `☁ API Success from ${data.length} devices categories`;
    } catch (e: unknown) {
      const status = typeof e === 'object' && e !== null && 'status' in e ? (e as { status: unknown }).status : 'Network';
      return `🌩 API Error: ${status}`;
    }
  }

  async getProtectedApiResponse(accessToken?: string | null): Promise<string> {
    try {
      const data = await whoAmI(accessToken);
      return `☁ API Success for User ${data.subject} ${data.email}`;
    } catch (e: unknown) {
      const status = axios.isAxiosError(e) ? (e.response?.status ?? 'Network') :
        typeof e === 'object' && e !== null && 'status' in e ? (e as { status: unknown }).status : 'Network';
      return `🌩 API Error: ${status}`;
    }
  }
}

export const apiService = new ApiService();
