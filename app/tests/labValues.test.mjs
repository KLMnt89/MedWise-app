import assert from 'node:assert/strict';
import test from 'node:test';
import { latestMarkers, markerLabel, markerTrends, parseLabValues, rangeLabel, replacesReport, reportBadge, unreadParts, valuesToJson } from '../src/utils/labValues.js';
import { openWaterProblem, toReading } from '../src/utils/water.js';

const read = (text) => parseLabValues(text).map(({ name, value, unit }) => [name, value, unit]);

test('reads names, numbers and units', () => {
  assert.deepEqual(read('Glucose 7.2 mmol/L, Vitamin D 18 ng/mL\nTSH: 2 mIU/L'), [
    ['glucose', 7.2, 'mmol/L'],
    ['vitamin_d', 18, 'ng/mL'],
    ['tsh', 2, 'mIU/L'],
  ]);
});

test('a missing unit stays missing', () => assert.deepEqual(read('Glucose 72'), [['glucose', 72, null]]));

test('accepts decimal commas, percent, spaced units and a unit before the next name', () => {
  assert.deepEqual(read('HbA1c 5,4% creatinine 80 µmol / L LDL 3'), [
    ['hba1c', 5.4, '%'],
    ['creatinine', 80, 'µmol/L'],
    ['ldl', 3, null],
  ]);
});

test('ignores a printed reference range and digits inside names', () => {
  assert.deepEqual(read('Glucose 7.2 mmol/L (3.9-5.6)'), [['glucose', 7.2, 'mmol/L']]);
  assert.deepEqual(read('Vitamin B12 300 pg/mL'), [['vitamin_b12', 300, 'pg/mL']]);
  assert.deepEqual(read('nothing here'), []);
});

test('sends value and unit to the API', () => {
  assert.equal(valuesToJson(parseLabValues('Glucose 5 mmol/L')), '{"glucose":{"value":5,"unit":"mmol/L"}}');
});

test('labels', () => {
  assert.equal(markerLabel('cholesterol/hdl'), 'Cholesterol/HDL');
  assert.equal(markerLabel('vitamin_b12'), 'Vitamin B12');
  assert.equal(markerLabel('k'), 'Potassium');
  assert.equal(markerLabel('vitamin_k'), 'Vitamin K');
  assert.equal(markerLabel('ldl_cholesterol'), 'LDL cholesterol');
  assert.equal(rangeLabel({ low: null, high: 5.2, unit: 'mmol/L' }), 'up to 5.2 mmol/L');
});

test('trends never mix units and need two points', () => {
  const report = (createdAt, value, unit) => ({ createdAt, flaggedValues: [{ name: 'glucose', value, unit, status: 'normal' }] });
  assert.deepEqual(markerTrends([report('2026-03-01', '5.1', 'mmol/L'), report('2026-02-01', '92', 'mg/dL')]), []);
  const [trend] = markerTrends([report('2026-03-01', '5.1', 'mmol/L'), report('2026-02-01', '92', 'mg/dL'), report('2026-01-01', '4.9', 'mmol/L')]);
  assert.deepEqual(trend.points.map((point) => point.value), [4.9, 5.1]);
});

test('thousands separators are read, and ambiguous numbers are not guessed', () => {
  assert.deepEqual(read('Triglycerides 1,250.5 mg/dL'), [['triglycerides', 1250.5, 'mg/dL']]);
  assert.deepEqual(read('Platelets 1,250,000'), [['platelets', 1250000, null]]);
  assert.deepEqual(read('Triglycerides 1,200 mg/dL'), [['triglycerides', null, 'mg/dL']]);
  assert.deepEqual(read('TSH 0,123 mIU/L, Glucose 5,LDL 3'), [['tsh', 0.123, 'mIU/L'], ['glucose', 5, null], ['ldl', 3, null]]);
});

