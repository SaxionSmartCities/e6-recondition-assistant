import { afterEach, describe, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { usersService } from './users.service';
import { deviceFamiliesService } from './device-families.service';
import { deviceTypesService } from './device-types.service';

afterEach(() => vi.restoreAllMocks());

describe('endpoint service facades', () => {
  it('forwards user operations and returns response data', async () => {
    const list = vi.spyOn(appServerApi.users, 'listUsers').mockResolvedValue({ data: [{ id: 1 }] } as never);
    const get = vi.spyOn(appServerApi.users, 'getUser').mockResolvedValue({ data: { id: 1 } } as never);
    expect(await usersService.listUsers()).toEqual([{ id: 1 }]);
    expect(list).toHaveBeenCalledWith();
    expect(await usersService.getUser('1')).toEqual({ id: 1 });
    expect(get).toHaveBeenCalledWith('1');
    expect(await usersService.whoAmI()).toEqual({ id: 1 });
    expect(get).toHaveBeenLastCalledWith('me');
  });

  it('forwards device family filters and identifiers', async () => {
    const search = vi.spyOn(appServerApi.deviceFamilies, 'searchDeviceFamilies').mockResolvedValue({ data: [{ id: 2 }] } as never);
    const get = vi.spyOn(appServerApi.deviceFamilies, 'getDeviceFamily').mockResolvedValue({ data: { id: 2 } } as never);
    expect(await deviceFamiliesService.searchDeviceFamilies('a', 'b', false)).toEqual([{ id: 2 }]);
    expect(search).toHaveBeenCalledWith('a', 'b', false);
    expect(await deviceFamiliesService.getDeviceFamily(2)).toEqual({ id: 2 });
    expect(get).toHaveBeenCalledWith(2);
    await deviceFamiliesService.searchDeviceFamilies();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined, undefined);
  });

  it('forwards device type operations including effective configuration', async () => {
    const search = vi.spyOn(appServerApi.deviceTypes, 'searchDeviceTypes').mockResolvedValue({ data: [{ id: 3 }] } as never);
    const get = vi.spyOn(appServerApi.deviceTypes, 'getDeviceType').mockResolvedValue({ data: { id: 3 } } as never);
    const effective = { formatVersion: 3, sections: [], sourceConfigurations: [{ id: 4, versionNumber: 1, status: 'PUBLISHED', configurationSet: { id: 2, displayName: 'Base', scopeType: 'GLOBAL' } }] };
    const configuration = vi.spyOn(appServerApi.deviceTypes, 'getEffectiveConfiguration').mockResolvedValue({ data: effective } as never);
    expect(await deviceTypesService.searchDeviceTypes('vac', 0)).toEqual([{ id: 3 }]);
    expect(search).toHaveBeenCalledWith('vac', 0, undefined);
    expect(await deviceTypesService.searchDeviceTypes('vac', 0, true)).toEqual([{ id: 3 }]);
    expect(search).toHaveBeenCalledWith('vac', 0, true);
    expect(await deviceTypesService.getDeviceType(3)).toEqual({ id: 3 });
    expect(get).toHaveBeenCalledWith(3);
    expect(await deviceTypesService.getEffectiveConfiguration(3)).toEqual(effective);
    expect(configuration).toHaveBeenCalledWith(3, undefined);
    await deviceTypesService.getEffectiveConfiguration(3, 5);
    expect(configuration).toHaveBeenLastCalledWith(3, 5);
    await deviceTypesService.searchDeviceTypes();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined, undefined);
  });

  it('propagates API errors instead of returning fabricated data', async () => {
    const error = new Error('unavailable');
    vi.spyOn(appServerApi.users, 'getUser').mockRejectedValue(error);
    vi.spyOn(appServerApi.deviceFamilies, 'getDeviceFamily').mockRejectedValue(error);
    vi.spyOn(appServerApi.deviceTypes, 'getEffectiveConfiguration').mockRejectedValue(error);
    await expect(usersService.getUser('missing')).rejects.toBe(error);
    await expect(deviceFamiliesService.getDeviceFamily(1)).rejects.toBe(error);
    await expect(deviceTypesService.getEffectiveConfiguration(1)).rejects.toBe(error);
  });

  it('deduplicates concurrent in-flight requests for device types', async () => {
    const search = vi
      .spyOn(appServerApi.deviceTypes, 'searchDeviceTypes')
      .mockImplementation(async () => ({ data: [{ id: 10, displayName: 'Iron' }] } as never));

    const [types1, types2, types3] = await Promise.all([
      deviceTypesService.searchDeviceTypes(),
      deviceTypesService.searchDeviceTypes('', undefined),
      deviceTypesService.searchDeviceTypes(undefined, undefined),
    ]);

    expect(types1).toEqual([{ id: 10, displayName: 'Iron' }]);
    expect(types2).toEqual([{ id: 10, displayName: 'Iron' }]);
    expect(types3).toEqual([{ id: 10, displayName: 'Iron' }]);
    expect(search).toHaveBeenCalledTimes(1);

    // After settling, a new call triggers a new request
    await deviceTypesService.searchDeviceTypes();
    expect(search).toHaveBeenCalledTimes(2);
  });

  it('deduplicates concurrent in-flight requests for device families', async () => {
    const search = vi
      .spyOn(appServerApi.deviceFamilies, 'searchDeviceFamilies')
      .mockImplementation(async () => ({ data: [{ id: 20, displayName: 'Irons' }] } as never));

    const [fam1, fam2] = await Promise.all([
      deviceFamiliesService.searchDeviceFamilies(),
      deviceFamiliesService.searchDeviceFamilies('', undefined, undefined),
    ]);

    expect(fam1).toEqual([{ id: 20, displayName: 'Irons' }]);
    expect(fam2).toEqual([{ id: 20, displayName: 'Irons' }]);
    expect(search).toHaveBeenCalledTimes(1);

    // After settling, a new call triggers a new request
    await deviceFamiliesService.searchDeviceFamilies();
    expect(search).toHaveBeenCalledTimes(2);
  });
});
