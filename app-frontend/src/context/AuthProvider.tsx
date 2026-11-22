import { useCallback, useRef, useState, type ReactNode, useEffect } from 'react';
import type Keycloak from 'keycloak-js';
import type { KeycloakLoginOptions, KeycloakLogoutOptions, KeycloakRegisterOptions } from 'keycloak-js';
import { keycloak } from '../lib/keycloak';
import { AuthContext, type AuthContextType } from './useAuth';
import OidcUser, { OidcUserData } from '../models/oidc-user';
import { OidcOrganizationData } from '../models/oidc-organization';
import { authConfig } from '../config/auth.config';
import { jobsService } from '../services/jobs.service';

interface RawOrganizationClaim {
  [orgName: string]: {
    id: string;
    domain: string;
    attributes?: Record<string, string[]>;
  };
}

function extractOrganizationData(
  claim?: RawOrganizationClaim | null,
): OidcOrganizationData | null {
  if (!claim || typeof claim !== 'object') {
    return null;
  }

  const entries = Object.entries(claim);
  if (entries.length === 0) {
    return null;
  }

  // Extract the first organization (or active organization)
  const [name, orgDetails] = entries[0];

  return {
    name,
    managedId: orgDetails?.id ?? null,
    domain: orgDetails?.domain ?? null,
    displayName: orgDetails?.attributes?.displayName?.[0] ?? null,
  };
}

interface RawRealmAccessClaim {
  roles?: string[];
}

interface RawResourceAccessClaim {
  [resource: string]: {
    roles?: string[];
  };
}

const ROLES: string[] = ['operator', 'technician', 'supervisor', 'administrator'];

function extractRealmRoles(claim?: RawRealmAccessClaim | null): string[] {
  if (!claim || typeof claim !== 'object' || !Array.isArray(claim.roles)) {
    return [];
  }
  return claim.roles
    .filter((role): role is string => typeof role === 'string')
    .filter(role => ROLES.includes(role));
}

function extractResourceRoles(claim?: RawResourceAccessClaim | null): string[] {
  if (!claim || typeof claim !== 'object') {
    return [];
  }
  const extractedRoles: string[] = [];
  for (const resource of Object.values(claim)) {
    if (resource && typeof resource === 'object' && Array.isArray(resource.roles)) {
      for (const role of resource.roles) {
        if (typeof role === 'string' && ROLES.includes(role) && !extractedRoles.includes(role)) {
          extractedRoles.push(role);
        }
      }
    }
  }
  return extractedRoles;
}

export interface AuthProviderProps {
  children: ReactNode;
}

export function AuthProvider({ children }: AuthProviderProps) {
  const [user, setUser] = useState<OidcUser | null>(null);
  const [loading, setLoading] = useState<boolean>(false);
  const [initialized, setInitialized] = useState<boolean>(false);
  const initPromiseRef = useRef<Promise<boolean> | null>(null);

  const extractUserData = useCallback((kc: Keycloak): { userData: OidcUserData, orgData: OidcOrganizationData } | null => {
    if (!kc.authenticated || !kc.tokenParsed) return null;
    const claims = kc.tokenParsed as Record<string, unknown>;

    const realmAccessClaim = claims.realm_access as RawRealmAccessClaim | undefined;
    const resourceAccessClaim = claims.resource_access as RawResourceAccessClaim | undefined;
    const realmRoles = extractRealmRoles(realmAccessClaim);
    const resourceRoles = extractResourceRoles(resourceAccessClaim);
    const roles = Array.from(new Set([...realmRoles, ...resourceRoles]));

    const userData: OidcUserData = {
      managedId: claims.sub as string,
      email: (claims.email as string | null) || '',
      name: claims.name as string | null,
      roles,
    };
    const orgClaim = (claims.organization || claims.organizations) as
      | RawOrganizationClaim
      | undefined;
    const orgData: OidcOrganizationData = extractOrganizationData(orgClaim) ?? {};

    return {userData, orgData };
  }, []);

  const initAuth = useCallback(async (): Promise<boolean> => {
    if (initPromiseRef.current) {
      return initPromiseRef.current;
    }

    const promise = (async () => {
      setLoading(true);
      jobsService.resetLookupCache();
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
            jobsService.resetLookupCache();
            setUser(null);
          }
        };

        keycloak.onAuthLogout = async () => {
          jobsService.resetLookupCache();
          setUser(null);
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
  }, [extractUserData]);

  // Authentication is initialized regardless of whether the user lands on a public or protected page
  useEffect(() => {
    void initAuth();
  }, [initAuth]);

  const login = useCallback(
    async (options?: KeycloakLoginOptions) => {
      const authenticated = initPromiseRef.current ? await initPromiseRef.current : await initAuth();
      const kcOptions = {
        ...authConfig,
        ...options,
      };
      if (!authenticated && !keycloak.authenticated) {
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
      jobsService.resetLookupCache();
      setUser(null);
      if (!initPromiseRef.current) {
        await initAuth();
      } else {
        await initPromiseRef.current;
      }
      return keycloak.logout(options);
    },
    [initAuth],
  );

  const refresh = useCallback(async (minValidity = 5) => {
    const refreshed = await keycloak.updateToken(minValidity);
    if (refreshed && keycloak.token) {
      const result = extractUserData(keycloak);
      setUser(result ? new OidcUser(result.userData, result.orgData) : null);
    }
  }, [extractUserData]);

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

export { extractOrganizationData, extractRealmRoles, extractResourceRoles };
export default AuthProvider;
