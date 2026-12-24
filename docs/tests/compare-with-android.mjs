// Compares this engine with what the Android app's own code gives. Usage:
//   node tests/compare-with-android.mjs golden.tsv
// golden.tsv comes from tests/Dump.kt, compiled together with the Android sources (see README.md).
import { readFileSync } from 'node:fs';
import { MODELS, ODEH, Sky, YALLOP, modelNamed, phaseIndex } from '../js/sky.js';
import { crescentOn, moonriseOn, newMoonOf } from '../js/evenings.js';
import { CalendarModel, COUNTRIES, DateConverter, MonthCalendar, YearAhead, countryOf, globalCalendarRule, month, sightingRule, ummAlQuraRule, toDays } from '../js/hijri.js';
import { WORLD, gridOf, paintShare } from '../js/visibility-map.js';

const spots = JSON.parse(readFileSync(new URL('../data/spots.json', import.meta.url)));
const spot = key => spots[key].map(([lat, lon]) => ({ lat, lon, elev: 0 }));
const places = {
  'Europe/London': [51.51, -0.13], 'Asia/Riyadh': [21.42, 39.83], 'Pacific/Apia': [-13.83, -171.77], 'America/New_York': [40.71, -74.01],
  'Asia/Jakarta': [-6.2, 106.85], 'Europe/Oslo': [69.65, 18.96], 'Pacific/Kiritimati': [1.87, -157.4], 'America/Bogota': [4.6, -74.1, 2600],
};
const at = ([lat, lon, elev = 0]) => ({ lat, lon, elev });
const wrong = {}, count = {}, worst = {};
const check = (kind, ok, detail) => {
  count[kind] = (count[kind] ?? 0) + 1;
  if (!ok) (wrong[kind] ??= []).push(detail);
};
const near = (kind, a, b, most, detail) => {
  const off = a === null || b === null || isNaN(b) ? (a === b || (a === null && isNaN(b)) ? 0 : Infinity) : Math.abs(a - b);
  worst[kind] = Math.max(worst[kind] ?? 0, off);
  check(kind, off <= most, `${detail}: ${a} for ${b}`);
};
const CERTAINTY = { CONFIRMED: 'confirmed', SET_BY_PERSON: 'set_by_you', PRINTED: 'printed', CALCULATED: 'calculated', UMM_AL_QURA: 'umm_al_qura_short', PREDICTED: 'predicted' };

const by = { E: [], M: [], C: [], Y: [], D: [], V: [] };
for (const line of readFileSync(process.argv[2], 'utf8').trim().split('\n')) {
  const f = line.split('\t');
  by[f[0]].push(f.slice(1));
}

for (const [zone, date, moonrise, newMoon, ...v] of by.E) {
  const p = at(places[zone]), c = crescentOn(+date, p, zone), where = `${zone} ${date}`;
  near('moonrise (s)', moonriseOn(+date, p, zone), moonrise === 'null' ? NaN : +moonrise, 1, where);
  near('new moon (s)', newMoonOf(+date, zone), +newMoon, 1, where);
  if (v[0] === 'null') { check('no sunset', c === null, where); continue; }
  const [y, o] = MODELS.map(m => m.measures(c)), s = c.skyAtBestTime;
  near('sunset (s)', c.sunset, +v[0], 1, where);
  near('moonset (s)', c.moonset, v[1] === 'null' ? NaN : +v[1], 1, where);
  check('state', c.state === v[2], where);
  const angles = [c.altitude, c.elongation, null, c.sky.sunAltitude(p), c.sky.elongationFrom(p), c.sky.moonRadiusFrom(p), y.height, y.width,
    o.height, o.width, o.elongation, o.sideways, YALLOP.score(c), ODEH.score(c)];
  angles.forEach((a, i) => { if (a !== null) near('angles and scores', a, +v[3 + i], 1e-5, `${where} #${i}`); });
  check('zones', (YALLOP.zoneOf(c)?.letter ?? 'null') === v[17] && (ODEH.zoneOf(c)?.letter ?? 'null') === v[18], where);
  near('lit side', s.litSideDirection(p), +v[19], 1e-4, where);
  near('illumination', c.sky.illumination, +v[20], 1e-7, where);
  check('phase name', phaseIndex(c.sky) === +v[21], where);
}

