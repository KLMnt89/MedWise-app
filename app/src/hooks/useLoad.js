import { useCallback, useEffect, useRef, useState } from 'react';

/** Loads data when the screen opens; keeps showing the old data if a refresh fails. */
export function useLoad(loader) {
  const [data, storeData] = useState(null);
  const [error, setError] = useState(null);
  const [refreshing, setRefreshing] = useState(false);

  const changes = useRef(0);
  const loads = useRef(0);

  const setData = useCallback((next) => {
    changes.current += 1;
    storeData(next);
  }, []);

  const reload = useCallback(async () => {
    const load = ++loads.current;
    try {
      for (;;) {
        const seen = changes.current;
        const loaded = await loader();
        if (load !== loads.current) return; // a newer load is on its way
        if (seen === changes.current) {
          storeData(loaded);
          setError(null);
          return;
        }
        // something was saved meanwhile, a dose for example, and this answer may not have it: ask again
      }
    } catch (err) {
      if (load === loads.current) setError(err.message);
    }
  }, [loader]);

  useEffect(() => {
    reload();
  }, [reload]);

  const refresh = useCallback(async () => {
    setRefreshing(true);
    await reload();
    setRefreshing(false);
  }, [reload]);

  return { data, setData, error, loading: !data && !error, reload, refresh, refreshing };
}
