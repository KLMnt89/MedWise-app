import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Badge from '../components/Badge';
import { PrimaryButton, SecondaryButton } from '../components/Buttons';
import Card from '../components/Card';
import Notice from '../components/Notice';
import PhotoCapture from '../components/PhotoCapture';
import { Disclaimer, Input, sourceLabel } from '../components/ScanForm';
import ScanningOverlay from '../components/ScanningOverlay';
import Screen from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import { checkWater } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { usePhotoReading } from '../hooks/usePhotoReading';
import { readingsLabel, toReading, verdictBadge } from '../utils/water';
import { colors, type } from '../theme';

const FIELDS = [
  { key: 'ph', label: 'pH', placeholder: '7.2', usual: 'Usually 6.5–8.5', max: 14 },
  { key: 'tds', label: 'TDS (ppm)', placeholder: '120', usual: 'Usually up to 500', max: 10000 },
  { key: 'chlorine', label: 'Chlorine (mg/L)', placeholder: '0.5', usual: 'Usually up to 4', max: 20 },
];
const EMPTY = { ph: '', tds: '', chlorine: '' };

export default function CheckWaterScreen({ onBack }) {
  const [image, setImage] = useState(null);
  const [form, setForm] = useState(EMPTY);
  const [result, setResult] = useState(null);
  const { loading, error, run } = useAsync();
  const photoReading = usePhotoReading();

  const readings = Object.fromEntries(FIELDS.map(({ key, max }) => [key, toReading(form[key], max)]));
  const given = Object.values(readings).filter((value) => value !== undefined);
  const valid = given.every((value) => !Number.isNaN(value));
  const ready = valid && Boolean(image || given.length);

  const submit = async () => {
    const response = await run(() => checkWater({ ...readings, image: given.length ? null : image }));
    if (response) setResult(response);
  };

  const reset = () => {
    setResult(null);
    setImage(null);
    setForm(EMPTY);
  };

  if (result) {
    const badge = verdictBadge(result.verdict);
    return (
      <Screen>
        <ScreenHeader title="Water check" subtitle="Saved to your history" tone="water" onBack={onBack} />
        <Card style={styles.card}>
          <View style={styles.badges}>
            <Badge label={badge.label} tone={badge.tone} />
            <Badge label={sourceLabel(result)} />
          </View>
          <Text style={styles.readings}>{readingsLabel(result)}</Text>
          <Text style={styles.explanation}>{result.explanation}</Text>
        </Card>
        <PrimaryButton label="Done" tone="water" onPress={onBack} />
        <SecondaryButton label="Check again" onPress={reset} />
        <Disclaimer>{result.disclaimer}</Disclaimer>
      </Screen>
    );
  }

  return (
    <Screen>
      <ScanningOverlay
        visible={loading}
        imageUri={given.length ? undefined : image?.uri}
        tone="water"
        steps={[given.length ? 'Comparing with usual ranges…' : 'Looking at the photo…', 'Still working, this can take a moment…']}
      />
      <ScreenHeader title="Check water" subtitle="Enter what your strip or meter shows" tone="water" onBack={onBack} />
      <Card style={styles.card}>
        {FIELDS.map((field) => {
          const invalid = Number.isNaN(readings[field.key]);
          return (
            <View key={field.key} style={styles.field}>
              <View style={styles.fieldText}>
                <Text style={styles.fieldLabel}>{field.label}</Text>
                <Text style={[styles.fieldHint, invalid && styles.fieldError]}>
                  {invalid ? `Enter a number from 0 to ${field.max}${/[.,]\d{3}$/.test(form[field.key].trim()) ? ', without a comma or dot for thousands' : ''}` : field.usual}
                </Text>
              </View>
              <Input
                accessibilityLabel={field.label}
                value={form[field.key]}
                onChangeText={(text) => setForm((current) => ({ ...current, [field.key]: text }))}
                placeholder={field.placeholder}
                keyboardType="decimal-pad"
                style={styles.fieldInput}
              />
            </View>
          );
        })}
        <Text style={styles.fieldHint}>Leave out anything you did not measure.</Text>
      </Card>
      {given.length ? null : (
        <PhotoCapture
          image={image}
          onChange={setImage}
          tone="water"
          available={photoReading}
          hint="No strip? A photo can show visible problems, but it cannot show that water is safe."
        />
      )}
      {error ? <Notice tone="error" body={error} /> : null}
      <PrimaryButton label="Check water" onPress={submit} disabled={!ready} loading={loading} tone="water" />
    </Screen>
  );
}

const styles = StyleSheet.create({
  card: {
    gap: 16,
  },
  field: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  fieldText: {
    flex: 1,
  },
  fieldLabel: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  fieldHint: {
    marginTop: 2,
    ...type.caption,
    color: colors.textSecondary,
  },
  fieldError: {
    color: colors.bloodDark,
  },
  fieldInput: {
    width: 120,
    textAlign: 'right',
  },
  badges: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  readings: {
    ...type.subtitle,
    color: colors.textPrimary,
  },
  explanation: {
    ...type.body,
    lineHeight: 22,
    color: colors.textSecondary,
  },
});
