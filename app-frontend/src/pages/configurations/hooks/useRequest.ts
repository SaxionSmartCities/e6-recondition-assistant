import { useCallback, useEffect, useState } from 'react';

export function useRequest<T>(load: () => Promise<T>, enabled: boolean) {
  const [data, setData] = useState<T>();
  const [error, setError] = useState<unknown>();
  const [loading, setLoading] = useState(enabled);
  const reload = useCallback(async () => {
    setLoading(true);
    setError(undefined);
    try {
      setData(await load());
      return true;
    } catch (e) {
      setError(e);
      return false;
    } finally {
      setLoading(false);
    }
  }, [load]);
  useEffect(() => {
    if (enabled) void reload();
  }, [enabled, reload]);
  return { data, error, setError, loading, reload };
}
