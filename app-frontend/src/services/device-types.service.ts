import type { ResolvedWorkflowSnapshot, DeviceType } from '@api/model';
import { appServerApi } from './api';

export class DeviceTypesService {
  async searchDeviceTypes(search?: string, familyId?: number): Promise<DeviceType[]> {
    return (await appServerApi.searchDeviceTypes(search, familyId)).data;
  }

  async getDeviceType(deviceTypeId: number): Promise<DeviceType> {
    return (await appServerApi.getDeviceType(deviceTypeId)).data;
  }

  async getEffectiveConfiguration(deviceTypeId: number, organizationId?: number): Promise<ResolvedWorkflowSnapshot> {
    return (await appServerApi.deviceTypes.getEffectiveConfiguration(deviceTypeId, organizationId)).data;
  }
}

export const deviceTypesService = new DeviceTypesService();
