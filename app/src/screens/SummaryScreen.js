import { useMemo, useState } from 'react';
import { ActivityIndicator, Platform, Share, StyleSheet, Text } from 'react-native';
import { PrimaryButton } from '../components/Buttons';
import Card from '../components/Card';
import Notice from '../components/Notice';
import Screen from '../components/Screen';
import ScreenHeader from '../components/ScreenHeader';
import { listBloodScans, listMedicines, listWaterChecks } from '../api/client';
import { useLoad } from '../hooks/useLoad';
import { buildSummary } from '../utils/summary';
import { colors, type } from '../theme';

async function loadAll() {
  const [medicines, bloodScans, waterChecks] = await Promise.all([listMedicines(), listBloodScans(), listWaterChecks()]);
  return { medicines, bloodScans, waterChecks };
}

const canShare = Platform.OS !== 'web' || Boolean(navigator.share);

export default function SummaryScreen({ onBack }) {
  const { data, error, loading, reload } = useLoad(loadAll);
  const [message, setMessage] = useState(null);
  const text = useMemo(() => (data ? buildSummary(data) : ''), [data]);

  const share = async () => {
    setMessage(null);
    try {
      if (canShare) {
        await Share.share({ message: text, title: 'HealthOS summary' });
      } else {
        await navigator.clipboard.writeText(text);
        setMessage({ tone: 'info', body: 'Copied. Paste it into an email or a note.' });
      }
    } catch (err) {
      if (err?.name !== 'AbortError') {
        setMessage({ tone: 'error', body: 'Could not share it. Select the text below and copy it instead.' });
      }
    }
  };

  return (
    <Screen>
      <ScreenHeader title="Summary" subtitle="What you logged, ready for an appointment" onBack={onBack} />
      {loading ? <ActivityIndicator color={colors.primaryDark} accessibilityLabel="Loading" /> : null}
      {error ? <Notice tone="error" title="Can't load your data" body={error} actionLabel="Try again" onAction={reload} /> : null}
      {data ? (
        <>
          <PrimaryButton label={canShare ? 'Share summary' : 'Copy summary'} onPress={share} />
          {message ? <Notice tone={message.tone} body={message.body} /> : null}
          <Card>
            <Text selectable style={styles.text}>
              {text}
            </Text>
          </Card>
        </>
      ) : null}
    </Screen>
  );
}

const styles = StyleSheet.create({
  text: {
    ...type.body,
    lineHeight: 24,
    color: colors.textPrimary,
  },
});
