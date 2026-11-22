import { afterEach, describe, expect, it, vi } from 'vitest';
import { appServerApi } from './api';
import { usersService } from './users.service';
import { deviceFamiliesService } from './device-families.service';
import { deviceTypesService } from './device-types.service';

const auth = { headers: { Authorization: 'Bearer token' } };

afterEach(() => vi.restoreAllMocks());

describe('endpoint service facades', () => {
  it('forwards user operations and returns response data', async () => {
    const list = vi.spyOn(appServerApi, 'listUsers').mockResolvedValue({ data: [{ id: 1 }] } as never);
    const get = vi.spyOn(appServerApi, 'getUser').mockResolvedValue({ data: { id: 1 } } as never);
    expect(await usersService.listUsers('token')).toEqual([{ id: 1 }]);
    expect(list).toHaveBeenCalledWith(auth);
    expect(await usersService.getUser('me')).toEqual({ id: 1 });
    expect(get).toHaveBeenCalledWith('me', undefined);
  });

  it('forwards device family filters and identifiers', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceFamilies').mockResolvedValue({ data: [{ id: 2 }] } as never);
    const get = vi.spyOn(appServerApi, 'getDeviceFamily').mockResolvedValue({ data: { id: 2 } } as never);
    expect(await deviceFamiliesService.searchDeviceFamilies('a', 'b', false, 'token')).toEqual([{ id: 2 }]);
    expect(search).toHaveBeenCalledWith('a', 'b', false, auth);
    expect(await deviceFamiliesService.getDeviceFamily(2)).toEqual({ id: 2 });
    expect(get).toHaveBeenCalledWith(2, undefined);
    await deviceFamiliesService.searchDeviceFamilies();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined, undefined, undefined);
  });

  it('forwards device type operations including effective configuration', async () => {
    const search = vi.spyOn(appServerApi, 'searchDeviceTypes').mockResolvedValue({ data: [{ id: 3 }] } as never);
    const get = vi.spyOn(appServerApi, 'getDeviceType').mockResolvedValue({ data: { id: 3 } } as never);
    const configuration = vi.spyOn(appServerApi, 'getEffectiveConfiguration').mockResolvedValue({ data: { id: 4 } } as never);
    expect(await deviceTypesService.searchDeviceTypes('vac', 0, 'token')).toEqual([{ id: 3 }]);
    expect(search).toHaveBeenCalledWith('vac', 0, auth);
    expect(await deviceTypesService.getDeviceType(3, 'token')).toEqual({ id: 3 });
    expect(get).toHaveBeenCalledWith(3, auth);
    expect(await deviceTypesService.getEffectiveConfiguration(3, 'token')).toEqual({ id: 4 });
    expect(configuration).toHaveBeenCalledWith(3, auth);
    await deviceTypesService.searchDeviceTypes();
    expect(search).toHaveBeenLastCalledWith(undefined, undefined, undefined);
  });

  it('propagates API errors instead of returning fabricated data', async () => {
    const error = new Error('unavailable');
    vi.spyOn(appServerApi, 'getUser').mockRejectedValue(error);
    vi.spyOn(appServerApi, 'getDeviceFamily').mockRejectedValue(error);
    vi.spyOn(appServerApi, 'getEffectiveConfiguration').mockRejectedValue(error);
    await expect(usersService.getUser('missing')).rejects.toBe(error);
    await expect(deviceFamiliesService.getDeviceFamily(1)).rejects.toBe(error);
    await expect(deviceTypesService.getEffectiveConfiguration(1)).rejects.toBe(error);
  });
});