const test = (more = {}) => ({ sighting: 'BY_EYE', model: 'YALLOP', altitude: null, elongation: null, lag: null, age: null, ...more });
const rules = {
  UAQ: ummAlQuraRule, LOCAL: sightingRule([at(places['Europe/London'])], test()), KHGT: globalCalendarRule(spot('GRID_AMERICAS')),
  AFRICA: sightingRule(spot('AFRICA'), test({ model: 'ODEH', sighting: 'WITH_OPTICAL_AID' })), WORLD: sightingRule(spot('WORLD'), test()),
  CUSTOM: sightingRule(spot('EUROPE'), test({ sighting: null, altitude: 3, elongation: 6.4 })),
  CUSTOM2: sightingRule(spot('SA'), test({ sighting: 'BY_EYE_ONCE_FOUND', model: 'ODEH', lag: 30, age: 15 })),
};
for (const c of COUNTRIES) rules[c.code] = c;
const calendars = {};
for (const [name, m, date, certainty] of by.M) {
  const calendar = calendars[name] ??= new MonthCalendar(rules[name], new Map(), month(1440, 1), month(name.length < 4 || name === 'X-EAST' ? 1470 : 1455, 12));
  const start = calendar.startOf(+m);
  check(`month starts, ${name}`, start.date === +date && start.certainty === CERTAINTY[certainty], `${m}: ${start.date} for ${date}`);
}

const today = toDays(2026, 12, 24);
const known = new Map([[month(1448, 7), { date: toDays(2026, 12, 11), source: 'x' }], [month(1448, 3), { date: toDays(2026, 8, 15), source: null }]]);
const models = {};
for (const [code, hijriFirst, around, index, date, m, day, certainty, events, blanks, weeks, changes] of by.C) {
  const key = code + hijriFirst + around;
  const model = models[key] ??= new CalendarModel({ today, rule: countryOf(code), known, hijriFirst: hijriFirst === 'true' }).around(+around);
  const page = model.page(+index), d = page.days.find(x => x.date === +date);
  check('calendar days', d && d.hijri.month === +m && d.hijri.day === +day && d.certainty === CERTAINTY[certainty] && d.events.join().toUpperCase() === events &&
    page.blanks === +blanks && page.weeks === +weeks && `[${page.changes.join(', ')}]` === changes, `${key} ${date} ${events}`);
}
const years = {}, converters = {};
for (const [code, event, date, certainty] of by.Y) {
  const year = years[code] ??= new YearAhead(today, countryOf(code), known);
  check('year ahead', year.bigDays.some(d => d.event.toUpperCase() === event && d.date === +date && d.certainty === CERTAINTY[certainty]), `${code} ${event}`);
}
for (const [code, date, m, day, back, times] of by.D) {
  const c = converters[code] ??= new DateConverter(today, countryOf(code), known), h = c.toHijri(+date);
  const next = c.nextTimes(h, 3).map(t => `${t.date},${t.hijri.month},${t.hijri.day},${t.certainty}`).join(';');
  const wanted = (times ?? '').split(';').filter(Boolean).map(t => t.replace(/[A-Z_]+$/, x => CERTAINTY[x])).join(';');
  check('converter', h.month === +m && h.day === +day && c.toGregorian(h) === +back && next === wanted, `${code} ${date} ${next} / ${wanted}`);
}
const maps = {};
for (const [date, model, row, squares] of by.V) {
  const grid = gridOf(WORLD, 0.5);
  if (!maps[date]) {
    const started = performance.now(), shares = [0, 1, 2].map(share => paintShare({ date: +date, model, grid, share, shares: 3 }));
    maps[date] = shares[0].map((x, i) => Math.min(x, shares[1][i], shares[2][i]));
    console.log(`map of ${date}: ${Math.round(performance.now() - started)} ms on one thread`);
  }
  const mine = [...maps[date].subarray(row * 720, row * 720 + 720)].map(x => String.fromCharCode(97 + x)).join('');
  check('map rows', mine === squares, `${date} row ${row}`);
}

for (const kind in count) {
  const bad = wrong[kind]?.length ?? 0;
  console.log(`${bad ? 'WRONG' : 'ok   '} ${kind}: ${count[kind] - bad} of ${count[kind]}${worst[kind] === undefined ? '' : `, furthest off ${worst[kind].toPrecision(2)}`}`);
  if (bad) console.log('      ' + wrong[kind].slice(0, 4).join('\n      '));
}
process.exitCode = Object.keys(wrong).length ? 1 : 0;