test('a reading without a verdict does not hide an older high one, and spellings share a key', () => {
  const report = (createdAt, item) => ({ createdAt, flaggedValues: [{ key: 'glucose', ...item }] });
  const values = latestMarkers([
    report('2026-03-01', { name: 'glucose', value: '25', status: 'unknown' }),
    report('2026-02-01', { name: 'Blood sugar', value: '15', status: 'high' }),
    report('2026-01-01', { name: 'Glucose', value: '5', status: 'normal' }),
    report('2025-12-01', { name: 'Glucose', value: '6', status: 'unknown' }),
  ]).map((item) => item.value);
  assert.deepEqual(values, ['25', '15']);
});

test('European grouping is read whole, and half a number is never taken', () => {
  assert.deepEqual(read('Glucose: 1.250,5 mg/dL'), [['glucose', 1250.5, 'mg/dL']]);
  assert.deepEqual(read('Platelets 1.250.000'), [['platelets', 1250000, null]]);
  assert.deepEqual(read('Taken 12.05.2026'), []);
});

test('charts skip numbers they cannot read exactly', () => {
  const report = (createdAt, value) => ({ createdAt, flaggedValues: [{ key: 'tg', name: 'tg', value, unit: 'mg/dL', status: 'high' }] });
  assert.deepEqual(markerTrends([report('2026-03-01', '1,200'), report('2026-02-01', '900')]), []);
});

test('the report badge is green only when everything was compared', () => {
  const badge = (...statuses) => reportBadge({ flaggedValues: statuses.map((status) => ({ status })) });
  assert.equal(badge('normal').tone, 'success');
  assert.equal(badge('normal', 'unknown').tone, 'neutral');
  assert.equal(badge('unknown', 'high').tone, 'danger');
});

test('a time or chemical label in a name is not a result', () => {
  assert.deepEqual(read('Glucose 5 mmol/L, Glucose 2h 18 mmol/L'), [['glucose', 5, 'mmol/L'], ['glucose_2h', 18, 'mmol/L']]);
  assert.deepEqual(read('Glucose 2 hours after meal: 7.8mmol/L'), [['glucose_2_hours_after_meal', 7.8, 'mmol/L']]);
  assert.deepEqual(read('25-OH Vitamin D 30 ng/mL\nLDL 2,9'), [['25-oh_vitamin_d', 30, 'ng/mL'], ['ldl', 2.9, null]]);
  assert.deepEqual(read('Glucose 5 HDL 1.2'), [['glucose', 5, null], ['hdl', 1.2, null]]);
});

test("a lab's H or L flag does not join the next name", () => {
  assert.deepEqual(read('LDL 4.1 mmol/L H Hb 6.5 g/dL L TSH 2'), [['ldl', 4.1, 'mmol/L'], ['hb', 6.5, 'g/dL'], ['tsh', 2, null]]);
  assert.deepEqual(read('H pylori 5'), [['h_pylori', 5, null]]);
});

test('one unit spelled two ways is one trend', () => {
  const report = (createdAt, value, unit) => ({ createdAt, flaggedValues: [{ key: 'ldl', name: 'ldl', value, unit, status: 'normal' }] });
  assert.equal(markerTrends([report('2026-03-01', '100', 'mg/dl'), report('2026-02-01', '110', 'mg/dL')])[0].points.length, 2);
});

test('ratios and urine tests keep the part that sets them apart', () => {
  assert.deepEqual(read('Cholesterol/HDL 3.5'), [['cholesterol/hdl', 3.5, null]]);
  assert.deepEqual(read('Albumin / Creatinine 2.5 mg/mmol LDL 3'), [['albumin/creatinine', 2.5, 'mg/mmol'], ['ldl', 3, null]]);
  assert.deepEqual(read('Urine: glucose 15 mmol/L\nLDL 3'), [['urine_glucose', 15, 'mmol/L'], ['ldl', 3, null]]);
  assert.deepEqual(read('Urine test\nGlucose 15\nSodium 40\n\nLDL 3'), [['urine_glucose', 15, null], ['urine_sodium', 40, null], ['ldl', 3, null]]);
  assert.deepEqual(read('Urine glucose: 1, Blood sugar: 5, LDL 3'), [['urine_glucose', 1, null], ['blood_sugar', 5, null], ['ldl', 3, null]]);
});

