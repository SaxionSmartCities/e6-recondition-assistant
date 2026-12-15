import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, act } from '@testing-library/react';
import AuthProvider, { extractOrganizationData, extractGroupsRoles } from './AuthProvider';
import { useAuth, type AuthContextType } from './useAuth';

const mockKeycloak = vi.hoisted(() => ({
  init: vi.fn(),
  login: vi.fn(),
  logout: vi.fn(),
  register: vi.fn(),
  updateToken: vi.fn(),
  clearToken: vi.fn(),
  isTokenExpired: vi.fn(),
  authenticated: false,
  token: null as string | null,
  tokenParsed: null as Record<string, unknown> | null,
  onTokenExpired: undefined as (() => Promise<void>) | undefined,
  onAuthRefreshError: undefined as (() => void) | undefined,
  onAuthLogout: undefined as (() => void) | undefined,
  onAuthError: undefined as (() => void) | undefined,
}));

vi.mock('../lib/keycloak', () => ({
  keycloak: mockKeycloak,
  default: mockKeycloak,
}));

const organization = {
  saxion: { id: 'org-123', domain: 'saxion.nl', displayName: ['Saxion University'] },
};

describe('AuthProvider role and organization extraction', () => {
  it('uses only known groups as roles, without duplicates', () => {
    expect(extractGroupsRoles({ groups: ['operator', 'unknown', 'supervisor', 'operator', 'ADMINISTRATOR', 'administrator', null] })).toEqual(['operator', 'supervisor', 'administrator']);
    expect(extractGroupsRoles({ groups: null, realm_access: { roles: ['administrator'] }, resource_access: { client: { roles: ['technician'] } } })).toEqual([]);
    expect(extractGroupsRoles({ groups: 'administrator' })).toEqual([]);
  });

  it('extracts the single organization from either claim', () => {
    const expected = { name: 'saxion', managedId: 'org-123', domain: 'saxion.nl', displayName: 'Saxion University' };
    expect(extractOrganizationData({ organization })).toEqual(expected);
    expect(extractOrganizationData({ organizations: organization })).toEqual(expected);
    expect(extractOrganizationData({ organization, organizations: structuredClone(organization) })).toEqual(expected);
    expect(extractOrganizationData({ organization, organizations: { saxion: { displayName: ['Saxion University'], domain: 'saxion.nl', id: 'org-123' } } })).toEqual(expected);
  });

  it('rejects conflicting claims, including an empty primary claim', () => {
    expect(extractOrganizationData({ organization, organizations: { other: organization.saxion } })).toBeNull();
    expect(extractOrganizationData({ organization: {}, organizations: organization })).toBeNull();
  });

  it.each([
    null, {}, [], { a: organization.saxion, b: organization.saxion },
    { ' ': organization.saxion }, { saxion: null }, { saxion: [] },
    { saxion: { ...organization.saxion, id: ' ' } },
    { saxion: { ...organization.saxion, domain: 2 } },
    { saxion: { ...organization.saxion, displayName: [] } },
    { saxion: { ...organization.saxion, displayName: [' '] } },
    { saxion: { ...organization.saxion, displayName: 'Saxion' } },
    { saxion: { id: 'org', domain: 'example.com', attributes: { displayName: ['Name'] } } },
  ])('rejects malformed or missing organization: %j', (claim) => {
    expect(extractOrganizationData({ organization: claim })).toBeNull();
  });
});

function Consumer({ onAuth }: { onAuth?: (auth: AuthContextType) => void }) {
  const auth = useAuth();
  onAuth?.(auth);
  return null;
}

