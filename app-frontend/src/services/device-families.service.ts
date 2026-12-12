import { appServerApi } from './api';

export const deviceFamiliesService = {
  searchDeviceFamilies: async (query?: string, categoryEu6?: string, hasPublishedVersion?: boolean) =>
    (await appServerApi.deviceFamilies.searchDeviceFamilies(query, categoryEu6, hasPublishedVersion)).data,
  getDeviceFamily: async (id: number) =>
    (await appServerApi.deviceFamilies.getDeviceFamily(id)).data,
};
