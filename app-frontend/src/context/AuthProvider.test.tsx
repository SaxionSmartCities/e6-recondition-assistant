import { describe, it, expect } from 'vitest';
import {
  extractRealmRoles,
  extractResourceRoles,
  extractOrganizationData,
} from './AuthProvider';

describe('AuthProvider role and organization extraction', () => {
  describe('extractRealmRoles', () => {
    it('returns empty array when claim is null or undefined', () => {
      expect(extractRealmRoles(null)).toEqual([]);
      expect(extractRealmRoles(undefined)).toEqual([]);
    });

    it('returns empty array when roles is not an array', () => {
      expect(extractRealmRoles({} as unknown as { roles?: string[] })).toEqual([]);
    });

    it('filters out unknown roles and keeps only valid RoleType rolenames', () => {
      const claim = {
        roles: ['operator', 'offline_access', 'default-roles-myrealm', 'supervisor'],
      };
      expect(extractRealmRoles(claim)).toEqual(['operator', 'supervisor']);
    });
  });

  describe('extractResourceRoles', () => {
    it('returns empty array when claim is null or undefined', () => {
      expect(extractResourceRoles(null)).toEqual([]);
      expect(extractResourceRoles(undefined)).toEqual([]);
    });

    it('returns empty array for standard Keycloak account resource claim without application roles', () => {
      const claim = {
        account: {
          roles: ['manage-account', 'manage-account-links', 'view-profile'],
        },
      };
      expect(extractResourceRoles(claim)).toEqual([]);
    });

    it('extracts known application roles from resource_access claim', () => {
      const claim = {
        account: {
          roles: ['manage-account', 'manage-account-links', 'view-profile'],
        },
        'recondition-client': {
          roles: ['technician', 'supervisor', 'custom-role'],
        },
        'another-client': {
          roles: ['operator', 'technician'],
        },
      };
      const extracted = extractResourceRoles(claim);
      expect(extracted).toEqual(['technician', 'supervisor', 'operator']);
    });

    it('handles resources with missing or non-array roles gracefully', () => {
      const claim = {
        emptyResource: {},
        invalidRoles: { roles: 'operator' as unknown as string[] },
        validResource: { roles: ['administrator'] },
      };
      expect(extractResourceRoles(claim)).toEqual(['administrator']);
    });
  });

  describe('extractOrganizationData', () => {
    it('returns null when claim is empty or invalid', () => {
      expect(extractOrganizationData(null)).toBeNull();
      expect(extractOrganizationData({})).toBeNull();
    });

    it('extracts organization details from claim', () => {
      const claim = {
        saxion: {
          id: 'org-123',
          domain: 'saxion.nl',
          attributes: {
            displayName: ['Saxion University'],
          },
        },
      };
      const org = extractOrganizationData(claim);
      expect(org).toEqual({
        name: 'saxion',
        managedId: 'org-123',
        domain: 'saxion.nl',
        displayName: 'Saxion University',
      });
    });
  });
});
