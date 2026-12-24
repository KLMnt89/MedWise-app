import { Platform } from 'react-native';
import * as Crypto from 'expo-crypto';
import * as SecureStore from 'expo-secure-store';

/**
 * There is no login. This random key is created on first launch and identifies the device to the
 * API, so its records stay separate from everyone else's. Losing the key means losing access to them.
 */
const STORAGE_KEY = 'healthos.deviceKey';

let pending = null;

export function getDeviceKey() {
  pending ??= loadOrCreate().catch((err) => {
    pending = null;
    throw err;
  });
  return pending;
}

async function loadOrCreate() {
  const saved = Platform.OS === 'web' ? localStorage.getItem(STORAGE_KEY) : await SecureStore.getItemAsync(STORAGE_KEY);
  if (saved) return saved;
  const key = Array.from(Crypto.getRandomBytes(32), (byte) => byte.toString(16).padStart(2, '0')).join('');
  if (Platform.OS === 'web') {
    localStorage.setItem(STORAGE_KEY, key);
  } else {
    await SecureStore.setItemAsync(STORAGE_KEY, key);
  }
  return key;
}
