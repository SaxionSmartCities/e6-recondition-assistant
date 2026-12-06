import { beforeEach, expect, it } from 'vitest';
import { IDBFactory } from 'fake-indexeddb';
import { deletePhoto, getPhoto, putPhoto } from './photoStore';

beforeEach(() => { Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: new IDBFactory() }); });

it('persists and removes photo bytes', async () => {
  await putPhoto('photo', new File(['image'], 'photo.png', { type: 'image/png' }));
  expect(Array.from(new Uint8Array(await getPhoto('photo')))).toEqual([105, 109, 97, 103, 101]);
  await deletePhoto('photo');
  await expect(getPhoto('photo')).rejects.toThrow();
});

it('stores photo data larger than the localStorage quota and rejects duplicate keys without overwriting', async () => {
  const bytes = new Uint8Array(6 * 1024 * 1024).fill(42);
  await putPhoto('large', new File([bytes], 'large.png', { type: 'image/png' }));
  await expect(putPhoto('large', new File(['other'], 'other.png'))).rejects.toBeTruthy();
  const restored = new Uint8Array(await getPhoto('large'));
  expect(restored.length).toBe(bytes.length);
  expect(restored[restored.length - 1]).toBe(42);
});

it('fails closed when IndexedDB cannot be opened', async () => {
  Object.defineProperty(globalThis, 'indexedDB', { configurable: true, value: undefined });
  await expect(putPhoto('photo', new File(['image'], 'photo.png'))).rejects.toBeTruthy();
});