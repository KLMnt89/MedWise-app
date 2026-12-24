/**
 * HealthOS API client.
 *
 * Override the server with EXPO_PUBLIC_API_URL. Without it, development talks to port 8080 on the
 * computer running Expo (so a phone on the same Wi-Fi works too) and builds use the Render API.
 */
import { Platform } from 'react-native';
import Constants from 'expo-constants';
import { getDeviceKey } from './device';
import { photoPart } from './photo';
import { valuesToJson } from '../utils/labValues';

function developmentUrl() {
  const host = Platform.OS === 'web' ? window.location.hostname : Constants.expoConfig?.hostUri?.split(':')[0];
  return `http://${host || 'localhost'}:8080`;
}

export const API_BASE_URL = (
  process.env.EXPO_PUBLIC_API_URL || (__DEV__ ? developmentUrl() : 'https://medwise-api-dghq.onrender.com')
).replace(/\/$/, '');

/** The server may try two AI services for 35 s each, and a sleeping host needs time to start. Its own answer must still arrive. */
const TIMEOUT_MS = 120000;

async function request(path, options = {}) {
  let deviceKey;
  try {
    deviceKey = await getDeviceKey();
  } catch (err) {
    if (__DEV__) console.log('Device key failed:', err);
    throw new Error(
      Platform.OS === 'web'
        ? 'This browser blocks storage for this site. HealthOS needs it to keep your records apart. Allow site data and reload.'
        : 'This phone did not let HealthOS open its secure storage. Unlock the phone and try again.'
    );
  }
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS);
  let response;
  let text;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      headers: { ...options.headers, 'X-Device-Key': deviceKey },
      signal: controller.signal,
    });
    text = await response.text();
  } catch (err) {
    // the message below is a guess for the user; the real cause helps whoever is developing
    if (__DEV__) console.log(`${path} failed:`, err);
    throw new Error(
      controller.signal.aborted
        ? 'The server took too long to answer. Try again.'
        : 'No connection to the HealthOS server. Check your internet and try again.'
    );
  } finally {
    clearTimeout(timer);
  }

  let body = null;
  try {
    body = text ? JSON.parse(text) : null;
  } catch {
    // not JSON: a proxy or hosting error page
  }
  if (!response.ok) {
    const error = new Error(
      body?.message ||
        (response.status >= 500
          ? 'The HealthOS server is not running. Try again later.'
          : `Request failed (${response.status}).`)
    );
    error.status = response.status;
    throw error;
  }
  return body;
}

const post = (path) => request(path, { method: 'POST' });
const remove = (path) => request(path, { method: 'DELETE' });

/** Already gone is what the user asked for: the answer to the first try may have been lost. */
const removeRecord = (path) =>
  remove(path).catch((err) => {
    if (err.status !== 404) throw err;
    return null;
  });

const postJson = (path, payload) =>
  request(path, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(payload) });

async function postForm(path, { image, ...fields }) {
  const form = new FormData();
  Object.entries(fields).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') form.append(key, String(value));
  });
  if (image) {
    const part = await photoPart(image);
    if (Platform.OS === 'web') form.append('image', part, image.fileName || 'scan.jpg');
    else form.append('image', part);
  }
  return request(path, { method: 'POST', body: form });
}

export const getHealth = () => request('/api/health');
export const getDashboard = () => request('/api/dashboard');

export const scanMedicine = ({ name, image }) => postForm('/api/medicine/scan', { name, image });
export const listMedicines = () => request('/api/medicine');
/** @param requestId the same when trying again, so the server logs the dose once */
export const logDose = (id, requestId) => post(`/api/medicine/${id}/taken?requestId=${requestId}`);
/** @param takenAt the dose to undo, so trying again cannot remove an earlier one */
export const undoDose = (id, takenAt) => remove(`/api/medicine/${id}/taken${takenAt ? `?takenAt=${encodeURIComponent(takenAt)}` : ''}`);
export const deleteMedicine = (id) => removeRecord(`/api/medicine/${id}`);

/** @param values the list returned by parseLabValues */
export const scanBlood = ({ values, image }) =>
  postForm('/api/blood/scan', { values: values.length ? valuesToJson(values) : undefined, image });
export const listBloodScans = () => request('/api/blood');
export const deleteBloodScan = (id) => removeRecord(`/api/blood/${id}`);

export const checkWater = ({ image, ...readings }) =>
  image ? postForm('/api/water/check', { ...readings, image }) : postJson('/api/water/check', readings);
export const listWaterChecks = () => request('/api/water');
export const deleteWaterCheck = (id) => removeRecord(`/api/water/${id}`);

export const sendChatMessage = (message) => postJson('/api/chat', { message });
export const getChatHistory = () => request('/api/chat');
export const clearChat = () => remove('/api/chat');

export const addSampleData = () => post('/api/me/sample-data');
export const deleteEverything = () => remove('/api/me');
