import { useState } from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import { LinearGradient } from 'expo-linear-gradient';
import ActionTile from '../components/ActionTile';
import Badge from '../components/Badge';
import { PrimaryButton, SecondaryButton, TextButton } from '../components/Buttons';
import Card from '../components/Card';
import Logo from '../components/Logo';
import MedicineRow from '../components/MedicineRow';
import Notice from '../components/Notice';
import ScoreRing from '../components/ScoreRing';
import Screen from '../components/Screen';
import Section from '../components/Section';
import { addSampleData, getDashboard } from '../api/client';
import { useAsync } from '../hooks/useAsync';
import { useLoad } from '../hooks/useLoad';
import { formatDay } from '../utils/dates';
import { reportBadge } from '../utils/labValues';
import { readingsLabel, verdictBadge } from '../utils/water';
import { colors, fonts, spacing, type } from '../theme';

function greeting() {
  const hour = new Date().getHours();
  if (hour >= 5 && hour < 12) return 'Good morning';
  if (hour >= 12 && hour < 18) return 'Good afternoon';
  return 'Good evening';
}

export default function HomeScreen({ onOpen }) {
  const { data, setData, error, loading, reload, refresh, refreshing } = useLoad(getDashboard);
  const sample = useAsync();

  const updateMedicine = (updated) =>
    updated
      ? setData((current) => ({ ...current, medicines: current.medicines.map((m) => (m.id === updated.id ? updated : m)) }))
      : reload();

  const trySample = () =>
    sample.run(async () => {
      try {
        await addSampleData();
      } catch (err) {
        // it may have been added and only the answer lost
        const now = await getDashboard().catch(() => null);
        if (!now?.hasData) throw err;
      }
      await reload();
    });

  return (
    <Screen tabBar refreshing={refreshing} onRefresh={refresh}>
      <View style={styles.brand}>
        <Logo size={32} />
        <Text style={styles.brandName}>HealthOS</Text>
      </View>
      <Text accessibilityRole="header" aria-level={1} style={styles.greeting}>
        {greeting()}
      </Text>

      {loading ? <ActivityIndicator color={colors.primaryDark} style={styles.loading} accessibilityLabel="Loading" /> : null}
      {error ? <Notice tone="error" title="Can't load your data" body={error} actionLabel="Try again" onAction={refresh} /> : null}

      {data ? (
        <>
          <NextStep step={data.nextStep} onOpen={onOpen} />
          {!data.hasData ? (
            <View style={styles.sample}>
              <SecondaryButton
                label={sample.loading ? 'Adding…' : 'Look around with sample data'}
                onPress={trySample}
                disabled={sample.loading}
              />
              <Text style={styles.sampleHint}>It disappears when you add something of your own.</Text>
              {sample.error ? <Notice tone="error" body={sample.error} /> : null}
            </View>
          ) : (
            <Score score={data.healthScore} factors={data.scoreFactors} />
          )}

          {data.medicines.length ? (
            <Section
              title="Medicines today"
              action={data.medicines.length > 4 ? <TextButton label="See all" onPress={() => onOpen('history')} /> : null}
            >
              <Card style={styles.medicines}>
                {data.medicines.slice(0, 4).map((medicine) => (
                  <MedicineRow key={medicine.id} medicine={medicine} onChanged={updateMedicine} />
                ))}
              </Card>
            </Section>
          ) : null}
        </>
      ) : null}

      <Section title="Add something new">
        <View style={styles.grid}>
          <ActionTile label="Medicine" sublabel="Name or photo" tone="medicine" onPress={() => onOpen('medicine')} />
          <ActionTile label="Blood report" sublabel="Values or photo" tone="blood" onPress={() => onOpen('blood')} />
          <ActionTile label="Water check" sublabel="Strip or photo" tone="water" onPress={() => onOpen('water')} />
          <ActionTile label="Ask a question" sublabel="Health assistant" tone="assistant" onPress={() => onOpen('chat')} />
        </View>
      </Section>

      {data?.latestBlood || data?.latestWater ? (
        <Section title="Latest results">
          <Card style={styles.latest}>
            {data.latestBlood ? <LatestBlood report={data.latestBlood} /> : null}
            {data.latestWater ? (
              <LatestRow
                title="Water"
                detail={`${formatDay(data.latestWater.createdAt)} · ${readingsLabel(data.latestWater)}`}
                badge={verdictBadge(data.latestWater.verdict)}
              />
            ) : null}
          </Card>
        </Section>
      ) : null}

      <Text style={styles.disclaimer}>
        HealthOS gives general information. It does not diagnose and does not replace a doctor or pharmacist.
      </Text>
    </Screen>
  );
}

