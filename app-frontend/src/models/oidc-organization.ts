
export interface OidcOrganizationData {
  domain?: string | null;
  displayName?: string | null;
  managedId?: string | null;
  name?: string | null;
}

export class OidcOrganization {
  domain?: string | null;
  displayName?: string | null;
  managedId?: string | null;
  name?: string | null;

  constructor(data: OidcOrganizationData = {}) {
    this.domain = data.domain ?? null;
    this.displayName = data.displayName ?? null;
    this.managedId = data.managedId ?? null;
    this.name = data.name ?? null;
  }
}

