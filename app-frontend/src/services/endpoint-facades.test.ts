import { afterEach, describe, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { usersService } from './users.service';
import { deviceFamiliesService } from './device-families.service';
import { deviceTypesService } from './device-types.service';

afterEach(() => vi.restoreAllMocks());

describe('endpoint service facades', () => {
  it('forwards user operations and returns response data', async () => {
    const list = vi.spyOn(appServerApi, 'listUsers').mockResolvedValue({ data: [{ id: 1 }] } as never);
    const get = vi.spyOn(appServerApi, 'getUser').mockResolvedValue({ data: { id: 1 } } as never);
    expect(await usersService.listUsers()).toEqual([{ id: 1 }]);
    expect(list).toHaveBeenCalledWith();
    expect(await usersService.getUser('1')).toEqual({ id: 1 });
    expect(get).toHaveBeenCalledWith('1');
    expect(await usersService.whoAmI()).toEqual({ id: 1 });
    expect(get).toHaveBeenLastCalledWith('me');
  });

  it('forwards device family filters and identifiers', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceFamilies').mockResolvedValue({ data: [{ id: 2 }] } as never);
    const get = vi.spyOn(appServerApi, 'getDeviceFamily').mockResolvedValue({ data: { id: 2 } } as never);
    expect(await deviceFamiliesService.searchDeviceFamilies('a', 'b', false)).toEqual([{ id: 2 }]);
    expect(search).toHaveBeenCalledWith('a', 'b', false);
    expect(await deviceFamiliesService.getDeviceFamily(2)).toEqual({ id: 2 });
    expect(get).toHaveBeenCalledWith(2);
    await deviceFamiliesService.searchDeviceFamilies();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined, undefined);
  });

  it('forwards device type operations including effective configuration', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceTypes').mockResolvedValue({ data: [{ id: 3 }] } as never);
    const get = vi.spyOn(appServerApi, 'getDeviceType').mockResolvedValue({ data: { id: 3 } } as never);
    const effective = { workflowConfig: { configurationVersionId: 4, versionNumber: 1, schemaVersion: 'v1', sections: [], sourceVersionIds: [4] }, sourceConfigurations: [{ versionId: 4, versionNumber: 1, setId: 2, displayName: 'Base', scope: 'GLOBAL' }] };
    const configuration = vi.spyOn(appServerApi.deviceTypes, 'getEffectiveConfiguration').mockResolvedValue({ data: effective } as never);
    expect(await deviceTypesService.searchDeviceTypes('vac', 0)).toEqual([{ id: 3 }]);
    expect(search).toHaveBeenCalledWith('vac', 0);
    expect(await deviceTypesService.getDeviceType(3)).toEqual({ id: 3 });
    expect(get).toHaveBeenCalledWith(3);
    expect(await deviceTypesService.getEffectiveConfiguration(3)).toEqual(effective);
    expect(configuration).toHaveBeenCalledWith(3, undefined);
    await deviceTypesService.getEffectiveConfiguration(3, 5);
    expect(configuration).toHaveBeenLastCalledWith(3, 5);
    await deviceTypesService.searchDeviceTypes();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined);
  });

  it('propagates API errors instead of returning fabricated data', async () => {
    const error = new Error('unavailable');
    vi.spyOn(appServerApi, 'getUser').mockRejectedValue(error);
    vi.spyOn(appServerApi, 'getDeviceFamily').mockRejectedValue(error);
    vi.spyOn(appServerApi.deviceTypes, 'getEffectiveConfiguration').mockRejectedValue(error);
    await expect(usersService.getUser('missing')).rejects.toBe(error);
    await expect(deviceFamiliesService.getDeviceFamily(1)).rejects.toBe(error);
    await expect(deviceTypesService.getEffectiveConfiguration(1)).rejects.toBe(error);
  });
});
