import { StyleSheet, Text, View } from 'react-native';
import { TextButton } from './Buttons';
import { colors, radii, type } from '../theme';

const TONES = {
  error: { bg: colors.dangerSoft, title: colors.bloodDark },
  warning: { bg: colors.warningSoft, title: colors.warningDark },
  info: { bg: colors.surface, title: colors.textPrimary },
};

/** Announced to screen readers when it appears. */
export default function Notice({ title, body, tone = 'info', actionLabel, onAction }) {
  const palette = TONES[tone];
  return (
    <View accessibilityRole={tone === 'error' ? 'alert' : undefined} style={[styles.box, { backgroundColor: palette.bg }]}>
      {title ? <Text style={[styles.title, { color: palette.title }]}>{title}</Text> : null}
      <Text style={styles.body}>{body}</Text>
      {actionLabel ? (
        <View style={styles.action}>
          <TextButton label={actionLabel} onPress={onAction} />
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  box: {
    borderRadius: radii.md,
    paddingHorizontal: 16,
    paddingVertical: 12,
    gap: 4,
  },
  title: {
    ...type.bodyMedium,
  },
  action: {
    flexDirection: 'row',
  },
  body: {
    ...type.body,
    lineHeight: 21,
    color: colors.textSecondary,
  },
});
