import { StyleSheet, Text, View } from 'react-native';
import Svg, { Circle } from 'react-native-svg';
import { useAnimatedValue, useReducedMotion } from '../hooks/useAnimatedValue';
import { colors, fonts, type } from '../theme';

export default function ScoreRing({ score, size = 104, strokeWidth = 10 }) {
  const reduced = useReducedMotion();
  const animated = useAnimatedValue(score, 800);
  const shown = reduced ? score : animated;
  const radius = (size - strokeWidth) / 2;
  const circumference = 2 * Math.PI * radius;
  const color = score >= 90 ? colors.success : score >= 50 ? colors.warning : colors.danger;

  return (
    <View accessible accessibilityRole="image" accessibilityLabel={`Check-in score ${score} out of 100`} style={{ width: size, height: size }}>
      <Svg width={size} height={size} style={{ transform: [{ rotate: '-90deg' }] }}>
        <Circle cx={size / 2} cy={size / 2} r={radius} stroke="rgba(255,255,255,0.1)" strokeWidth={strokeWidth} fill="none" />
        <Circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          stroke={color}
          strokeWidth={strokeWidth}
          strokeLinecap="round"
          strokeDasharray={`${circumference} ${circumference}`}
          strokeDashoffset={circumference * (1 - shown / 100)}
          fill="none"
        />
      </Svg>
      {/* the ring has a fixed size, so its text can only grow a little */}
      <View style={[StyleSheet.absoluteFill, styles.center]}>
        <Text maxFontSizeMultiplier={1.2} style={styles.score}>{Math.round(shown)}</Text>
        <Text maxFontSizeMultiplier={1.2} style={styles.max}>of 100</Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  center: {
    alignItems: 'center',
    justifyContent: 'center',
  },
  score: {
    fontSize: 30,
    lineHeight: 34,
    fontFamily: fonts.extraBold,
    color: colors.textPrimary,
  },
  max: {
    ...type.caption,
    color: colors.textMuted,
  },
});
