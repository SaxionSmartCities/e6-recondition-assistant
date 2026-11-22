import type { DeviceFamily } from '@api/model';
import { appServerApi } from './api';

export class DeviceFamiliesService {
  async searchDeviceFamilies(
    categoryEu6?: string,
    categoryEu10?: string,
    standardOnly?: boolean,
  ): Promise<DeviceFamily[]> {
    return (await appServerApi.searchDeviceFamilies(categoryEu6, categoryEu10, standardOnly)).data;
  }

  async getDeviceFamily(deviceFamilyId: number): Promise<DeviceFamily> {
    return (await appServerApi.getDeviceFamily(deviceFamilyId)).data;
  }
}

export const deviceFamiliesService = new DeviceFamiliesService();