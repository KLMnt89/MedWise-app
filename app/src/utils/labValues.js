/** Lab values: reading what the user typed, and describing what the API returned. */

// digits that belong to a name: "Glucose 2h", "Glucose 2 hours", "25-OH vitamin D"
const WORD = String.raw`(?:omega[ -]?[369](?=\s*[:=]?\s*[<>≤≥]?\s*\d)|ca ?(?:125|15[.-]3|19[.-]9|72[.-]4)(?=\s*[:=]?\s*[<>≤≥]?\s*\d)|\p{L}[\p{L}\p{M}\w%-]*\+?|\d{1,2} ?-?(?:hours?|hrs?|h|oh)(?![\p{L}\w/]))`;
// "Glucose (fasting)" is one name, and so is "Cholesterol/HDL": a ratio must never be read as HDL
const NAME = String.raw`(?<![\p{L}\p{M}\w/])(?!(?<=[.,])\d)(${WORD}(?:(?: +| ?\/ ?)${WORD}| *\((?:25-OH|[\p{L}%][^()\n\d]{0,30})\))*)`;
// a value is a whole number of its own, so "Glucose 72" is never read as "Glucose 7" and 2
const NUMBER = String.raw`(?<![\p{L}\w.,])(\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d{1,3}(?:\.\d{3})+,\d+|\d{1,3}(?:\.\d{3}){2,}|\d+(?:[.,]\d+)?)(?![.,]?\d|\s*\/\s*\d|[\^*]\d| *: *\d|(?<=(?<![\d.,])[1-4])\+)`; // not "1:320" or "3+"
const PER = String.raw`(?:(?:mc|[mµμunpfk])?(?:mol|gms?|g|eq|iu|u)|cells|thou(?:sand)?|mill?(?:ion)?|lakhs?|mm|[km]|x? ?10[\^*]\d{1,2})\s*\/\s*(?:(?:mc|[mµμund])?(?:mol|l|g)|100 ?ml|hr?|day|[hl]pf|cu ?mm|mm\^?[3³])`;
const UNIT = String.raw`(m?g?%|ml\s*\/\s*min(?:\s*\/\s*1[.,]73\s*m[2²])?|${PER}|fl|pg|mmhg)(?!\p{L})`;
const ENTRY = new RegExp(`${NAME}\\s*(?:[:=]|[–-](?=\\s))?\\s*([<>]=?|[≤≥]?)\\s*${NUMBER}(?:\\s*${UNIT}|(?!\\p{L}))`, 'giu');

// "Potassium mmol/L 6.8", "Glucose (mg/dL): 90": a table with the unit before the number
const UNIT_IN_NAME = new RegExp(`^(.+?)(?: +| *\\()${UNIT}\\)?$`, 'iu');
const SECOND_NUMBER = new RegExp(`^ +${NUMBER}\\s*${UNIT}`, 'iu');
// "Potassium 3.5-5.1 6.8": the 3.5 starts the reference range, it is not the result. "- 25-OH" and "- 2h" are names
const RANGE_END = new RegExp(`^\\s*(?:[–—-]|to\\b)\\s*${NUMBER}(?!\\s*-?\\s*(?:oh|hours?|hrs?|h)\\b|\\s*[–—-]\\s*\\d)`, 'iu');
// "LDL <3.3 4.1" is a limit and the result, "Potassium 3.9 6.8" the last result and this one: which is which?
// Not a second result: a range ("0.4-4.0"), the next name ("2h glucose"), the next line number ("2. LDL")
const ANOTHER_NUMBER = new RegExp(`^ +${NUMBER}(?!\\s*(?:[–—-]|to\\b)|\\p{L}|[.)] | (?:hours?|hrs?|h)\\b)(?:\\s*${UNIT})?`, 'iu');
// "ESR 12 foo/L Glucose 17": a unit we don't know belongs to the number before it, not to the next name
const NUMBER_FIRST = new RegExp(`^[\\s•–—-]*[<>≤≥]?\\s*${NUMBER}\\s*(?:${UNIT})?\\s*$`, 'iu');
const LEFTOVER_UNIT = /^(\p{L}{1,8} ?\/ ?(?:[mµμund]?l|hr?|min|day|kg|mol|mmol|mg|g)) +(?=\p{L})/iu;

