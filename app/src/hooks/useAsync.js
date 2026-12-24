import { useCallback, useState } from 'react';

/** Keeps a fast answer from flashing the scanning screen for a few milliseconds. */
async function atLeast(ms, promise) {
  const [result] = await Promise.all([promise, new Promise((resolve) => setTimeout(resolve, ms))]);
  return result;
}

export function useAsync() {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const run = useCallback(async (task) => {
    setLoading(true);
    setError(null);
    try {
      return await atLeast(500, task());
    } catch (err) {
      setError(err.message);
      return undefined;
    } finally {
      setLoading(false);
    }
  }, []);

  return { loading, error, run };
}
