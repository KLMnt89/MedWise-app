import { useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import Svg, { Circle, Line, Polyline, Rect } from 'react-native-svg';
import Card from './Card';
import { formatDate } from '../utils/dates';
import { markerLabel, rangeLabel, statusBadge } from '../utils/labValues';
import { colors, type } from '../theme';

const HEIGHT = 120;
const PAD_X = 14;
const PAD_Y = 12;
const SURFACE = '#151A26'; // the card colour as an opaque value, for the ring around each point

/** One marker over time against its reference range. Select a point to read it; the latest is selected first. */
export default function TrendChart({ trend }) {
  const { points, low, high, unit } = trend;
  const [width, setWidth] = useState(0);
  const [selected, setSelected] = useState(null);
  const index = Math.min(selected ?? points.length - 1, points.length - 1);
  const current = points[index];

  const known = [...points.map((point) => point.value), low, high].filter((value) => value != null);
  const min = Math.min(...known);
  const max = Math.max(...known);
  const margin = (max - min || Math.abs(max) || 1) * 0.12;
  const y = (value) => PAD_Y + (1 - (value - (min - margin)) / (max - min + 2 * margin)) * (HEIGHT - 2 * PAD_Y);

  // spaced by date, so a long gap between tests looks like one
  const first = new Date(points[0].time).getTime();
  const span = new Date(points[points.length - 1].time).getTime() - first;
  const x = (point, i) =>
    PAD_X + (span > 0 ? (new Date(point.time).getTime() - first) / span : i / (points.length - 1)) * (width - 2 * PAD_X);

  const bandTop = high == null ? 0 : y(high);
  const bandBottom = low == null ? HEIGHT : y(low);

  return (
    <Card style={styles.card}>
      <View style={styles.header}>
        <Text style={styles.name}>{markerLabel(trend.name)}</Text>
        <Text style={styles.value} accessibilityLiveRegion="polite">
          {current.value} {unit}
        </Text>
      </View>
      <Text style={styles.detail}>
        {formatDate(current.time)} · {statusBadge(current).label}
        {rangeLabel(trend) ? ` · Reference ${rangeLabel(trend)}` : ''}
      </Text>

      <View style={styles.plot} onLayout={(event) => setWidth(event.nativeEvent.layout.width)}>
        {width > 0 ? (
          <>
            <Svg width={width} height={HEIGHT} aria-hidden>
              {low != null || high != null ? (
                <Rect x={0} y={bandTop} width={width} height={Math.max(0, bandBottom - bandTop)} fill={colors.success} fillOpacity={0.1} />
              ) : null}
              {[low, high].map((bound, i) =>
                bound == null ? null : (
                  <Line key={i} x1={0} x2={width} y1={y(bound)} y2={y(bound)} stroke={colors.textMuted} strokeWidth={1} strokeDasharray="6 4" />
                )
              )}
              <Line x1={x(current, index)} x2={x(current, index)} y1={0} y2={HEIGHT} stroke={colors.borderStrong} strokeWidth={1} />
              <Polyline
                points={points.map((point, i) => `${x(point, i)},${y(point.value)}`).join(' ')}
                fill="none"
                stroke={colors.blood}
                strokeWidth={2}
                strokeLinejoin="round"
                strokeLinecap="round"
              />
              {points.map((point, i) => (
                <Circle key={point.time} cx={x(point, i)} cy={y(point.value)} r={i === index ? 7 : 5} fill={colors.blood} stroke={SURFACE} strokeWidth={2} />
              ))}
            </Svg>
            {points.map((point, i) => (
              <Pressable
                key={point.time}
                accessibilityRole="button"
                accessibilityLabel={`${formatDate(point.time)}: ${point.value} ${unit}, ${statusBadge(point).label}`}
                onPress={() => setSelected(i)}
                onHoverIn={() => setSelected(i)}
                onFocus={() => setSelected(i)}
                style={[styles.target, targetBounds(points.map(x), i, width)]}
              />
            ))}
          </>
        ) : null}
      </View>
      <View style={styles.axis}>
        <Text style={styles.axisText}>{formatDate(points[0].time)}</Text>
        <Text style={styles.axisText}>{formatDate(points[points.length - 1].time)}</Text>
      </View>
    </Card>
  );
}

/** Each point owns the strip up to halfway to its neighbours, which is easier to hit than the dot. */
function targetBounds(positions, i, width) {
  const left = i === 0 ? 0 : (positions[i - 1] + positions[i]) / 2;
  const right = i === positions.length - 1 ? width : (positions[i] + positions[i + 1]) / 2;
  return { left, width: Math.max(0, right - left) };
}

const styles = StyleSheet.create({
  card: {
    gap: 6,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: 12,
  },
  name: {
    flexShrink: 1,
    ...type.subtitle,
    color: colors.textPrimary,
  },
  value: {
    ...type.title,
    color: colors.textPrimary,
  },
  detail: {
    ...type.caption,
    color: colors.textSecondary,
  },
  plot: {
    height: HEIGHT,
    marginTop: 8,
  },
  target: {
    position: 'absolute',
    top: 0,
    bottom: 0,
  },
  axis: {
    flexDirection: 'row',
    justifyContent: 'space-between',
  },
  axisText: {
    ...type.caption,
    color: colors.textMuted,
  },
});
