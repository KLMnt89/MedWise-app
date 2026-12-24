import { ActivityIndicator, Pressable, StyleSheet, Text } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import Icon from './Icon';
import { buttonGradients, colors, radii, tones, type } from '../theme';

export function PrimaryButton({ label, onPress, disabled, loading, tone = 'primary' }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityState={{ disabled: Boolean(disabled || loading), busy: Boolean(loading) }}
      accessibilityLabel={label}
      onPress={onPress}
      disabled={disabled || loading}
      style={({ pressed }) => [styles.stretch, { opacity: disabled ? 0.45 : pressed ? 0.88 : 1 }]}
    >
      <LinearGradient colors={buttonGradients[tone]} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={styles.primary}>
        {loading ? <ActivityIndicator color={colors.textOnPrimary} /> : <Text style={[styles.primaryText, tone === 'light' && { color: colors.navy }]}>{label}</Text>}
      </LinearGradient>
    </Pressable>
  );
}

export function SecondaryButton({ label, onPress, disabled, danger }) {
  return (
    <Pressable
      accessibilityRole="button"
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [styles.secondary, { opacity: disabled ? 0.45 : pressed ? 0.7 : 1 }]}
    >
      <Text style={[styles.secondaryText, danger && { color: colors.bloodDark }]}>{label}</Text>
    </Pressable>
  );
}

export function TextButton({ label, onPress, disabled, tone = 'primary', accessibilityLabel }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      onPress={onPress}
      disabled={disabled}
      hitSlop={6}
      style={({ pressed }) => [styles.text, { opacity: disabled ? 0.45 : pressed ? 0.6 : 1 }]}
    >
      <Text style={[type.bodyMedium, { color: tones[tone].text }]}>{label}</Text>
    </Pressable>
  );
}

export function IconButton({ icon, label, onPress, disabled, color = colors.textSecondary }) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      disabled={disabled}
      style={({ pressed }) => [styles.icon, { opacity: disabled ? 0.4 : pressed ? 0.6 : 1 }]}
    >
      <Icon name={icon} size={18} color={color} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  stretch: {
    alignSelf: 'stretch',
  },
  primary: {
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 52,
    paddingHorizontal: 16,
    paddingVertical: 10,
    borderRadius: radii.md,
  },
  primaryText: {
    color: colors.textOnPrimary,
    ...type.subtitle,
    textAlign: 'center',
  },
  secondary: {
    alignSelf: 'stretch',
    alignItems: 'center',
    justifyContent: 'center',
    minHeight: 48,
    paddingHorizontal: 16,
    paddingVertical: 10,
    borderRadius: radii.md,
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
  },
  secondaryText: {
    color: colors.textPrimary,
    ...type.bodyMedium,
    textAlign: 'center',
  },
  text: {
    minHeight: 32,
    justifyContent: 'center',
  },
  icon: {
    width: 44,
    height: 44,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
