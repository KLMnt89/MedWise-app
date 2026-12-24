import { Pressable, StyleSheet, Text, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Icon from './Icon';
import { TAB_ICON } from '../constants/icons';
import { colors, fonts, gradients, MAX_WIDTH, radii, shadow } from '../theme';

const TABS = [
  { key: 'home', label: 'Home' },
  { key: 'history', label: 'History' },
  { key: 'chat', label: 'Chat' },
  { key: 'profile', label: 'Profile' },
];

export default function BottomTabBar({ active, onChange }) {
  const insets = useSafeAreaInsets();
  return (
    <View style={[styles.wrap, { bottom: Math.max(insets.bottom, 16) }]}>
      <View style={styles.bar} accessibilityRole="tablist">
        {TABS.map((tab) => {
          const isActive = tab.key === active;
          const icon = TAB_ICON[tab.key];
          return (
            <Pressable
              key={tab.key}
              accessibilityRole="tab"
              accessibilityLabel={tab.label}
              aria-selected={isActive}
              onPress={() => onChange(tab.key)}
              style={styles.item}
            >
              {isActive ? (
                <LinearGradient
                  colors={gradients.brand}
                  start={{ x: 0, y: 0 }}
                  end={{ x: 1, y: 1 }}
                  style={styles.iconWrapActive}
                >
                  <Icon family={icon.family} name={icon.name} size={17} color="#FFFFFF" />
                </LinearGradient>
              ) : (
                <View style={styles.iconWrap}>
                  <Icon family={icon.family} name={icon.name} size={17} color={colors.textMuted} />
                </View>
              )}
              <Text style={[styles.label, isActive && styles.labelActive]}>{tab.label}</Text>
            </Pressable>
          );
        })}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  wrap: {
    position: 'absolute',
    left: 0,
    right: 0,
    paddingHorizontal: 16,
    alignItems: 'center',
    pointerEvents: 'box-none',
  },
  bar: {
    width: '100%',
    maxWidth: MAX_WIDTH - 32,
    flexDirection: 'row',
    backgroundColor: colors.backgroundElevated,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.xl,
    paddingVertical: 10,
    paddingHorizontal: 8,
    ...shadow.card,
  },
  item: {
    flex: 1,
    alignItems: 'center',
    gap: 4,
    paddingVertical: 4,
  },
  iconWrap: {
    width: 34,
    height: 34,
    borderRadius: radii.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  iconWrapActive: {
    width: 34,
    height: 34,
    borderRadius: radii.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  label: {
    fontSize: 11,
    fontFamily: fonts.semiBold,
    color: colors.textMuted,
  },
  labelActive: {
    color: colors.primaryDark,
  },
});