describe('AuthProvider authentication flow and error handling', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    mockKeycloak.authenticated = false;
    mockKeycloak.token = null;
    mockKeycloak.tokenParsed = null;
    mockKeycloak.onTokenExpired = undefined;
    mockKeycloak.onAuthRefreshError = undefined;
    mockKeycloak.onAuthLogout = undefined;
    mockKeycloak.onAuthError = undefined;
    mockKeycloak.init.mockResolvedValue(false);
    mockKeycloak.updateToken.mockResolvedValue(false);
    mockKeycloak.login.mockResolvedValue(undefined);
    mockKeycloak.logout.mockResolvedValue(undefined);
    mockKeycloak.clearToken.mockImplementation(() => {
      mockKeycloak.authenticated = false;
      mockKeycloak.token = null;
      mockKeycloak.tokenParsed = null;
    });
  });

  it('redirects via keycloak.login when login() is invoked and user is not authenticated', async () => {
    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.initialized).toBe(true);
    await act(async () => {
      await authContext.login({ redirectUri: 'https://example.com/protected' });
    });

    expect(mockKeycloak.login).toHaveBeenCalledWith(
      expect.objectContaining({ redirectUri: 'https://example.com/protected' }),
    );
  });

  it('calls keycloak.login even if initAuth previously resolved to true (e.g. after expired session)', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.user?.managedId).toBe('user-1');

    // Keycloak session expires or becomes invalid
    mockKeycloak.authenticated = false;

    await act(async () => {
      await authContext.login({ redirectUri: 'https://example.com/workflow-jobs' });
    });

    expect(mockKeycloak.login).toHaveBeenCalledWith(
      expect.objectContaining({ redirectUri: 'https://example.com/workflow-jobs' }),
    );
  });

  it('does not call keycloak.login if keycloak is already authenticated', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    await act(async () => {
      await authContext.login();
    });

    expect(mockKeycloak.login).not.toHaveBeenCalled();
  });

  it('clears token, resets cached init promise, and sets user to null when onTokenExpired fails', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.user?.managedId).toBe('user-1');

    // Simulate updateToken failure with 400 "Token is not active"
    mockKeycloak.updateToken.mockRejectedValue(new Error('Token is not active'));

    await act(async () => {
      await mockKeycloak.onTokenExpired?.();
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalled();
    expect(authContext.user).toBeNull();

    // Now login() should be able to redirect
    await act(async () => {
      await authContext.login({ redirectUri: 'https://example.com/redirect' });
    });

    expect(mockKeycloak.login).toHaveBeenCalledWith(
      expect.objectContaining({ redirectUri: 'https://example.com/redirect' }),
    );
  });

  it('clears token and sets user to null on onAuthRefreshError and onAuthLogout', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.user).not.toBeNull();

    act(() => {
      mockKeycloak.onAuthRefreshError?.();
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalled();
    expect(authContext.user).toBeNull();

    // Reset user and test onAuthLogout
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };
    await act(async () => {
      await authContext.initAuth();
    });

    act(() => {
      mockKeycloak.onAuthLogout?.();
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalledTimes(2);
    expect(authContext.user).toBeNull();

    // Reset user and test onAuthError
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };
    await act(async () => {
      await authContext.initAuth();
    });

    act(() => {
      mockKeycloak.onAuthError?.();
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalledTimes(3);
    expect(authContext.user).toBeNull();
  });

  it('clears session and calls keycloak.logout when logout() is invoked', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.user).not.toBeNull();

    await act(async () => {
      await authContext.logout({ redirectUri: 'https://example.com/login' });
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalled();
    expect(authContext.user).toBeNull();
    expect(mockKeycloak.logout).toHaveBeenCalledWith({ redirectUri: 'https://example.com/login' });
  });

  it('clears token and sets user to null when refresh() encounters an error', async () => {
    mockKeycloak.init.mockResolvedValue(true);
    mockKeycloak.authenticated = true;
    mockKeycloak.token = 'active-token';
    mockKeycloak.tokenParsed = { sub: 'user-1', organization };

    let authContext!: AuthContextType;
    await act(async () => {
      render(
        <AuthProvider>
          <Consumer onAuth={(a) => { authContext = a; }} />
        </AuthProvider>,
      );
    });

    expect(authContext.user).not.toBeNull();

    mockKeycloak.updateToken.mockRejectedValueOnce(new Error('Refresh failed'));

    await act(async () => {
      await authContext.refresh();
    });

    expect(mockKeycloak.clearToken).toHaveBeenCalled();
    expect(authContext.user).toBeNull();
  });
});
