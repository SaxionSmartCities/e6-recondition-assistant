import { appServerApi } from './api';
import { deduplicateInFlight } from './in-flight';

export const deviceTypesService = {
  searchDeviceTypes: deduplicateInFlight(
    async (query?: string, familyId?: number, availableOnly?: boolean) =>
      (await appServerApi.deviceTypes.searchDeviceTypes(query, familyId, availableOnly)).data,
    (query?: string, familyId?: number, availableOnly?: boolean) =>
      `${query?.trim() ?? ''}:${familyId ?? ''}:${availableOnly ?? ''}`,
  ),
  getDeviceType: deduplicateInFlight(
    async (id: number) => (await appServerApi.deviceTypes.getDeviceType(id)).data,
    (id: number) => String(id),
  ),
  getEffectiveConfiguration: deduplicateInFlight(
    async (id: number, overrideOrganizationId?: number) =>
      (await appServerApi.deviceTypes.getEffectiveConfiguration(id, overrideOrganizationId)).data,
    (id: number, overrideOrganizationId?: number) =>
      `${id}:${overrideOrganizationId ?? ''}`,
  ),
};
