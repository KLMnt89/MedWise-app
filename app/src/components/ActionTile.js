import { Pressable, StyleSheet, Text } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import Icon from './Icon';
import { CATEGORY_ICON } from '../constants/icons';
import { colors, radii, shadow, tones, type } from '../theme';

export default function ActionTile({ label, sublabel, tone, onPress }) {
  const icon = CATEGORY_ICON[tone];
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${label}. ${sublabel}`}
      onPress={onPress}
      style={({ pressed }) => [styles.tile, pressed && styles.pressed]}
    >
      <LinearGradient colors={tones[tone].gradient} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={styles.icon}>
        <Icon family={icon.family} name={icon.name} size={20} />
      </LinearGradient>
      <Text style={styles.label}>{label}</Text>
      <Text style={styles.sublabel}>{sublabel}</Text>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  tile: {
    flexBasis: '45%',
    flexGrow: 1,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.lg,
    padding: 16,
    ...shadow.soft,
  },
  pressed: {
    opacity: 0.85,
    transform: [{ scale: 0.98 }],
  },
  icon: {
    width: 44,
    height: 44,
    borderRadius: radii.md,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 12,
  },
  label: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  sublabel: {
    marginTop: 2,
    ...type.caption,
    color: colors.textSecondary,
  },
});
