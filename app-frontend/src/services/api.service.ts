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
// In development, empty or relative base path routes through the Vite proxy
const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL || '';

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
      const headers: Record<string, string> = {};
      if (accessToken) {
        headers['Authorization'] = `Bearer ${accessToken}`;
      }
      const response = await fetch(`${API_BASE_URL}/api/v1/users/me`, { headers });
      if (!response.ok) {
        return `🌩 API Error: ${response.status}`;
      }
      const data: User = await response.json();
      return `☁ API Success for User ${data.subject} ${data.email}`;
    } catch (e: unknown) {
      const status = typeof e === 'object' && e !== null && 'status' in e ? (e as { status: unknown }).status : 'Network';
      return `🌩 API Error: ${status}`;
    }
  }
}

export const apiService = new ApiService();
