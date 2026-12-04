import { describe, it, expect } from 'vitest';
import { extractOrganizationData, extractGroupsRoles } from './AuthProvider';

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
