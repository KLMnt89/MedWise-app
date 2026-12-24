import { useMemo, useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';
import Badge from '../components/Badge';
import { IconButton, SecondaryButton, TextButton } from '../components/Buttons';
import Card from '../components/Card';
import HealthGraph from '../components/HealthGraph';
import Icon from '../components/Icon';
import MarkerRow from '../components/MarkerRow';
import MedicineRow from '../components/MedicineRow';
import Notice from '../components/Notice';
import Screen from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import Section from '../components/Section';
import TrendChart from '../components/TrendChart';
import { deleteBloodScan, deleteWaterCheck, getDashboard, listBloodScans, listWaterChecks } from '../api/client';
import { useLoad } from '../hooks/useLoad';
import { confirm } from '../utils/confirm';
import { formatDate, formatDay, formatTime } from '../utils/dates';
import { reportBadge, markerTrends } from '../utils/labValues';
import { doseStatus, dosesToday, lowerFirst } from '../utils/medicines';
import { readingsLabel, verdictBadge } from '../utils/water';
import { colors, radii, tones, type } from '../theme';

const PREVIEW = 5;

async function loadHistory() {
  const [dashboard, bloodScans, waterChecks] = await Promise.all([getDashboard(), listBloodScans(), listWaterChecks()]);
  return { dashboard, medicines: dashboard.medicines, bloodScans, waterChecks };
}

export default function HistoryScreen({ onOpen }) {
  const { data, setData, error, loading, reload, refresh, refreshing } = useLoad(loadHistory);
  const [deleteError, setDeleteError] = useState(null);
  const trends = useMemo(() => markerTrends(data?.bloodScans ?? []), [data]);

  const remove = async (what, task) => {
    if (!(await confirm(`Delete this ${what}?`, 'This cannot be undone.'))) return;
    setDeleteError(null);
    try {
      await task();
      await reload();
    } catch (err) {
      setDeleteError(err.message);
    }
  };

  const onMedicineChanged = (updated) => {
    if (!updated) {
      reload();
      return;
    }
    setData((current) => ({
      ...current,
      medicines: current.medicines.map((medicine) => (medicine.id === updated.id ? updated : medicine)),
    }));
  };

  return (
    <Screen tabBar refreshing={refreshing} onRefresh={refresh}>
      <ScreenHeader title="History" subtitle="Everything you logged, newest first" />
      {loading ? <ActivityIndicator color={colors.primaryDark} style={styles.loading} accessibilityLabel="Loading" /> : null}
      {error ? <Notice tone="error" title="Can't load your history" body={error} actionLabel="Try again" onAction={refresh} /> : null}
      {deleteError ? <Notice tone="error" body={deleteError} /> : null}

      {data && !data.dashboard.hasData ? (
        <Card style={styles.empty}>
          <Text style={styles.emptyTitle}>Nothing logged yet</Text>
          <Text style={styles.body}>Medicines, blood reports and water checks appear here once you add them.</Text>
          <SecondaryButton label="Add a medicine" onPress={() => onOpen('medicine')} />
          <SecondaryButton label="Add a blood report" onPress={() => onOpen('blood')} />
        </Card>
      ) : null}

      {data?.dashboard.hasData ? (
        <>
          <SecondaryButton label="Prepare summary for a clinician" onPress={() => onOpen('summary')} />

          <Section title="At a glance">
            <Card>
              <HealthGraph score={data.dashboard.healthScore} nodes={graphNodes(data)} size={220} />
            </Card>
          </Section>

          {trends.length ? (
            <Section title="Blood trends">
              {trends.map((trend) => (
                <TrendChart key={trend.key} trend={trend} />
              ))}
            </Section>
          ) : null}

          <Section title="Medicines" action={<TextButton label="Add" accessibilityLabel="Add a medicine" onPress={() => onOpen('medicine')} />}>
            <Card style={styles.list}>
              {data.medicines.length ? (
                data.medicines.map((medicine) => (
                  <MedicineRow key={medicine.id} medicine={medicine} onChanged={onMedicineChanged} canDelete />
                ))
              ) : (
                <Text style={styles.body}>No medicines yet.</Text>
              )}
            </Card>
          </Section>

          <Section title="Blood reports" action={<TextButton label="Add" accessibilityLabel="Add a blood report" onPress={() => onOpen('blood')} />}>
            <ExpandableList
              items={data.bloodScans}
              empty="No blood reports yet."
              render={(report) => (
                <BloodReport
                  key={report.id}
                  report={report}
                  onDelete={() => remove('blood report', () => deleteBloodScan(report.id))}
                />
              )}
            />
          </Section>

          <Section title="Water checks" action={<TextButton label="Add" accessibilityLabel="Add a water check" onPress={() => onOpen('water')} />}>
            <ExpandableList
              items={data.waterChecks}
              empty="No water checks yet."
              render={(check) => (
                <WaterCheck
                  key={check.id}
                  check={check}
                  onDelete={() => remove('water check', () => deleteWaterCheck(check.id))}
                />
              )}
            />
          </Section>
        </>
      ) : null}
    </Screen>
  );
}

function graphNodes({ medicines, bloodScans, waterChecks, dashboard }) {
  const takenToday = medicines.filter((medicine) => dosesToday(medicine).length).length;
  const blood = bloodScans[0];
  const water = waterChecks[0];
  return [
    {
      key: 'medicine',
      label: 'Medicines',
      tone: 'medicine',
      summary: medicines.length
        ? `${takenToday} of ${medicines.length} logged today. ${medicines[0].name}: ${lowerFirst(doseStatus(medicines[0]))}.`
        : 'No medicines yet.',
    },
    { key: 'blood', label: 'Blood', tone: 'blood', summary: blood ? blood.summary : 'No blood reports yet.' },
    {
      key: 'water',
      label: 'Water',
      tone: 'water',
      summary: water ? `${verdictBadge(water.verdict).label}: ${readingsLabel(water)}.` : 'No water checks yet.',
    },
    { key: 'assistant', label: 'Next step', tone: 'assistant', summary: `${dashboard.nextStep.title}. ${dashboard.nextStep.body}` },
  ];
}

function ExpandableList({ items, empty, render }) {
  const [all, setAll] = useState(false);
  if (!items.length) {
    return (
      <Card>
        <Text style={styles.body}>{empty}</Text>
      </Card>
    );
  }
  return (
    <>
      {(all ? items : items.slice(0, PREVIEW)).map(render)}
      {items.length > PREVIEW && !all ? <SecondaryButton label={`Show all ${items.length}`} onPress={() => setAll(true)} /> : null}
    </>
  );
}

function Entry({ title, detail, badge, tone, onDelete, deleteLabel, children }) {
  const [open, setOpen] = useState(false);
  return (
    <View style={styles.entry}>
      <Pressable
        accessibilityRole="button"
        aria-expanded={open}
        onPress={() => setOpen(!open)}
        style={({ pressed }) => [styles.entryHead, { opacity: pressed ? 0.7 : 1 }]}
      >
        <View style={styles.entryText}>
          <Text style={styles.entryTitle}>{title}</Text>
          <Text style={styles.entryDetail}>{detail}</Text>
        </View>
        <Badge label={badge.label} tone={badge.tone} />
        <Icon name={open ? 'chevron-up' : 'chevron-down'} size={18} color={tones[tone].text} />
      </Pressable>
      {open ? (
        <View style={styles.entryBody}>
          {children}
          <View style={styles.entryActions}>
            <IconButton icon="trash-2" label={deleteLabel} onPress={onDelete} />
          </View>
        </View>
      ) : null}
    </View>
  );
}

function BloodReport({ report, onDelete }) {
  const count = report.flaggedValues.length;
  return (
    <Entry
      title={formatDay(report.createdAt)}
      detail={`${count} ${count === 1 ? 'value' : 'values'}`}
      badge={reportBadge(report)}
      tone="blood"
      onDelete={onDelete}
      deleteLabel={`Delete blood report from ${formatDate(report.createdAt)}`}
    >
      <Text style={styles.body}>{report.summary}</Text>
      {report.flaggedValues.map((marker, index) => (
        <MarkerRow key={`${marker.name}-${index}`} marker={marker} />
      ))}
    </Entry>
  );
}

function WaterCheck({ check, onDelete }) {
  return (
    <Entry
      title={`${formatDay(check.createdAt)}, ${formatTime(check.createdAt)}`}
      detail={readingsLabel(check)}
      badge={verdictBadge(check.verdict)}
      tone="water"
      onDelete={onDelete}
      deleteLabel={`Delete water check from ${formatDate(check.createdAt)}`}
    >
      <Text style={styles.body}>{check.explanation}</Text>
    </Entry>
  );
}

const styles = StyleSheet.create({
  loading: {
    paddingVertical: 80,
  },
  empty: {
    gap: 12,
  },
  emptyTitle: {
    ...type.title,
    color: colors.textPrimary,
  },
  body: {
    ...type.body,
    lineHeight: 22,
    color: colors.textSecondary,
  },
  list: {
    gap: 16,
  },
  entry: {
    backgroundColor: colors.surface,
    borderWidth: 1,
    borderColor: colors.border,
    borderRadius: radii.lg,
  },
  entryHead: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    padding: 16,
  },
  entryText: {
    flex: 1,
  },
  entryTitle: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  entryDetail: {
    marginTop: 2,
    ...type.caption,
    color: colors.textSecondary,
  },
  entryBody: {
    paddingHorizontal: 16,
    paddingBottom: 8,
    gap: 10,
  },
  entryActions: {
    alignItems: 'flex-end',
  },
});
