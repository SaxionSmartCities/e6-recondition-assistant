import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { apiService } from '../services/api.service';

describe('ApiService', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('getDeviceCategories returns formatted success message', async () => {
    const mockCategories = [
      { id: 1, urn: 'urn:1', name: 'Cat 1', unukey: 'key1', is_electrical: true },
      { id: 2, urn: 'urn:2', name: 'Cat 2', unukey: 'key2', is_electrical: false },
    ];

    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => mockCategories,
    } as Response);

    const result = await apiService.getDeviceCategories();
    expect(result).toBe('☁ API Success from 2 devices categories');
  });

  it('getDeviceCategories handles HTTP error gracefully', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: false,
      status: 500,
    } as Response);

    const result = await apiService.getDeviceCategories();
    expect(result).toBe('🌩 API Error: 500');
  });

  it('getProtectedApiResponse attaches bearer token and returns user details', async () => {
    const mockUser = {
      id: 42,
      email: 'user@saxion.nl',
      subject: 'sub-42',
      issuer: 'https://care2repair.eu',
    };

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue({
      ok: true,
      json: async () => mockUser,
    } as Response);

    const result = await apiService.getProtectedApiResponse('my-token');

    expect(fetchSpy).toHaveBeenCalledWith(
      expect.stringContaining('/users/me'),
      expect.objectContaining({
        headers: { Authorization: 'Bearer my-token' },
      }),
    );
    expect(result).toBe('☁ API Success for User sub-42 user@saxion.nl');
  });

  it('getProtectedApiResponse handles network errors', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new Error('Network error'));

    const result = await apiService.getProtectedApiResponse();
    expect(result).toContain('🌩 API Error');
  });
});
