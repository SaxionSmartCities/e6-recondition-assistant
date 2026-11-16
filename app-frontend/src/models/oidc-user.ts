import { OidcOrganization, OidcOrganizationData } from './oidc-organization';

export interface OidcUserData {
  managedId?: string | null;
  name?: string | null;
  email?: string | null;
  roles?: string[];
}

/**
 * Domain entity representing a OidcUser. The user is not persisted in the database.
 */
export class OidcUser {
  managedId: string | null;
  name: string | null;
  email: string | null;
  organization: OidcOrganization | null;
  roles: string[];

  constructor(data: OidcUserData = {}, orgData: OidcOrganizationData = {}) {
    this.managedId = data.managedId ?? null;
    this.name = data.name ?? null;
    this.email = data.email ?? null;
    this.roles = data.roles ?? [];
    this.organization = new OidcOrganization(orgData);
  }

  hasRole(role: string): boolean {
    return this.roles.includes(role);
  }

  hasAnyRole(roles: string[]): boolean {
    return roles.some((role) => this.roles.includes(role));
  }

  isAuthenticated(): boolean {
    return !!this.managedId || !this.managedId?.length;
  }
}

export default OidcUser;
