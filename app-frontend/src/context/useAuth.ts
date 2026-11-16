import { createContext, use } from 'react';
import type Keycloak from 'keycloak-js';
import type { KeycloakLoginOptions, KeycloakLogoutOptions, KeycloakRegisterOptions } from 'keycloak-js';
import type { OidcUser } from '../models/oidc-user';

export interface AuthContextType {
  user: OidcUser | null;
  login: (options?: KeycloakLoginOptions) => Promise<void>;
  register: (options?: KeycloakRegisterOptions) => Promise<void>;
  logout: (options?: KeycloakLogoutOptions) => Promise<void>;
  refresh: (minValidity?: number) => Promise<void>;
  loading: boolean;
  initialized: boolean;
  initAuth: () => Promise<boolean>;
  keycloak: Keycloak;
  hasValidToken: () => boolean;
}

export const AuthContext = createContext<AuthContextType | null>(null);

export function useAuth(): AuthContextType {
  const ctx = use(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside <AuthProvider>');
  }
  return ctx;
}

export default useAuth;
