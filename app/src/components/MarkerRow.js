import { StyleSheet, Text, View } from 'react-native';
import Badge from './Badge';
import { amountLabel, isOutside, markerLabel, plainNumber, rangeLabel, statusBadge } from '../utils/labValues';
import { colors, radii, type } from '../theme';

/** Share of the bar's width given to the reference range; the rest shows how far outside a value is. */
const BAND_START = 25;
const BAND_WIDTH = 50;

function positionInPercent({ value, low, high }) {
  const number = plainNumber(value);
  if (!Number.isFinite(number) || low == null || high == null || high <= low) return null;
  const percent = BAND_START + ((number - low) / (high - low)) * BAND_WIDTH;
  return Math.min(97, Math.max(3, percent));
}

export default function MarkerRow({ marker }) {
  const badge = statusBadge(marker);
  const position = positionInPercent(marker);
  const range = rangeLabel(marker);
  return (
    <View style={styles.row}>
      <View style={styles.top}>
        <Text style={styles.name}>{markerLabel(marker.name)}</Text>
        <Text style={styles.amount}>{amountLabel(marker)}</Text>
        <Badge label={badge.label} tone={badge.tone} />
      </View>
      {position != null ? (
        <View style={styles.track} aria-hidden>
          <View style={styles.band} />
          <View style={[styles.dot, { left: `${position}%` }, isOutside(marker) && styles.dotOutside]} />
        </View>
      ) : null}
      {marker.note ? (
        <Text style={styles.note}>{marker.note}</Text>
      ) : range ? (
        <Text style={styles.note}>Reference: {range}</Text>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    backgroundColor: colors.surface,
    borderRadius: radii.md,
    padding: 14,
    gap: 10,
  },
  top: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: 10,
  },
  name: {
    flexGrow: 1,
    flexShrink: 1,
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  amount: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  track: {
    height: 6,
    borderRadius: 3,
    backgroundColor: 'rgba(255,255,255,0.1)',
    marginVertical: 4,
  },
  band: {
    position: 'absolute',
    top: 0,
    bottom: 0,
    left: `${BAND_START}%`,
    width: `${BAND_WIDTH}%`,
    borderRadius: 3,
    backgroundColor: 'rgba(32,227,178,0.45)',
  },
  dot: {
    position: 'absolute',
    top: -4,
    marginLeft: -7,
    width: 14,
    height: 14,
    borderRadius: 7,
    borderWidth: 2,
    borderColor: colors.background,
    backgroundColor: colors.textPrimary,
  },
  dotOutside: {
    backgroundColor: colors.blood,
  },
  note: {
    ...type.caption,
    lineHeight: 18,
    color: colors.textSecondary,
  },
});