test('limits, brackets and more units are read', () => {
  const [tsh] = parseLabValues('TSH <0.01 mIU/L');
  assert.deepEqual([tsh.sign, tsh.value, tsh.unit], ['<', 0.01, 'mIU/L']);
  assert.equal(valuesToJson([tsh]), '{"tsh":{"value":"<0.01","unit":"mIU/L"}}');
  assert.deepEqual(read('Glucose (fasting) 5.2 mmol/L, Potassium: >7.0'), [['glucose_fasting', 5.2, 'mmol/L'], ['potassium', 7, null]]);
  assert.deepEqual(read('WBC 6.5 x10^9/L MCV 90 fL eGFR 88 mL/min/1.73m2 LDL 3'), [['wbc', 6.5, 'x10^9/L'], ['mcv', 90, 'fL'], ['egfr', 88, 'mL/min/1.73m2'], ['ldl', 3, null]]);
});

test('says what it could not read', () => {
  assert.deepEqual(unreadParts('TSH ~0.01 mIU/L, LDL 3 mmol/L (1.0-3.3 mmol/L)'), ['TSH ~0.01 mIU/L']);
  assert.deepEqual(unreadParts('Glucose 5.2 mmol/L 3.9-5.6 mmol/L\nHb 14 g/dL [12-17]\nFasting sample'), []);
});

test('a chart survives one report in another unit', () => {
  const report = (createdAt, value, unit) => ({ createdAt, flaggedValues: [{ key: 'glucose', name: 'glucose', value, unit, status: 'normal' }] });
  const trends = markerTrends([report('2026-03-01', '92', 'mg/dL'), report('2026-02-01', '5.1', 'mmol/L'), report('2026-01-01', '4.9', 'mmol/L')]);
  assert.deepEqual(trends.map((trend) => [trend.unit, trend.points.length]), [['mmol/L', 2]]);
});

test('a water problem stays open until the same thing is measured again', () => {
  const bad = { ph: 5, verdict: 'caution' };
  assert.equal(openWaterProblem([{ chlorine: 0.5, verdict: 'safe' }, bad]), bad);
  assert.equal(openWaterProblem([{ ph: 7, verdict: 'safe' }, bad]), null);
});

test('names in any language and short names are read', () => {
  assert.deepEqual(read('Глюкоза 7.2 ммоль/л, Hämoglobin 6.5 g/dL\nK+ 6.8 mmol/L'), [['глюкоза', 7.2, 'mmol/L'], ['hämoglobin', 6.5, 'g/dL'], ['k+', 6.8, 'mmol/L']]);
  assert.deepEqual(read('Hb 12 gm/dL Glucose 90 mg/100ml Hb 13 g% LDL 3'), [['hb', 12, 'gm/dL'], ['glucose', 90, 'mg/100ml'], ['hb', 13, 'g%'], ['ldl', 3, null]]);
});

test('a minus sign is never dropped, and a flag before a range is not a marker', () => {
  assert.deepEqual(read('Base excess -5 mmol/L, LDL - 3'), [['ldl', 3, null]]);
  assert.deepEqual(unreadParts('Base excess -5 mmol/L, LDL 3'), ['Base excess -5 mmol/L']);
  assert.deepEqual(read('Potassium 3.0 mmol/L L 3.5-5.1'), [['potassium', 3, 'mmol/L']]);
});

test('numbers in names, second numbers and fractions are never taken as the result', () => {
  assert.deepEqual(read('Omega 3 5.2 %, CA 19-9 30 U/mL, 25(OH)D 8 ng/mL'), [['omega_3', 5.2, '%'], ['ca_19-9', 30, 'U/mL'], ['25-oh_d', 8, 'ng/mL']]);
  assert.deepEqual(read('Factor 8 90 %\nBlood pressure 120/80\nLDL 3'), [['ldl', 3, null]]);
  assert.deepEqual(unreadParts('Factor 8 90 %\nBlood pressure 120/80\nLDL 3'), ['Factor 8 90 %', 'Blood pressure 120/80']);
  assert.deepEqual(read('Potassium 3.0 3.5-5.1 mmol/L'), [['potassium', 3, null]]);
});

