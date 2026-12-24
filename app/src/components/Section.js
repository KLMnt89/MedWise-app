import { StyleSheet, Text, View } from 'react-native';
import { colors, spacing, type } from '../theme';

export default function Section({ title, action, children }) {
  return (
    <View style={styles.section}>
      <View style={styles.header}>
        <Text accessibilityRole="header" aria-level={2} style={styles.title}>
          {title}
        </Text>
        {action}
      </View>
      {children}
    </View>
  );
}

const styles = StyleSheet.create({
  section: {
    marginTop: spacing.md,
    gap: spacing.md,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    minHeight: 32,
  },
  title: {
    ...type.title,
    color: colors.textPrimary,
  },
});