// "Urine: glucose 15", or "Urine" on a line above it: not a blood value
const SPECIMEN = /\b(?:(urine|urinary|urinalysis|stool|saliva|csf)|blood|serum|plasma)\b(?:[^\n\d:]*:(?!\s*[<>≤≥]?\s*\d)|(?: (?:tests?|results?|analysis|sample|report))*[ \t]*\n)|\n[ \t]*\n/gi;

function specimen(before) {
  const heading = [...before.matchAll(SPECIMEN)].at(-1);
  if (!heading?.[1]) return null;
  const [sameLine, ...later] = before.slice(heading.index + heading[0].length).split('\n');
  const covers = heading[0].endsWith('\n') || !later.length || !sameLine.trim();
  return covers ? heading[1].toLowerCase() : null;
}

/**
 * Accepts a decimal comma ("5,4") and thousands separators ("1,250.5", "1.250,5", "1,200,000").
 * "2,345" could be either, a thousandfold difference, so it is null and the user is asked.
 */
export function readNumber(text) {
  const clean = String(text).trim();
  if (/^[1-9]\d{0,2},\d{3}$/.test(clean)) return null;
  if (/^[1-9]\d{0,2}(,\d{3})+(\.\d+)?$/.test(clean)) return Number(clean.replace(/,/g, ''));
  if (/^\d{1,3}(\.\d{3})+,\d+$|^\d{1,3}(\.\d{3}){2,}$/.test(clean)) return Number(clean.replace(/\./g, '').replace(',', '.'));
  return Number(clean.replace(',', '.'));
}

// "ммоль/л" and "ммол/л" are how a Cyrillic report writes mmol/L
const CYRILLIC_UNIT = /(мк|м|н|п)?(моль?|г)\s*\/\s*(д|м)?л(?!\p{L})/giu;
const LATIN = { мк: 'µ', м: 'm', н: 'n', п: 'p', д: 'd', г: 'g' };
const latinUnit = (_, prefix, base, per) =>
  `${LATIN[prefix?.toLowerCase()] ?? ''}${LATIN[base.toLowerCase()] ?? 'mol'}/${LATIN[per?.toLowerCase()] ?? ''}L`;

// words around a result that are not part of the marker's name
const LEAD = /^(?:(?:my|the|his|her|latest|current|and|plus|with|also|then) +)+(?=\p{L})/iu;
const TRAIL = /(?: +(?:is|was|of|at|results?|levels?|value|now|today|high|low|hh?|ll?))+$/i;
// "previous 5.4", "up to 34", "reference 3.5": a number, but not this result
const OTHER_NUMBER = /\b(?:previous(?:ly)?|prior|earlier|up to|(?:less|more|greater|lower|higher) than|below|under|above|over|target|goal|limit|cut-?off|normal|ref|reference|range)\b/i;
const NO_MARKER = new RegExp(`^(?:to|and|is|was|now|today|on|at|date|results?|values?|levels?|high|low|units?|${UNIT})$`, 'iu');

