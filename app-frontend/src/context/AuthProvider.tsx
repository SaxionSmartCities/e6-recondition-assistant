import { useCallback, useRef, useState, type ReactNode, useEffect } from 'react';
import type Keycloak from 'keycloak-js';
import type {
  KeycloakLoginOptions,
  KeycloakLogoutOptions,
  KeycloakRegisterOptions,
} from 'keycloak-js';
import { keycloak } from '../lib/keycloak';
import { AuthContext, type AuthContextType } from './useAuth';
import OidcUser, { OidcUserData } from '../models/oidc-user';
import { OidcOrganizationData } from '../models/oidc-organization';
import { authConfig } from '../config/auth.config';

function isObject(value: unknown): value is Record<string, unknown> {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function claimsEqual(a: unknown, b: unknown): boolean {
  if (a === b) return true;
  if (Array.isArray(a) && Array.isArray(b)) {
    return a.length === b.length && a.every((value, index) => claimsEqual(value, b[index]));
  }
  if (isObject(a) && isObject(b)) {
    const keys = Object.keys(a);
    return (
      keys.length === Object.keys(b).length &&
      keys.every((key) => Object.hasOwn(b, key) && claimsEqual(a[key], b[key]))
    );
  }
  return false;
}

function extractOrganizationData(claims: Record<string, unknown>): OidcOrganizationData | null {
  const primary = claims.organization;
  const secondary = claims.organizations;
  if (primary != null && secondary != null && !claimsEqual(primary, secondary)) return null;
  const claim = primary ?? secondary;
  if (!isObject(claim)) return null;
  const entries = Object.entries(claim);
  if (entries.length !== 1) return null;
  const [name, details] = entries[0];
  if (!name.trim() || !isObject(details)) return null;
  const { id, domain, displayName } = details;
  if (
    typeof id !== 'string' ||
    !id.trim() ||
    typeof domain !== 'string' ||
    !domain.trim() ||
    !Array.isArray(displayName) ||
    typeof displayName[0] !== 'string' ||
    !displayName[0].trim()
  ) {
    return null;
  }
  return { name, managedId: id, domain, displayName: displayName[0] };
}

const ROLES: string[] = ['operator', 'technician', 'supervisor', 'administrator'];

function extractGroupsRoles(claims: Record<string, unknown>): string[] {
  const groups = claims.groups;
  if (!Array.isArray(groups)) return [];
  return Array.from(
    new Set(
      groups
        .filter(
          (role): role is string => typeof role === 'string' && ROLES.includes(role.toLowerCase()),
        )
        .map((role) => role.toLowerCase()),
    ),
  );
}

export interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps) {
  const [user, setUser] = useState<OidcUser | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [initialized, setInitialized] = useState<boolean>(false);
  const initPromiseRef = useRef<Promise<boolean> | null>(null);

  const extractUserData = useCallback(
    (kc: Keycloak): { userData: OidcUserData; orgData: OidcOrganizationData } | null => {
      if (!kc.authenticated || !kc.tokenParsed) return null;
      const claims = kc.tokenParsed as Record<string, unknown>;

      const orgData = extractOrganizationData(claims);
      if (!orgData) return null;
      const roles = extractGroupsRoles(claims);

      const userData: OidcUserData = {
        managedId: claims.sub as string,
        email: (claims.email as string | null) || '',
        name: claims.name as string | null,
        roles,
      };
      return { userData, orgData };
    },
    [],
  );

  const closeKeycloakSession = useCallback(async () => {
    initPromiseRef.current = Promise.resolve(false);
    setUser(null);
    await keycloak.clearToken();
  }, []);

  const initAuth = useCallback(async (): Promise<boolean> => {
    if (initPromiseRef.current) {
      return initPromiseRef.current;
    }

    const promise = (async () => {
      setLoading(true);
      try {
        const authenticated = await keycloak.init({
          onLoad: 'check-sso',
          // silentCheckSsoRedirectUri: `${window.location.origin}/silent-check-sso.html`,
          pkceMethod: 'S256',
          checkLoginIframe: false,
          scope: 'openid profile email organization roles',
        });

        if (authenticated && keycloak.token) {
          const result = extractUserData(keycloak);
          setUser(result ? new OidcUser(result.userData, result.orgData) : null);
        } else {
          setUser(null);
        }
        keycloak.onTokenExpired = async () => {
          try {
            const refreshed = await keycloak.updateToken(30);
            if (refreshed && keycloak.token) {
              const result = extractUserData(keycloak);
              setUser(result ? new OidcUser(result.userData, result.orgData) : null);
            }
          } catch (err: unknown) {
            console.error('Keycloak refresh error:', err);
            await closeKeycloakSession();
          }
        };

        keycloak.onAuthRefreshError = () => {
          void closeKeycloakSession();
        };

        keycloak.onAuthLogout = () => {
          void closeKeycloakSession();
        };

        keycloak.onAuthError = () => {
          void closeKeycloakSession();
        };

        setInitialized(true);
        return Boolean(authenticated);
      } catch (err: unknown) {
        console.error('Keycloak initialization error:', err);
        setUser(null);
        setInitialized(true);
        return false;
      } finally {
        setLoading(false);
      }
    })();

    initPromiseRef.current = promise;
    return promise;
  }, [closeKeycloakSession, extractUserData]);

  // Authentication is initialized regardless of whether the user lands on a public or protected page
  useEffect(() => {
    void initAuth();
  }, [initAuth]);

  const login = useCallback(
    async (options?: KeycloakLoginOptions) => {
      if (initPromiseRef.current) {
        await initPromiseRef.current;
      } else {
        await initAuth();
      }
      // Guard against accidently passing of Click Events
      const cleanOptions =
        options && !(options instanceof Event || 'nativeEvent' in options) ? options : undefined;
      const kcOptions = {
        ...authConfig,
        ...cleanOptions,
      };
      if (!keycloak.authenticated) {
        return keycloak.login(kcOptions);
      }
    },
    [initAuth],
  );

  const register = useCallback(
    async (options?: KeycloakRegisterOptions) => {
      if (!initPromiseRef.current) {
        await initAuth();
      } else {
        await initPromiseRef.current;
      }
      return keycloak.register(options);
    },
    [initAuth],
  );

  const logout = useCallback(
    async (options?: KeycloakLogoutOptions) => {
      await closeKeycloakSession();
      if (!initPromiseRef.current) {
        await initAuth();
      } else {
        await initPromiseRef.current;
      }
      // Guard against accidently passing of Click Events
      const cleanOptions =
        options && !(options instanceof Event || 'nativeEvent' in options) ? options : undefined;
      return keycloak.logout(cleanOptions);
    },
    [closeKeycloakSession, initAuth],
  );

  const refresh = useCallback(
    async (minValidity = 5) => {
      try {
        const refreshed = await keycloak.updateToken(minValidity);
        if (refreshed && keycloak.token) {
          const result = extractUserData(keycloak);
          setUser(result ? new OidcUser(result.userData, result.orgData) : null);
        }
      } catch (err: unknown) {
        console.error('Keycloak refresh error:', err);
        await closeKeycloakSession();
      }
    },
    [closeKeycloakSession, extractUserData],
  );

  const hasValidToken = useCallback((): boolean => {
    return Boolean(user && !keycloak.isTokenExpired() && keycloak.token);
  }, [user]);

  const contextValue: AuthContextType = {
    user,
    login,
    refresh,
    register,
    logout,
    loading,
    initialized,
    initAuth,
    keycloak,
    hasValidToken,
  };

  return <AuthContext value={contextValue}>{children}</AuthContext>;
}

export { extractOrganizationData, extractGroupsRoles };
export default AuthProvider;