function NextStep({ step, onOpen }) {
  return (
    <LinearGradient colors={['#1C3F8F', '#0F5C63']} start={{ x: 0, y: 0 }} end={{ x: 1, y: 1 }} style={styles.next}>
      <Text style={styles.nextLabel}>Your next step</Text>
      <Text accessibilityRole="header" aria-level={2} style={styles.nextTitle}>
        {step.title}
      </Text>
      <Text style={styles.nextBody}>{step.body}</Text>
      <PrimaryButton tone="light" label={step.actionLabel} onPress={() => onOpen(step.action)} />
    </LinearGradient>
  );
}

function Score({ score, factors }) {
  return (
    <Card style={styles.score}>
      <ScoreRing score={score} />
      <View style={styles.scoreText}>
        <Text style={styles.scoreTitle}>Check-in score</Text>
        {factors.length ? (
          factors.map((factor) => (
            <View key={factor.label} style={styles.factor}>
              <Text style={styles.factorPoints}>{String(factor.points).replace('-', '−')}</Text>
              <Text style={styles.factorLabel}>{factor.label}</Text>
            </View>
          ))
        ) : (
          <Text style={styles.factorLabel}>No value we could check is outside a general range.</Text>
        )}
        <Text style={styles.scoreNote}>A reminder based on your log, not a medical rating.</Text>
      </View>
    </Card>
  );
}

function LatestBlood({ report }) {
  const count = report.flaggedValues.length;
  return (
    <LatestRow
      title="Blood report"
      detail={`${formatDay(report.createdAt)} · ${count} ${count === 1 ? 'value' : 'values'}`}
      badge={reportBadge(report)}
    />
  );
}

function LatestRow({ title, detail, badge }) {
  return (
    <View style={styles.latestRow}>
      <View style={styles.latestText}>
        <Text style={styles.latestTitle}>{title}</Text>
        <Text style={styles.latestDetail}>{detail}</Text>
      </View>
      <Badge label={badge.label} tone={badge.tone} />
    </View>
  );
}

const styles = StyleSheet.create({
  brand: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  brandName: {
    ...type.subtitle,
    color: colors.textPrimary,
  },
  greeting: {
    ...type.display,
    color: colors.textPrimary,
  },
  loading: {
    paddingVertical: 80,
  },
  next: {
    borderRadius: 24,
    padding: spacing.xl,
    gap: spacing.md,
  },
  nextLabel: {
    ...type.caption,
    color: 'rgba(255,255,255,0.8)',
  },
  nextTitle: {
    fontSize: 23,
    lineHeight: 31,
    paddingBottom: 2, // Android clips the tail of "g" at large text sizes
    fontFamily: fonts.bold,
    letterSpacing: -0.4,
    color: '#FFFFFF',
  },
  nextBody: {
    ...type.body,
    lineHeight: 22,
    color: 'rgba(255,255,255,0.86)',
  },
  sampleHint: {
    ...type.caption,
    color: colors.textSecondary,
    textAlign: 'center',
  },
  sample: {
    gap: spacing.md,
  },
  score: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 18,
  },
  scoreText: {
    flex: 1,
    gap: 6,
  },
  scoreTitle: {
    ...type.subtitle,
    color: colors.textPrimary,
  },
  factor: {
    flexDirection: 'row',
    gap: 8,
  },
  factorPoints: {
    ...type.bodyMedium,
    minWidth: 28,
    color: colors.warningDark,
  },
  factorLabel: {
    flex: 1,
    ...type.body,
    color: colors.textPrimary,
  },
  scoreNote: {
    ...type.caption,
    color: colors.textMuted,
  },
  medicines: {
    gap: 16,
  },
  grid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 12,
  },
  latest: {
    gap: 18,
  },
  latestRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: 10,
  },
  latestText: {
    flexGrow: 1,
    flexShrink: 1,
  },
  latestTitle: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  latestDetail: {
    marginTop: 2,
    ...type.caption,
    color: colors.textSecondary,
  },
  disclaimer: {
    marginTop: spacing.md,
    ...type.caption,
    lineHeight: 19,
    color: colors.textMuted,
  },
});
