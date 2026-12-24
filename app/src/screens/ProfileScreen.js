import { useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import Constants from 'expo-constants';
import Badge from '../components/Badge';
import { SecondaryButton } from '../components/Buttons';
import Card from '../components/Card';
import Logo from '../components/Logo';
import Notice from '../components/Notice';
import Screen from '../components/Screen';
import Section from '../components/Section';
import { API_BASE_URL, deleteEverything, getHealth } from '../api/client';
import { useLoad } from '../hooks/useLoad';
import { confirm } from '../utils/confirm';
import { colors, type } from '../theme';

export default function ProfileScreen({ onOpen }) {
  const { data: health, error, loading, refresh, refreshing } = useLoad(getHealth);
  const [message, setMessage] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const removeAll = async () => {
    const sure = await confirm(
      'Delete all your data?',
      'Every medicine, dose, blood report, water check and chat message is deleted from the server. This cannot be undone.',
      'Delete everything'
    );
    if (!sure) return;
    setDeleting(true);
    try {
      await deleteEverything();
      setMessage({ tone: 'info', body: 'All your data has been deleted.' });
    } catch (err) {
      setMessage({ tone: 'error', body: err.message });
    }
    setDeleting(false);
  };

  return (
    <Screen tabBar refreshing={refreshing} onRefresh={refresh}>
      <View style={styles.header}>
        <Logo size={56} />
        <Text accessibilityRole="header" aria-level={1} style={styles.title}>
          HealthOS
        </Text>
        <Text style={styles.body}>One clear next step from everything you log.</Text>
      </View>

      <Section title="Your data">
        <Card style={styles.card}>
          <Text style={styles.body}>
            There is no account. This device has its own private key, and your records are only reachable with it. If you remove the
            app or clear the browser&apos;s data, you lose access to them.
          </Text>
          <Text style={styles.body}>
            When AI is on, what you enter and your recent log are sent to the AI provider to answer you.
          </Text>
          <SecondaryButton label="Prepare summary for a clinician" onPress={() => onOpen('summary')} />
          <SecondaryButton label={deleting ? 'Deleting…' : 'Delete all my data'} onPress={removeAll} disabled={deleting} danger />
          {message ? <Notice tone={message.tone} body={message.body} /> : null}
        </Card>
      </Section>

      <Section title="Server">
        <Card style={styles.card}>
          <Status label="Connection" on={Boolean(health) && !error} text={loading ? 'Checking' : error ? 'Offline' : 'Connected'} />
          {health ? (
            <>
              <Status label="AI answers" on={health.exaConfigured || health.photoReadingConfigured} />
              <Status label="Photo reading" on={health.photoReadingConfigured} />
            </>
          ) : null}
          {error ? <Notice tone="error" body={error} actionLabel="Try again" onAction={refresh} /> : null}
          <Text style={styles.small}>{API_BASE_URL}</Text>
        </Card>
      </Section>

      <Section title="Medical disclaimer">
        <Card>
          <Text style={styles.body}>
            HealthOS gives general health information and is not a substitute for professional medical advice. Do not use it to
            diagnose a condition, change prescribed treatment or make emergency decisions. Ask a doctor or pharmacist about your
            situation.
          </Text>
        </Card>
      </Section>
      <Text style={[styles.small, styles.version]}>Version {Constants.expoConfig?.version}</Text>
    </Screen>
  );
}

function Status({ label, on, text = on ? 'On' : 'Not set up' }) {
  return (
    <View style={styles.status}>
      <Text style={styles.statusLabel}>{label}</Text>
      <Badge label={text} tone={on ? 'success' : 'neutral'} />
    </View>
  );
}

const styles = StyleSheet.create({
  header: {
    alignItems: 'center',
    gap: 8,
  },
  title: {
    ...type.display,
    color: colors.textPrimary,
  },
  card: {
    gap: 14,
  },
  body: {
    ...type.body,
    lineHeight: 22,
    color: colors.textSecondary,
  },
  status: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  statusLabel: {
    ...type.bodyMedium,
    color: colors.textPrimary,
  },
  small: {
    ...type.caption,
    color: colors.textMuted,
  },
  version: {
    textAlign: 'center',
  },
});
