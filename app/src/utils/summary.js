import { formatDate } from './dates';
import { amountLabel, latestMarkers, markerLabel, rangeLabel, statusBadge } from './labValues';
import { doseStatus, lowerFirst } from './medicines';
import { openWaterProblem, readingsLabel, verdictBadge } from './water';

/** Plain text to bring to an appointment: only what was logged, no advice. */
export function buildSummary({ medicines, bloodScans, waterChecks }) {
  const lines = [`HealthOS summary, ${new Date().toLocaleDateString()}`, ''];
  if ([...medicines, ...bloodScans, ...waterChecks].some((item) => item.source === 'DEMO')) {
    lines.push('CONTAINS SAMPLE DATA. These are not real results.', '');
  }

  lines.push('MEDICINES');
  lines.push(...(medicines.length ? medicines.map((m) => `- ${m.name}: ${lowerFirst(doseStatus(m))}`) : ['- None logged']));

  lines.push('', 'LATEST BLOOD VALUES');
  const markers = latestMarkers(bloodScans);
  lines.push(
    ...(markers.length
      ? markers.map((marker) => {
          const range = rangeLabel(marker);
          const status = statusBadge(marker).label.toLowerCase();
          return `- ${markerLabel(marker.name)}: ${amountLabel(marker)} (${formatDate(marker.time)}), ${status}${range ? `, reference ${range}` : ''}`;
        })
      : ['- None logged'])
  );

  lines.push('', 'LATEST WATER CHECK');
  // a photo shows less than a test, so an actual result comes first
  const water = waterChecks.find((check) => check.verdict !== 'inconclusive') ?? waterChecks[0];
  const describe = (check) => `${readingsLabel(check)} (${formatDate(check.createdAt)}), ${verdictBadge(check.verdict).label.toLowerCase()}`;
  lines.push(water ? `- ${describe(water)}` : '- None logged');
  const open = openWaterProblem(waterChecks);
  if (open && open !== water) lines.push(`- Earlier problem, not measured again: ${describe(open)}`);

  lines.push('', 'Self-reported. Reference ranges are general adult ranges and may differ from the lab that ran the test.');
  return lines.join('\n');
}