test('a unit before the number is still the unit', () => {
  assert.deepEqual(read('Potassium mmol/L 6.8\nGlucose (mg/dL): 90\nHbA1c (%) 5.4\nTSH <=0.1 mIU/L'), [['potassium', 6.8, 'mmol/L'], ['glucose', 90, 'mg/dL'], ['hba1c', 5.4, '%'], ['tsh', 0.1, 'mIU/L']]);
});

test('two readings from one report are one point, the more serious one', () => {
  const report = (createdAt, ...values) => ({ createdAt, flaggedValues: values.map(([value, status]) => ({ key: 'g', name: 'g', value, unit: 'mmol/L', status })) });
  const both = report('2026-03-01', ['7.0', 'normal'], ['9.1', 'high']);
  assert.deepEqual(markerTrends([both]), []);
  assert.deepEqual(markerTrends([both, report('2026-02-01', ['6', 'normal'])])[0].points.map((point) => point.value), [6, 9.1]);
});

test('a reference range printed before the result is never saved as the result', () => {
  for (const line of ['Potassium 3.5-5.1 6.8 mmol/L', 'Potassium 3.5-5.1 mmol/L', 'Potassium 3.5 to 5.1 6.8', 'Potassium up to 5.1 mmol/L 6.8 mmol/L',
    'Potassium previous 4.1 mmol/L now 6.8 mmol/L', 'Potassium reference 3.5-5.1 result 6.8 mmol/L',
    'Potassium 3.5 mmol/L - 5.1 mmol/L 6.8 mmol/L', 'LDL <3.3 4.1', 'LDL <3.3 4.1 mmol/L']) {
    assert.deepEqual(parseLabValues(line), [], line);
    assert.equal(unreadParts(line).length > 0, true, line);
  }
  for (const line of ['Potassium 6.8 3.5-5.1', 'Potassium 6.8 mmol/L 3.5 - 5.1', 'Potassium 6.8 - 3.5-5.1', 'Potassium 6.8 H 3.5-5.1']) {
    assert.deepEqual(parseLabValues(line).map(({ name, value }) => [name, value]), [['potassium', 6.8]], line);
  }
  assert.deepEqual(parseLabValues('Glucose 5.2 - 25-OH vitamin D 30 ng/mL').map(({ value }) => value), [5.2, 30]);
});

test('a unit we do not know stays with its own number', () => {
  for (const unit of ['K/uL', 'M/uL', 'mm/hr', 'thou/cumm', 'zork/L']) {
    assert.deepEqual(parseLabValues(`WBC 6.5 ${unit} Glucose 17 mmol/L`).map(({ name, value, unit: read }) => [name, value, read]),
      [['wbc', 6.5, unit], ['glucose', 17, 'mmol/L']], unit);
  }
  assert.deepEqual(parseLabValues('Cholesterol 5 LDL/HDL ratio 3').map(({ name }) => name), ['cholesterol', 'ldl/hdl_ratio']);
});

