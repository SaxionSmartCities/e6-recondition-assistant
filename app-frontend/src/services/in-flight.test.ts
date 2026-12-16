import { describe, expect, it, vi } from 'vitest';
import { deduplicateInFlight } from './in-flight';

describe('deduplicateInFlight', () => {
  it('shares the same promise for concurrent calls with matching arguments', async () => {
    let callCount = 0;
    const fetchFn = vi.fn(async (id: number) => {
      callCount++;
      return `result-${id}`;
    });

    const deduplicated = deduplicateInFlight(fetchFn);

    const [res1, res2, res3] = await Promise.all([
      deduplicated(42),
      deduplicated(42),
      deduplicated(42),
    ]);

    expect(res1).toBe('result-42');
    expect(res2).toBe('result-42');
    expect(res3).toBe('result-42');
    expect(callCount).toBe(1);
    expect(fetchFn).toHaveBeenCalledTimes(1);
  });

  it('runs separate requests for different keys', async () => {
    const fetchFn = vi.fn(async (id: number) => `result-${id}`);
    const deduplicated = deduplicateInFlight(fetchFn);

    const [res1, res2] = await Promise.all([
      deduplicated(1),
      deduplicated(2),
    ]);

    expect(res1).toBe('result-1');
    expect(res2).toBe('result-2');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('initiates a new request after previous in-flight request settles', async () => {
    const fetchFn = vi.fn(async (query: string) => `found-${query}`);
    const deduplicated = deduplicateInFlight(fetchFn);

    const first = await deduplicated('test');
    expect(first).toBe('found-test');
    expect(fetchFn).toHaveBeenCalledTimes(1);

    const second = await deduplicated('test');
    expect(second).toBe('found-test');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('clears in-flight tracking when request rejects so future calls retry', async () => {
    let shouldFail = true;
    const fetchFn = vi.fn(async () => {
      if (shouldFail) {
        throw new Error('Network error');
      }
      return 'recovered';
    });

    const deduplicated = deduplicateInFlight(fetchFn);

    const [p1, p2] = [deduplicated(), deduplicated()];
    await expect(p1).rejects.toThrow('Network error');
    await expect(p2).rejects.toThrow('Network error');
    expect(fetchFn).toHaveBeenCalledTimes(1);

    shouldFail = false;
    const retryResult = await deduplicated();
    expect(retryResult).toBe('recovered');
    expect(fetchFn).toHaveBeenCalledTimes(2);
  });

  it('supports custom key generator to normalize arguments', async () => {
    const fetchFn = vi.fn(async (search?: string, num?: number) => `res:${search}:${num}`);
    const deduplicated = deduplicateInFlight(
      fetchFn,
      (search?: string, num?: number) => `${search?.trim() ?? ''}:${num ?? ''}`,
    );

    const [r1, r2, r3] = await Promise.all([
      deduplicated(),
      deduplicated('', undefined),
      deduplicated(undefined, undefined),
    ]);

    expect(r1).toBe('res:undefined:undefined');
    expect(r2).toBe('res:undefined:undefined');
    expect(r3).toBe('res:undefined:undefined');
    expect(fetchFn).toHaveBeenCalledTimes(1);
  });
});
