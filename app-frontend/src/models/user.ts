export interface UserData {
  managedId?: string | null;
  name?: string | null;
  email?: string | null;
  roles?: string[];
}

export interface OrganizationData {
  domain?: string | null;
  displayName?: string | null;
  managedId?: string | null;
  name?: string | null;
}

export class Organization {
  domain?: string | null;
  displayName?: string | null;
  managedId?: string | null;
  name?: string | null;
  constructor(data: OrganizationData = {}) {
    this.domain = data.domain ?? null;
    this.displayName = data.displayName ?? null;
    this.managedId = data.managedId ?? null;
    this.name = data.name ?? null;
  }
}

/**
 * Domain entity representing a User. The user is not persisted in the database.
 */
export class User {
  managedId: string | null;
  name: string | null;
  email: string | null;
  organization: Organization | null;
  roles: string[];

  constructor(data: UserData = {}, orgData: OrganizationData = {}) {
    this.managedId = data.managedId ?? null;
    this.name = data.name ?? null;
    this.email = data.email ?? null;
    this.roles = data.roles ?? [];
    this.organization = new Organization(orgData);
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

export default User;