test('dates, columns, flags and words around a result are not part of it', () => {
  for (const line of ['Potassium (3.5-5.1) 6.8 mmol/L', 'Potassium 2026-03-12 6.8 mmol/L', 'Potassium 12/03/2026 08:15 6.8 mmol/L', 'Potassium 12.03.2026 6.8 mmol/L',
    'Potassium | 6.8 | mmol/L | 3.5-5.1', 'Potassium\t6.8\tmmol/L\t3.5-5.1', 'Potassium\tmmol/L\t6.8\t3.5-5.1', 'Potassium ..... 6.8 mmol/L', 'Potassium * 6.8 mmol/L',
    'Potassium 6.8 H mmol/L', 'Potassium HIGH 6.8 mmol/L', 'Potassium ↑ 6.8 mmol/L', 'My potassium is 6.8 mmol/L', 'Potassium level: 6.8 mmol/L']) {
    assert.deepEqual(parseLabValues(line).map(({ name, value, unit }) => [name, value, unit]), [['potassium', 6.8, 'mmol/L']], line);
  }
  assert.deepEqual(parseLabValues('Platelets 90 H 10^3/uL').map(({ value, unit }) => [value, unit]), [[90, '10^3/uL']]);
  assert.deepEqual(parseLabValues('Platelets 9010^3/uL'), []);
});

test('every number is read or reported', () => {
  assert.deepEqual(parseLabValues('Na 140 and K 6.8').map(({ name }) => name), ['na', 'k']);
  assert.deepEqual(parseLabValues('Glucose 25 (H) mmol/L').map(({ value, unit }) => [value, unit]), [[25, 'mmol/L']]);
  for (const line of ['Potassium 3.9 6.8', 'Potassium 3.9 mmol/L 6.8 mmol/L', 'Potassium 3.9 mmol/L 6.8', 'Normal potassium 6.8', 'Reference potassium 6.8', 'Potassium (6.8)']) {
    assert.deepEqual(parseLabValues(`${line}\nLDL 3`).map(({ name }) => name), ['ldl'], line);
    assert.equal(unreadParts(`${line}\nLDL 3`).length, 1, line);
  }
  assert.deepEqual(unreadParts('Glucose 5\n6.8'), ['6.8']);
  for (const line of ['Potassium 6.8 mmol/L ref: 3.5-5.1', 'LDL 4.1 mmol/L (<3.3)', '1. Glucose 5 2. LDL 3', 'Glucose 5.2 mmol/L 94 mg/dL', 'LDL 3.1 mmol/L 12 May 2026', 'Glucose 5.2 2h glucose 9',
    'Potassium 6.8 L normal range 3.5 to 5.1 mmol/L']) {
    assert.equal(parseLabValues(line).length > 0, true, line);
  }
  for (const line of ['Potassium 6.8 mmol/L ref: 3.5-5.1', 'LDL 4.1 mmol/L (<3.3)', '1. Glucose 5\n2. LDL 3', 'LDL 3.1 mmol/L 12 May 2026', 'Potassium 6.8 H normal range 3.5 to 5.1 mmol/L']) {
    assert.deepEqual(unreadParts(line), [], line);
  }
});

test('a meal or "not fasting" after the number belongs to the glucose', () => {
  for (const line of ['Glucose 7.2 mmol/L 2 h after meal', 'Glucose 7.2 mmol/L not fasting', 'Blood sugar: 7.2 mmol/L (after lunch)', 'my sugar is 7.2 mmol/L, 2 hours after eating', 'Glucose 7.2 mmol/L random']) {
    assert.deepEqual(parseLabValues(line).map(({ name, value, unit }) => [name.includes('not_fasting'), value, unit]), [[true, 7.2, 'mmol/L']], line);
    assert.deepEqual(unreadParts(line), [], line);
  }
  assert.deepEqual(parseLabValues('Glucose 5.2 mmol/L fasting').map(({ name }) => name), ['glucose']);
  assert.deepEqual(parseLabValues('Glucose 5.2 random glucose 9').map(({ name }) => name), ['glucose', 'random_glucose']);
  assert.deepEqual(parseLabValues('Glucose 7.2 after lunch K 6.8').map(({ name }) => name), ['glucose_not_fasting', 'k']);
});

test('a marker typed twice keeps both results', () => {
  const values = parseLabValues('Potassium 6.9 mmol/L\nPotassium 4.2 mmol/L\nLDL 3\nLDL 3');
  assert.deepEqual(values.map(({ name, value }) => [name, value]), [['potassium', 6.9], ['potassium', 4.2], ['ldl', 3]]);
  assert.deepEqual(JSON.parse(valuesToJson(values)), { potassium: [{ value: 6.9, unit: 'mmol/L' }, { value: 4.2, unit: 'mmol/L' }], ldl: { value: 3, unit: null } });
});

