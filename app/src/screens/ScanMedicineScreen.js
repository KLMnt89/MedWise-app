import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Badge from '../components/Badge';
import { PrimaryButton, SecondaryButton } from '../components/Buttons';
import Card from '../components/Card';
import MedicineRow from '../components/MedicineRow';
import Notice from '../components/Notice';
import PhotoCapture from '../components/PhotoCapture';
import { Disclaimer, FieldLabel, Input, sourceLabel } from '../components/ScanForm';
import ScanningOverlay from '../components/ScanningOverlay';
import Screen from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import { scanMedicine } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { usePhotoReading } from '../hooks/usePhotoReading';
import { colors, type } from '../theme';

export default function ScanMedicineScreen({ onBack }) {
  const [image, setImage] = useState(null);
  const [name, setName] = useState('');
  const [result, setResult] = useState(null);
  const { loading, error, run } = useAsync();
  const photoReading = usePhotoReading();
  const ready = Boolean(image || name.trim());

  const submit = async () => {
    const response = await run(() => scanMedicine({ name: name.trim(), image }));
    if (response) setResult(response);
  };

  const reset = () => {
    setResult(null);
    setImage(null);
    setName('');
  };

  if (result) {
    return (
      <Screen>
        <ScreenHeader title={result.name} subtitle="Added to your medicines" tone="medicine" onBack={onBack} />
        <Card style={styles.card}>
          <MedicineRow medicine={result} onChanged={setResult} />
        </Card>
        <Card style={styles.card}>
          <View style={styles.badge}>
            <Badge label={sourceLabel(result)} />
          </View>
          <Row label="What it is for" value={result.purpose} />
          <Row label="Dose" value={result.dose} />
          <Row label="How often" value={result.frequency} />
          <Row label="Taking it" value={result.waterIntakeNote} />
          {result.explanation ? <Text style={styles.explanation}>{result.explanation}</Text> : null}
        </Card>
        <PrimaryButton label="Done" tone="medicine" onPress={onBack} />
        <SecondaryButton label="Add another medicine" onPress={reset} />
        <Disclaimer>{result.disclaimer}</Disclaimer>
      </Screen>
    );
  }

  return (
    <Screen>
      <ScanningOverlay
        visible={loading}
        imageUri={image?.uri}
        tone="medicine"
        steps={[image ? 'Reading the label…' : 'Looking up the medicine…', 'Still working, this can take a moment…']}
      />
      <ScreenHeader title="Add a medicine" subtitle="Type its name or photograph the label" tone="medicine" onBack={onBack} />
      <PhotoCapture
        image={image}
        onChange={setImage}
        tone="medicine"
        available={photoReading}
        hint="Photograph the box or label with the name in focus."
      />
      <FieldLabel>Name</FieldLabel>
      <Input
        accessibilityLabel="Medicine name"
        value={name}
        onChangeText={setName}
        placeholder="Paracetamol 500 mg"
        maxLength={200}
        // a keyboard must never "fix" the name of a medicine
        autoCorrect={false}
        spellCheck={false}
        returnKeyType="done"
        onSubmitEditing={() => ready && submit()}
      />
      {error ? <Notice tone="error" body={error} /> : null}
      <PrimaryButton label="Add medicine" onPress={submit} disabled={!ready} loading={loading} tone="medicine" />
    </Screen>
  );
}

function Row({ label, value }) {
  if (!value) return null;
  return (
    <View>
      <Text style={styles.label}>{label}</Text>
      <Text style={styles.value}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    gap: 14,
  },
  badge: {
    flexDirection: 'row',
  },
  label: {
    ...type.caption,
    color: colors.textMuted,
  },
  value: {
    marginTop: 2,
    ...type.body,
    lineHeight: 22,
    color: colors.textPrimary,
  },
  explanation: {
    ...type.body,
    lineHeight: 22,
    color: colors.textSecondary,
  },
});
