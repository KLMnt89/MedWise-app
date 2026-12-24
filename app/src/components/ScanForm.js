import { StyleSheet, Text, TextInput } from 'react-native';
import { colors, radii, type } from '../theme';

export function FieldLabel({ children }) {
  return <Text style={styles.label}>{children}</Text>;
}

export function Input({ style, ...props }) {
  return <TextInput placeholderTextColor={colors.textMuted} style={[styles.input, style]} {...props} />;
}

export function Disclaimer({ children }) {
  return <Text style={styles.disclaimer}>{children}</Text>;
}

/** Where a result came from, in words a user can weigh. */
export function sourceLabel(result) {
  if (result.source === 'GEMINI') return 'Read by AI';
  if (result.source === 'EXA') return 'AI with web search';
  if (result.source === 'DEMO') return 'Sample';
  return 'Built-in check';
}

const styles = StyleSheet.create({
  label: {
    ...type.bodyMedium,
    color: colors.textPrimary,
    marginBottom: -8,
  },
  input: {
    minHeight: 50,
    backgroundColor: colors.surface,
    borderRadius: radii.md,
    borderWidth: 1,
    borderColor: colors.borderStrong,
    paddingHorizontal: 16,
    paddingVertical: 13,
    ...type.body,
    fontSize: 16, // smaller text makes iOS browsers zoom in on focus
    color: colors.textPrimary,
  },
  disclaimer: {
    ...type.caption,
    lineHeight: 19,
    color: colors.textMuted,
  },
});
