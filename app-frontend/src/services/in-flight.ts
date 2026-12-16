/**
 * Wraps an async function so that concurrent in-flight calls with identical keys
 * share the same Promise. Once the Promise settles (resolves or rejects), it is
 * removed from the active in-flight map so subsequent calls initiate fresh requests.
 */
export function deduplicateInFlight<TArgs extends unknown[], TResult>(
  fn: (...args: TArgs) => Promise<TResult>,
  keyFn: (...args: TArgs) => string = (...args) => JSON.stringify(args),
): (...args: TArgs) => Promise<TResult> {
  const inFlight = new Map<string, Promise<TResult>>();

  return (...args: TArgs): Promise<TResult> => {
    const key = keyFn(...args);
    const existing = inFlight.get(key);
    if (existing) {
      return existing;
    }

    let promise: Promise<TResult>;
    try {
      promise = fn(...args);
    } catch (error) {
      return Promise.reject(error);
    }

    promise = promise.finally(() => {
      inFlight.delete(key);
    });

    inFlight.set(key, promise);
    return promise;
  };
}
