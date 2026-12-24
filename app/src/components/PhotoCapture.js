import { useState } from 'react';
import * as ImagePicker from 'expo-image-picker';
import { Image, StyleSheet, Text, View } from 'react-native';
import Icon from './Icon';
import Notice from './Notice';
import { SecondaryButton } from './Buttons';
import { colors, radii, spacing, tones, type } from '../theme';

// No cropping step: on iOS it forces a square, which cuts values off a full-page report.
const OPTIONS = { mediaTypes: ['images'], quality: 0.7 };

/** `available` is false when the server has no key for reading photos. */
export default function PhotoCapture({ image, onChange, tone, hint, available }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);

  const pick = async (fromCamera) => {
    setBusy(true);
    setError(null);
    try {
      if (fromCamera && !(await ImagePicker.requestCameraPermissionsAsync()).granted) {
        setError('HealthOS has no access to the camera. Allow it in your settings, or choose a photo instead.');
        return;
      }
      const result = await (fromCamera ? ImagePicker.launchCameraAsync(OPTIONS) : ImagePicker.launchImageLibraryAsync(OPTIONS));
      if (!result.canceled && result.assets?.[0]) onChange(result.assets[0]);
    } catch {
      setError('Could not open the photo. Try another one, or type the details instead.');
    } finally {
      setBusy(false);
    }
  };

  if (image) {
    return (
      <View style={styles.preview}>
        <Image source={{ uri: image.uri }} style={styles.image} resizeMode="contain" accessibilityLabel="Your photo" />
        <SecondaryButton label="Remove photo" onPress={() => onChange(null)} />
      </View>
    );
  }

  // after the preview, so a photo picked before the server answered can still be removed
  if (!available) {
    return <Notice body="This server is not set up to read photos yet. Type the details below instead." />;
  }

  return (
    <View style={[styles.dropzone, { borderColor: tones[tone].text, backgroundColor: colors.surfaceMuted }]}>
      <Icon name="camera" size={26} color={tones[tone].text} />
      <Text style={styles.hint}>{hint}</Text>
      <View style={styles.actions}>
        <View style={styles.action}>
          <SecondaryButton label="Take photo" onPress={() => pick(true)} disabled={busy} />
        </View>
        <View style={styles.action}>
          <SecondaryButton label="Choose photo" onPress={() => pick(false)} disabled={busy} />
        </View>
      </View>
      {error ? <Notice tone="error" body={error} /> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  dropzone: {
    borderWidth: 1,
    borderStyle: 'dashed',
    borderRadius: radii.lg,
    padding: spacing.xl,
    alignItems: 'center',
    gap: spacing.md,
  },
  hint: {
    ...type.body,
    color: colors.textSecondary,
    textAlign: 'center',
  },
  actions: {
    flexDirection: 'row',
    gap: 10,
    alignSelf: 'stretch',
  },
  action: {
    flex: 1,
  },
  preview: {
    gap: 10,
  },
  image: {
    width: '100%',
    height: 240,
    borderRadius: radii.lg,
    backgroundColor: colors.backgroundElevated,
  },
});
