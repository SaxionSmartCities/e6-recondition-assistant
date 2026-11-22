import type { ConfigurationVersion, DeviceType } from '@api/model';
import { appServerApi } from './api';
import { authOptions } from './service-auth';

export class DeviceTypesService {
  async searchDeviceTypes(search?: string, familyId?: number, accessToken?: string | null): Promise<DeviceType[]> {
    return (await appServerApi.searchDeviceTypes(search, familyId, authOptions(accessToken))).data;
  }

  async getDeviceType(deviceTypeId: number, accessToken?: string | null): Promise<DeviceType> {
    return (await appServerApi.getDeviceType(deviceTypeId, authOptions(accessToken))).data;
  }

  async getEffectiveConfiguration(deviceTypeId: number, accessToken?: string | null): Promise<ConfigurationVersion> {
    return (await appServerApi.getEffectiveConfiguration(deviceTypeId, authOptions(accessToken))).data;
  }
}

export const deviceTypesService = new DeviceTypesService();