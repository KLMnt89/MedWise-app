import { Pressable, StyleSheet, Text, View } from 'react-native';
import Icon from './Icon';
import { colors, radii, tones, type } from '../theme';

export default function ScreenHeader({ title, subtitle, onBack, tone = 'primary' }) {
  return (
    <View style={styles.row}>
      {onBack ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Back"
          onPress={onBack}
          style={({ pressed }) => [styles.back, { backgroundColor: tones[tone].soft, opacity: pressed ? 0.7 : 1 }]}
        >
          <Icon name="chevron-left" size={22} color={tones[tone].text} />
        </Pressable>
      ) : null}
      <View style={styles.text}>
        <Text accessibilityRole="header" aria-level={1} style={onBack ? styles.title : styles.display}>
          {title}
        </Text>
        {subtitle ? <Text style={styles.subtitle}>{subtitle}</Text> : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  back: {
    width: 44,
    height: 44,
    borderRadius: radii.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  text: {
    flex: 1,
  },
  title: {
    ...type.title,
    color: colors.textPrimary,
  },
  display: {
    ...type.display,
    color: colors.textPrimary,
  },
  subtitle: {
    marginTop: 2,
    ...type.body,
    color: colors.textSecondary,
  },
});