test('a water reading that can mean two numbers is asked about', () => {
  assert.equal(toReading('1.200', 10000), NaN);
  assert.equal(toReading('1,200', 10000), NaN);
  assert.equal(toReading('1200', 10000), 1200);
  assert.equal(toReading('120.5', 10000), 120.5);
  assert.equal(toReading('7,2', 14), 7.2);
  assert.equal(toReading('', 14), undefined);
  assert.equal(toReading('15', 14), NaN);
});

test('a number written before the name never goes to another marker', () => {
  for (const text of ['6.5 hemoglobin\n6.8 potassium', '6.5 hemoglobin 6.8 potassium', '6.5 g/dL hemoglobin, 6.8 mmol/L potassium', '6.5 hemoglobin; 6.8 potassium', '- 6.5 g/dL hemoglobin potassium 6.8']) {
    assert.deepEqual(parseLabValues(text), [], text);
    assert.equal(/6\.5/.test(unreadParts(text).join()) && /6\.8/.test(unreadParts(text).join()), true, text);
  }
  assert.deepEqual(unreadParts('Potassium 5.0 mmol/L, 6.8 mmol/L now'), ['6.8 mmol/L now']);
  assert.deepEqual(unreadParts('Glucose 5.4 mmol/L; 18.2 mmol/L after dinner'), ['18.2 mmol/L after dinner']);
  assert.deepEqual(unreadParts('Glucose 5.4 mmol/L, 3 months ago'), []);
  assert.deepEqual(parseLabValues('1. Potassium\n6.8 mmol/L\n2. LDL 3').map(({ name, value }) => [name, value]), [['potassium', 6.8], ['ldl', 3]]);
});

test('a value that is urgent in every unit is never a neutral badge', () => {
  assert.equal(reportBadge({ flaggedValues: [{ status: 'unknown', urgent: true }] }).tone, 'danger');
  assert.equal(reportBadge({ flaggedValues: [{ status: 'unknown', urgent: false }] }).tone, 'neutral');
});

test('the 25 in 25-hydroxy vitamin D is never the result', () => {
  for (const name of ['Vitamin D 25-Hydroxy, Total', 'Vitamin D, 25-Hydroxy', 'Vitamin D 25-Hydroxy', '25-Hydroxyvitamin D', '25-hydroxy vitamin D', '25 Hydroxy Vitamin D',
    'Vitamin D, 25-OH', 'Vitamin D (25-Hydroxy)', 'Vitamin D, 25-OH, Total', '25-Hydroxyvitamin D, Total', 'Vit D 25 hydroxy', '25-OH vitamin D']) {
    const [value, ...others] = parseLabValues(`${name} 12 ng/mL`);
    assert.deepEqual([value?.value, value?.unit, others.length, /vitamin_d|vit_d|25-oh/.test(value?.name)], [12, 'ng/mL', 0, true], `${name}: ${value?.name}`);
  }
});

test('a titre, a power of ten or a dipstick result is not read as its first digit', () => {
  for (const text of ['ANA 1:320', 'ANA titer 1 : 320', 'Colonies 10^5', 'Protein 3+']) {
    assert.deepEqual(parseLabValues(text), [], text);
    assert.equal(unreadParts(text).length, 1, text);
  }
  assert.equal(parseLabValues('Potassium 6.8+')[0].value, 6.8);
});

test('a correction never replaces a photo reading with less', () => {
  assert.equal(replacesReport({ source: 'LOCAL_FALLBACK' }, { source: 'GEMINI' }), false);
  assert.equal(replacesReport({ source: 'GEMINI' }, { source: 'GEMINI' }), true);
  assert.equal(replacesReport({ source: 'LOCAL_FALLBACK' }, { source: 'EXA' }), true);
});
