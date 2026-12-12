import { appServerApi } from './api';

export const deviceTypesService = {
  searchDeviceTypes: async (query?: string, familyId?: number) =>
    (await appServerApi.deviceTypes.searchDeviceTypes(query, familyId)).data,
  getDeviceType: async (id: number) =>
    (await appServerApi.deviceTypes.getDeviceType(id)).data,
  getEffectiveConfiguration: async (id: number, overrideOrganizationId?: number) =>
    (await appServerApi.deviceTypes.getEffectiveConfiguration(id, overrideOrganizationId)).data,
};
