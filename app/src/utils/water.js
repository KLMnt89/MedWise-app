import { readNumber } from './labValues.js';

/**
 * undefined when empty, NaN when it is not a usable number. "1.200" is 1200 in many countries and 1.2 in others.
 * No strip or meter shows three decimals, so where thousands are possible the user is asked to write it plainly.
 */
export function toReading(text, max) {
  const clean = text.trim();
  if (!clean) return undefined;
  if (max >= 1000 && /^[1-9]\d{0,2}\.\d{3}$/.test(clean)) return NaN;
  const value = readNumber(clean);
  return value !== null && value >= 0 && value <= max ? value : NaN;
}

export function verdictBadge(verdict) {
  switch (String(verdict ?? '').toLowerCase()) {
    case 'safe':
      // the readings are in range; that is all a strip can say
      return { label: 'In range', tone: 'success' };
    case 'caution':
      return { label: 'Needs attention', tone: 'warning' };
    default:
      return { label: 'Photo only', tone: 'neutral' };
  }
}

export function readingsLabel({ ph, tds, chlorine }) {
  const parts = [ph != null && `pH ${ph}`, tds != null && `TDS ${tds} ppm`, chlorine != null && `Chlorine ${chlorine} mg/L`];
  return parts.filter(Boolean).join(' · ') || 'Photo check';
}

// same limits as FallbackRules on the server
const USUAL = { ph: [6.5, 8.5], tds: [0, 500], chlorine: [0, 4] };

/** The newest check with a problem that is still open: a reading is only cleared by measuring the same thing again. */
export function openWaterProblem(checksNewestFirst) {
  const measured = new Set();
  for (const check of checksNewestFirst) {
    const given = Object.keys(USUAL).filter((key) => check[key] != null);
    const outside = given.some((key) => !measured.has(key) && (check[key] < USUAL[key][0] || check[key] > USUAL[key][1]));
    if (outside || (!given.length && !measured.size && check.verdict === 'caution')) return check;
    given.forEach((key) => measured.add(key));
  }
  return null;
}
