import { useMemo, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Badge from '../components/Badge';
import { PrimaryButton, SecondaryButton } from '../components/Buttons';
import Card from '../components/Card';
import MarkerRow from '../components/MarkerRow';
import Notice from '../components/Notice';
import PhotoCapture from '../components/PhotoCapture';
import { Disclaimer, FieldLabel, Input, sourceLabel } from '../components/ScanForm';
import ScanningOverlay from '../components/ScanningOverlay';
import Screen from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import { deleteBloodScan, scanBlood } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { usePhotoReading } from '../hooks/usePhotoReading';
import { amountLabel, markerLabel, parseLabValues, replacesReport, unreadParts } from '../utils/labValues';
import { colors, radii, type } from '../theme';

export default function ScanBloodScreen({ onBack, onOpen }) {
  const [image, setImage] = useState(null);
  const [text, setText] = useState('');
  const [result, setResult] = useState(null);
  const [correcting, setCorrecting] = useState(null); // the saved report being corrected
  const [keptOld, setKeptOld] = useState(false);
  const { loading, error, run } = useAsync();
  const photoReading = usePhotoReading();
  const values = useMemo(() => parseLabValues(text), [text]);
  const unread = useMemo(() => unreadParts(text), [text]);
  const unclear = values.find((value) => value.value === null);

  const submit = async () => {
    const response = await run(async () => {
      const saved = await scanBlood({ values, image });
      const replaces = correcting && replacesReport(saved, correcting);
      // if this fails the old one can be deleted in History
      if (replaces) await deleteBloodScan(correcting.id).catch(() => {});
      setKeptOld(Boolean(correcting) && !replaces);
      return saved;
    });
    if (response) {
      setResult(response);
      setCorrecting(null);
    }
  };

  // the typed text and photo stay, so a missing unit or misread value is quick to fix
  const correct = () => {
    setCorrecting(result);
    setResult(null);
  };

  if (result) {
    return (
      <Screen>
        <ScreenHeader title="Blood report" subtitle="Saved to your history" tone="blood" onBack={onBack} />
        {keptOld ? (
          <Notice
            tone="warning"
            title="Your earlier report was kept"
            body="It has values read from the photo that this one does not. Delete it in History if you don't need it."
          />
        ) : null}
        <Card style={styles.summary}>
          <View style={styles.badge}>
            <Badge label={sourceLabel(result)} />
          </View>
          <Text style={styles.summaryText}>{result.summary}</Text>
          {(result.recommendations ?? []).map((item) => (
            <Text key={item} style={styles.recommendation}>
              {item}
            </Text>
          ))}
        </Card>
        {result.flaggedValues.map((marker, index) => (
          <MarkerRow key={`${marker.name}-${index}`} marker={marker} />
        ))}
        <PrimaryButton label="Prepare summary for a clinician" tone="blood" onPress={() => onOpen('summary')} />
        <SecondaryButton label="Correct these values" onPress={correct} />
        <Disclaimer>{result.disclaimer}</Disclaimer>
      </Screen>
    );
  }

  return (
    <Screen>
      <ScanningOverlay
        visible={loading}
        imageUri={image?.uri}
        tone="blood"
        steps={[image ? 'Reading the report…' : 'Comparing with reference ranges…', 'Still working, this can take a moment…']}
      />
      <ScreenHeader title="Add a blood report" subtitle="Type the values or photograph the page" tone="blood" onBack={onBack} />
      <PhotoCapture
        image={image}
        onChange={setImage}
        tone="blood"
        available={photoReading}
        hint="Lay the report flat and make sure every number is readable."
      />
      <FieldLabel>Values, with their units</FieldLabel>
      <Input
        accessibilityLabel="Blood values with units"
        value={text}
        onChangeText={setText}
        placeholder={'Glucose 5.2 mmol/L\nVitamin D 30 ng/mL\nLDL 2.9 mmol/L'}
        multiline
        autoCorrect={false}
        style={styles.input}
      />
      {text.trim() ? (
        <View style={styles.found} accessibilityLiveRegion="polite">
          <Text style={styles.foundLabel}>
            {values.length ? 'Understood as:' : 'No values found yet. Write a name and a number, like “Glucose 5.2 mmol/L”.'}
          </Text>
          <View style={styles.chips}>
            {values.map((value, index) => (
              <View key={`${value.name}-${index}`} style={[styles.chip, (!value.unit || value.value === null) && styles.chipNoUnit]}>
                <Text style={styles.chipText}>
                  {markerLabel(value.name)} {amountLabel({ ...value, value: `${value.sign}${value.value ?? value.typed}` })}
                  {value.unit ? '' : ' (no unit)'}
                </Text>
              </View>
            ))}
          </View>
        </View>
      ) : null}
      {unread.length ? (
        <Notice
          tone="warning"
          title="Not understood, so not checked"
          body={`${unread.join('; ')}. Write a name, one number and its unit.`}
        />
      ) : null}
      {unclear ? (
        <Notice
          tone="error"
          body={`${markerLabel(unclear.name)} ${unclear.typed} can mean two numbers. Write ${unclear.typed.replace(',', '.')} or ${unclear.typed.replace(',', '')}.`}
        />
      ) : null}
      {error ? <Notice tone="error" body={error} /> : null}
      <PrimaryButton label="Check values" onPress={submit} disabled={Boolean(unclear) || (!image && !values.length)} loading={loading} tone="blood" />
    </Screen>
  );
}

const styles = StyleSheet.create({
  input: {
    minHeight: 148,
    lineHeight: 24,
    textAlignVertical: 'top',
  },
  found: {
    gap: 8,
  },
  foundLabel: {
    ...type.caption,
    color: colors.textSecondary,
  },
  chips: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  chip: {
    borderRadius: radii.sm,
    paddingHorizontal: 10,
    paddingVertical: 6,
    backgroundColor: colors.successSoft,
  },
  chipNoUnit: {
    backgroundColor: colors.warningSoft,
  },
  chipText: {
    ...type.caption,
    color: colors.textPrimary,
  },
  summary: {
    gap: 10,
  },
  badge: {
    flexDirection: 'row',
  },
  summaryText: {
    ...type.subtitle,
    lineHeight: 23,
    color: colors.textPrimary,
  },
  recommendation: {
    ...type.body,
    lineHeight: 22,
    color: colors.textSecondary,
  },
});
