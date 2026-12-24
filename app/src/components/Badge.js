import { StyleSheet, Text, View } from 'react-native';
import { colors, radii, type } from '../theme';

const TONES = {
  neutral: { bg: 'rgba(255,255,255,0.1)', fg: colors.textSecondary },
  success: { bg: colors.successSoft, fg: colors.successDark },
  warning: { bg: colors.warningSoft, fg: colors.warningDark },
  danger: { bg: colors.dangerSoft, fg: colors.bloodDark },
};

export default function Badge({ label, tone = 'neutral' }) {
  const palette = TONES[tone];
  return (
    <View style={[styles.wrap, { backgroundColor: palette.bg }]}>
      <Text style={[styles.text, { color: palette.fg }]}>{label}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: radii.pill,
  },
  text: {
    ...type.caption,
  },
});