/** What a printed table puts around the result: columns, dates, dot leaders, flags, a range in brackets. */
const withoutLayout = (text) => text
  .replace(/[|\t]/g, ' ')
  .replace(/(?<![\d.,/-])(?:\d{4}([-/.])\d{1,2}\1\d{1,2}|\d{1,2}([-/.])\d{1,2}\2(?:\d{4}|\d{2}))(?![\d/-]|[.,]\d)(?:,? +\d{1,2}:\d{2}(?::\d{2})?)?/g, ' ')
  .replace(/\.{3,}|…|[↑↓▲▼]|\*+(?!\d)|(?<!\d)\*+/g, ' ')
  .replace(/[([][^()[\]\n\d]*\d+(?:[.,]\d+)?\s*[–—-]\s*\d+(?:[.,]\d+)?[^()[\]\n\d]*[)\]]/g, ' ')
  .replace(/(?<![\d.,/-])\d{1,2}(?:st|nd|rd|th)? (?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*(?:,? \d{4})?(?![\p{L}\d])/giu, ' ')
  .replace(new RegExp(`(?<=\\d)(?: +(?:hh?|ll?|high|low) +| *[([](?:hh?|ll?|high|low)[)\\]] *)(?=${UNIT})`, 'giu'), ' ');

// "Glucose 7.2 mmol/L 2 h after lunch", "Sugar 140 not fasting": judged by another range, so it belongs in the name
const NOT_FASTING = String.raw`(?:(?:\d{1,2}|one|two|three|an?|half an) ?-?(?:hours?|hrs?|h|min(?:ute)?s?) )?(?:after|post) ?-?(?:\p{L}+ ){0,2}(?:meals?|food|eating|breakfast|lunch|dinner|supper|snack|i ate)|post ?-?prandial|(?:not|non)[ -]?fast(?:ing|ed)|random`;
const GLUCOSE_CONTEXT = new RegExp(`(?<![\\p{L}\\d])(glucose|sugar|fbs|bsl|gluc?)((?![\\p{L}\\d])[^\\d\\n;,]{0,20}${NUMBER}(?:\\s*${UNIT})?)[ ,]*\\(?(?:${NOT_FASTING})(?!\\p{L})\\)?(?! *(?:blood|glucose|sugar))`, 'giu');

function scan(text) {
  const typed = withoutLayout(String(text ?? '').replace(/\u2011/g, '-')).replace(/(?<![\d.,])25[ -]*\(OH\)[ -]*/gi, '25-OH ')
    // "25-Hydroxyvitamin D", "Vitamin D, 25-Hydroxy, Total": the 25 is part of the name
    .replace(/(?<![\d.,])25[ -]*hydroxy[ -]*(?:(?:chole|ergo)?calciferol|vit(?:amin)?\.?[ -]*D([23]?))(?![\p{L}\d])/giu, '25-OH vitamin D$1')
    .replace(/(?<!\p{L})vit(?:amin)?\.?[ -]*D([23]?)[ ,-]*\(?25[ -]*(?:hydroxy|OH)\)?(?!\p{L})/giu, 'vitamin D$1 25-OH')
    .replace(/(?<![\d.,])25[ -]*hydroxy(?!\p{L})/giu, '25-OH')
    .replace(/(25-OH(?: vitamin D[23]?)?)(?:, *| *\()total\)?(?!\p{L})/giu, '$1 total').replace(CYRILLIC_UNIT, latinUnit)
    .replace(GLUCOSE_CONTEXT, 'glucose not fasting$2');
  const found = new Map();
  let rest = '';
  let end = null;
  let last = null;
  for (const match of typed.matchAll(ENTRY)) {
    const [whole, fullName, sign, number, unitAfter] = match;
    // "Factor 8 90 %": which number is the result? Left for unreadParts to report
    const after = typed.slice(match.index + whole.length);
    if (!unitAfter && SECOND_NUMBER.test(after)) continue;
    const another = ANOTHER_NUMBER.exec(after);
    // "5.2 mmol/L 94 mg/dL" is one result in two units
    const inOtherUnit = another?.[2] && unitAfter && another[2].toLowerCase() !== unitAfter.toLowerCase();
    if (RANGE_END.test(after) || (another && !inOtherUnit)) continue;
    const [, rawName = fullName, unitBefore] = UNIT_IN_NAME.exec(fullName) ?? [];
    const unit = unitAfter ?? unitBefore;
    // "LDL 4.1 mmol/L H Hb 6.5": the H is the lab's flag for the LDL, not part of the next name
    const sameLine = end !== null && /^ *$/.test(typed.slice(end, match.index));
    // "6.5 hemoglobin 6.8 potassium": the number before the name is its result, not the one after it
    const lineStart = typed.lastIndexOf('\n', match.index - 1) + 1;
    const before = typed.slice(Math.max(lineStart, end ?? 0), match.index).replace(/^\s*\d{1,2}[.)]\s+/, '').split(/[,;]/).at(-1);
    if ((end === null || end < lineStart || /[,;]/.test(typed.slice(end, match.index))) && NUMBER_FIRST.test(before)) continue;
    if (NO_MARKER.test(rawName) || OTHER_NUMBER.test(fullName)) continue;
    let name = sameLine ? rawName.replace(/^(?:hh?|ll?) +/i, '') : rawName;
    const leftover = sameLine && last && !last.unit && LEFTOVER_UNIT.exec(name);
    if (leftover) {
      last.unit = leftover[1].replace(/\s/g, '');
      name = name.slice(leftover[0].length);
    }
    name = name.replace(LEAD, '').replace(TRAIL, '');
    const from = specimen(typed.slice(0, match.index));
    if (from && !/urin|stool|saliva|csf|blood|serum|plasma/i.test(name)) name = `${from} ${name}`;
    rest += `${typed.slice(end ?? 0, match.index)}\n`;
    end = match.index + whole.length;
    const key = name.toLowerCase().replace(/[()]/g, '').replace(/\s*\/\s*/g, '/').trim().replace(/\s+/g, '_').replace(/[-_]+$/, '');
    last = {
      name: key,
      value: readNumber(number),
      typed: number,
      sign: sign.replace('≤', '<').replace('≥', '>').charAt(0),
      unit: unit ? unit.replace(/\s/g, '') : null,
    };
    // typed twice with the same result is one value; with another result both are checked
    found.set(`${key} ${last.sign}${last.typed} ${last.unit ?? ''}`, last);
  }
  return { values: [...found.values()], rest: rest + typed.slice(end ?? 0) };
}

