import { KeyboardAvoidingView, RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { colors, MAX_WIDTH, spacing } from '../theme';

/** Room the floating tab bar takes at the bottom, without the safe-area inset. */
export const TAB_BAR_SPACE = 104;

/** Android draws edge to edge and no longer shrinks the window, so both phone systems need the keyboard padding.
 *  Scrolling page: safe areas, one centred column on wide screens, optional pull to refresh. */
export default function Screen({ children, tabBar = false, refreshing = false, onRefresh }) {
  const insets = useSafeAreaInsets();
  return (
    <KeyboardAvoidingView style={styles.screen} behavior="padding">
      <ScrollView
        contentContainerStyle={{
          paddingTop: insets.top + spacing.xl,
          paddingBottom: insets.bottom + (tabBar ? TAB_BAR_SPACE : spacing.xl) + spacing.xl,
        }}
        keyboardShouldPersistTaps="handled"
        refreshControl={
          onRefresh ? <RefreshControl refreshing={refreshing} onRefresh={onRefresh} tintColor={colors.primaryDark} /> : undefined
        }
      >
        <View role="main" style={styles.column}>{children}</View>
      </ScrollView>
      {/* keeps scrolled text from showing through the clock and battery icons */}
      <View style={[styles.statusBar, { height: insets.top }]} />
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  screen: {
    flex: 1,
    backgroundColor: colors.background,
  },
  statusBar: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    backgroundColor: colors.background,
  },
  column: {
    width: '100%',
    maxWidth: MAX_WIDTH,
    alignSelf: 'center',
    paddingHorizontal: spacing.xl,
    gap: spacing.lg,
  },
});
