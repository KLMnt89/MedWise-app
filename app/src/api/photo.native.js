import { File } from 'expo-file-system';

/** Phones: Expo's fetch reads files through this class and rejects React Native's { uri, name, type }. */
export async function photoPart(image) {
  return new File(image.uri);
}