/** A value that is null was ambiguous; `typed` holds what the user wrote.
 *  "Glucose 7.2 mmol/L, TSH <0.01" → [{ name, value, sign, unit }]. A name can occur twice, with two results. */
export const parseLabValues = (text) => scan(text).values;

const ANY = String.raw`\d+(?:[.,]\d+)*`;
/** What may follow a result without being one: its range or limit, a flag, a unit, "Ref:". */
const AROUND = new RegExp(`(?:[<>≤≥]=? *)?${ANY}\\s*(?:[–—-]|to\\b)\\s*${ANY}(?:\\s*${UNIT})?|(?:[<>≤≥]=?|up to|(?:less|more) than) *${ANY}(?:\\s*${UNIT})?`
  + `|(?<![\\p{L}\\d])(?:hh?|ll?|high|low|ref|reference|range|interval|normal|values?|${UNIT})(?![\\p{L}\\d])|[^\\p{L}\\d]+`, 'giu');
const BARE_NUMBER = new RegExp(`^[^\\p{L}\\d]*${ANY}\\s*(?:${UNIT})?[^\\p{L}\\d]*$`, 'iu');

// "8 hours", "3 months ago"
const DURATION = /^\d{1,3} ?-?(?:h|hrs?|hours?|mins?|minutes?|days?|weeks?|months?|years?)\b[^\d]*$/i;

/** Every number that was not read and is not a range, flag or line number, so the user can be told. */
export const unreadParts = (text) =>
  scan(text)
    .rest.replace(/[()[\]]/g, ' ')
    .split(/[\n;]|,(?!\d)/)
    .map((part) => part.trim().replace(/^\d{1,2}[.)](?= |$)/, '').trim())
    .filter((part) => {
      const left = part.replace(AROUND, '');
      return left !== '' && !DURATION.test(part) && (/\p{L}[^\d]*\d/u.test(part) || BARE_NUMBER.test(part) || /\d/.test(left));
    });

export function valuesToJson(values) {
  const byName = new Map();
  for (const { name, value, sign, unit } of values) {
    byName.set(name, [...(byName.get(name) ?? []), { value: sign ? sign + value : value, unit }]);
  }
  return JSON.stringify(Object.fromEntries([...byName].map(([name, list]) => [name, list.length > 1 ? list : list[0]])));
}

const ACRONYMS = { hba1c: 'HbA1c', tsh: 'TSH', ldl: 'LDL', hdl: 'HDL', wbc: 'WBC', rbc: 'RBC', crp: 'CRP', alt: 'ALT', ast: 'AST', hb: 'Hb', fbs: 'FBS', rbs: 'RBS', na: 'Na' };

// the server says the same (Wording.java)
const SYMBOLS = { k: 'Potassium', na: 'Sodium', hb: 'Hemoglobin', hgb: 'Hemoglobin' };

/** "vitamin_d" → "Vitamin D", "k" → "Potassium" */
export function markerLabel(raw) {
  const symbol = String(raw ?? '').trim().toLowerCase();
  if (Object.hasOwn(SYMBOLS, symbol)) return SYMBOLS[symbol];
  const words = String(raw ?? '').replace(/_/g, ' ').trim().split(/\s+|(\/)/).filter(Boolean);
  const text = words
    .map((word) => ACRONYMS[word.toLowerCase()] || (/^[a-z]\d*$/i.test(word) ? word.toUpperCase() : word))
    .join(' ')
    .replace(/ \/ /g, '/');
  return text.charAt(0).toUpperCase() + text.slice(1);
}

/** A correction replaces the report it corrects, unless that would lose values only the first photo reading found. */
export const replacesReport = (saved, old) => old.source !== 'GEMINI' || saved.source === 'GEMINI';

