import type { DeviceFamily } from '@api/model';
import { appServerApi } from './api';
import { authOptions } from './service-auth';

export class DeviceFamiliesService {
  async searchDeviceFamilies(
    categoryEu6?: string,
    categoryEu10?: string,
    standardOnly?: boolean,
    accessToken?: string | null,
  ): Promise<DeviceFamily[]> {
    return (await appServerApi.searchDeviceFamilies(categoryEu6, categoryEu10, standardOnly, authOptions(accessToken))).data;
  }

  async getDeviceFamily(deviceFamilyId: number, accessToken?: string | null): Promise<DeviceFamily> {
    return (await appServerApi.getDeviceFamily(deviceFamilyId, authOptions(accessToken))).data;
  }
}

export const deviceFamiliesService = new DeviceFamiliesService();