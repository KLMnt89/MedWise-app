import { useRef, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import Icon from './Icon';
import Notice from './Notice';
import { IconButton, TextButton } from './Buttons';
import { deleteMedicine, listMedicines, logDose, undoDose } from '../api/client';
import { confirm } from '../utils/confirm';
import { doseStatus, dosesToday } from '../utils/medicines';
import { colors, radii, type } from '../theme';

const RETRY_MS = 10 * 60 * 1000;

/** One medicine with its dose log. `onChanged` gets the updated medicine, or null once deleted. */
export default function MedicineRow({ medicine, onChanged, canDelete = false }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const unanswered = useRef(null); // a dose the server may or may not have saved
  const taken = dosesToday(medicine).length > 0;

  const run = async (task) => {
    setBusy(true);
    setError(null);
    try {
      onChanged(await task());
      unanswered.current = null;
    } catch (err) {
      setError(err.message);
      // the change may have been saved and only the answer lost
      const saved = await listMedicines().catch(() => null);
      const current = saved?.find((item) => item.id === medicine.id);
      if (saved && !current) {
        // deleted, perhaps on another screen
        setError(null);
        setBusy(false);
        onChanged(null);
        return;
      }
      if (current) {
        if (current.lastTakenAt !== medicine.lastTakenAt) {
          // it was saved after all; otherwise it may still arrive, so the next try keeps the same id
          unanswered.current = null;
          setError(null);
        }
        onChanged(current);
      }
    }
    setBusy(false);
  };

  const log = () => {
    if (!unanswered.current || Date.now() - unanswered.current.time > RETRY_MS) {
      unanswered.current = { time: Date.now(), id: `${Date.now()}-${Math.random().toString(36).slice(2, 12)}` };
    }
    const { id } = unanswered.current;
    return run(() => logDose(medicine.id, id));
  };

  const remove = async () => {
    if (await confirm(`Delete ${medicine.name}?`, 'Its dose log is deleted too. This cannot be undone.')) {
      run(() => deleteMedicine(medicine.id));
    }
  };

  return (
    <View style={styles.wrap}>
      <View style={styles.row}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={taken ? `Log another dose of ${medicine.name}` : `Log a dose of ${medicine.name}`}
          disabled={busy}
          onPress={log}
          style={({ pressed }) => [styles.check, taken && styles.checkDone, { opacity: busy ? 0.4 : pressed ? 0.7 : 1 }]}
        >
          <Icon name={taken ? 'check' : 'plus'} size={20} color={taken ? '#06281F' : colors.medicineDark} />
        </Pressable>
        <View style={styles.text}>
          <Text style={styles.name}>{medicine.name}</Text>
          <Text style={styles.status} accessibilityLiveRegion="polite">
            {doseStatus(medicine)}
          </Text>
        </View>
        {taken ? (
          <TextButton
            label="Undo"
            tone="medicine"
            accessibilityLabel={`Undo the last dose of ${medicine.name}`}
            disabled={busy}
            onPress={() => run(() => undoDose(medicine.id, medicine.lastTakenAt))}
          />
        ) : null}
        {canDelete ? <IconButton icon="trash-2" label={`Delete ${medicine.name}`} onPress={remove} disabled={busy} /> : null}
      </View>
      {error ? <Notice tone="error" body={error} /> : null}
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    gap: 8,
  },
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  check: {
    width: 44,
    height: 44,
    borderRadius: radii.md,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: colors.medicineSoft,
  },
  checkDone: {
    backgroundColor: colors.success,
  },
  text: {
    flex: 1,
  },
  name: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  status: {
    marginTop: 1,
    ...type.caption,
    color: colors.textSecondary,
  },
});