export function amountLabel({ value, unit }) {
  return unit && !String(value).includes(unit) ? `${value} ${unit}` : String(value ?? '');
}

export function rangeLabel({ low, high, unit }) {
  const suffix = unit ? ` ${unit}` : '';
  if (low != null && high != null) return `${low}–${high}${suffix}`;
  if (high != null) return `up to ${high}${suffix}`;
  if (low != null) return `at least ${low}${suffix}`;
  return null;
}

const statusOf = (value) => String(value?.status ?? '').toLowerCase();

export const isOutside = (value) => ['high', 'low'].includes(statusOf(value));

const isUnknown = (value) => !isOutside(value) && statusOf(value) !== 'normal';

export function statusBadge(value) {
  switch (statusOf(value)) {
    case 'high':
      return { label: 'High', tone: 'danger' };
    case 'low':
      return { label: 'Low', tone: 'warning' };
    case 'normal':
      return { label: 'In range', tone: 'success' };
    default:
      return { label: 'Not compared', tone: 'neutral' };
  }
}

/** Values outside their range; markers without a known range are listed but not counted. */
const flaggedCount = (values) => values.filter(isOutside).length;

/** Green only when every value was compared and is in range. */
export function reportBadge({ flaggedValues: values }) {
  const flagged = flaggedCount(values);
  if (flagged) return { label: `${flagged} outside range`, tone: 'danger' };
  if (values.some((value) => value.urgent)) return { label: 'Get advice today', tone: 'danger' }; // urgent in every unit
  const unknown = values.filter(isUnknown).length;
  if (unknown || !values.length) return { label: unknown ? `${unknown} not compared` : 'No values', tone: 'neutral' };
  return { label: 'None outside range', tone: 'success' };
}

/** NaN for "1,200" or ">600": better no dot on a chart than one in the wrong place. */
export const plainNumber = (value) => (String(value ?? '').trim() ? Number(value) : NaN);

const seriousness = (value) => (value.urgent ? 3 : isOutside(value) ? 2 : isUnknown(value) ? 0 : 1);

// the server gives every spelling of one marker the same key
const markerKey = ({ key, name }) => key || String(name ?? '').toLowerCase().replace(/[^a-z0-9]/g, '');

// "mg/dl" and "mg/dL", "µmol/L" and "umol/L" are the same unit
const unitKey = (unit) => unit.toLowerCase().replace(/[µμ]/g, 'u').replace(/\s/g, '');

/**
 * One series per marker measured at least twice in the same unit, oldest point first. Readings in another
 * unit are left out rather than drawn on the wrong scale; the most recently used unit with two points wins.
 */
export function markerTrends(reportsNewestFirst) {
  const series = new Map();
  for (const report of reportsNewestFirst) {
    for (const item of report.flaggedValues ?? []) {
      const value = plainNumber(item.value);
      const key = markerKey(item);
      if (!key || !Number.isFinite(value) || !item.unit) continue;
      const group = `${key} ${unitKey(item.unit)}`;
      if (!series.has(group)) series.set(group, { ...item, key, points: [] });
      const { points } = series.get(group);
      const point = { time: report.createdAt, value, status: item.status, urgent: item.urgent };
      // one point per report: two glucose values from one morning are not a trend
      if (points[0]?.time !== point.time) points.unshift(point);
      else if (seriousness(point) > seriousness(points[0])) points[0] = point;
    }
  }
  const drawable = [...series.values()].filter((trend) => trend.points.length > 1);
  return drawable.filter((trend, index) => drawable.findIndex((other) => other.key === trend.key) === index);
}

/**
 * The most recent reading of every marker, and the most serious one when a report has several. A newer
 * reading that could not be compared with a range is listed as well, never hidden or used as a replacement.
 */
export function latestMarkers(reportsNewestFirst) {
  const latest = new Map();
  for (const report of reportsNewestFirst) {
    for (const value of report.flaggedValues ?? []) {
      const key = markerKey(value);
      if (!key) continue;
      const item = { ...value, key, time: report.createdAt };
      const kept = latest.get(key) ?? [];
      const compared = kept.findIndex((other) => !isUnknown(other));
      if (isUnknown(item) ? kept.every((other) => other.time === item.time) : compared < 0) kept.push(item);
      else if (!isUnknown(item) && kept[compared].time === item.time && seriousness(item) > seriousness(kept[compared])) kept[compared] = item;
      latest.set(key, kept);
    }
  }
  return [...latest.values()].flat();
}
