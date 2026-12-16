import { appServerApi } from './api';
import { deduplicateInFlight } from './in-flight';

export const deviceFamiliesService = {
  searchDeviceFamilies: deduplicateInFlight(
    async (query?: string, categoryEu6?: string, hasPublishedVersion?: boolean) =>
      (await appServerApi.deviceFamilies.searchDeviceFamilies(query, categoryEu6, hasPublishedVersion)).data,
    (query?: string, categoryEu6?: string, hasPublishedVersion?: boolean) =>
      `${query?.trim() ?? ''}:${categoryEu6?.trim() ?? ''}:${hasPublishedVersion ?? ''}`,
  ),
  getDeviceFamily: deduplicateInFlight(
    async (id: number) => (await appServerApi.deviceFamilies.getDeviceFamily(id)).data,
    (id: number) => String(id),
  ),
};
