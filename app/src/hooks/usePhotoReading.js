import { useEffect, useState } from 'react';
import { getHealth } from '../api/client';

/** Whether the server can read photos. Assumed yes until it says otherwise. */
export function usePhotoReading() {
  const [available, setAvailable] = useState(true);
  useEffect(() => {
    let mounted = true;
    getHealth()
      .then((health) => mounted && setAvailable(health.photoReadingConfigured !== false))
      .catch(() => {});
    return () => {
      mounted = false;
    };
  }, []);
  return available;
}
