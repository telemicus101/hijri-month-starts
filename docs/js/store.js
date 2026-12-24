// Everything that Ahilla remembers. It stays in this browser and is sent nowhere.
import {
  COUNTRIES, countryOf, finalRule, globalCalendarRule, hasCondition, parseDate, sightingRule, table, toDays, ummAlQuraRule,
} from './hijri.js';
import { solarDate } from './evenings.js';
import { isZone } from './zones.js';

/** Shown inside Claude, the page can't reach other websites, print, or see where it is. */
export const isInsideClaude = 'claude' in window;
const STARTS_ADDRESS = 'https://raw.githubusercontent.com/telemicus101/hijri-month-starts/main/month-starts.json';
const PREFIX = 'ahilla.';

export let storageProblem = null;
export function read(key, otherwise) {
  try {
    return JSON.parse(localStorage.getItem(PREFIX + key)) ?? otherwise;
  } catch {
    return otherwise;
  }
}
export function write(key, value) {
  try {
    localStorage.setItem(PREFIX + key, JSON.stringify(value));
    storageProblem = null;
  } catch {
    let isFull = false;
    try {
      isFull = !!localStorage;
    } catch { /* there is no storage at all */ }
    storageProblem = isFull ? 'not_saved' : 'no_storage';
  }
}

// ---- Settings ----

const countryHere = () => {
  for (const name of navigator.languages ?? []) {
    const region = name.split('-').find((part, index) => index > 0 && /^[A-Z]{2}$/.test(part));
    if (countryOf(region)) return region;
  }
  return 'SA';
};
/** Those of Indonesia and its neighbours, as a start. */
const FIRST_LIMITS = { sighting: null, model: 'YALLOP', altitude: 3, elongation: 6.4, lag: null, age: null };
const FIRST_SETTINGS = {
  country: countryHere(), method: 'AUTHORITY', region: null, sighting: 'BY_EYE', methodModel: 'YALLOP', published: 'UMM_AL_QURA',
  limits: FIRST_LIMITS, reach: 'MY_PLACE', waits: true, place: null, timesByDevice: false, model: 'YALLOP', units: 'DECIMAL_METRES',
  detailed: false, weather: false, hijriFirst: false, commemorations: true, theme: 'DEVICE',
};
export const settings = { ...FIRST_SETTINGS, ...read('settings', {}) };
if (!countryOf(settings.country)) settings.country = FIRST_SETTINGS.country;
if (!hasCondition(settings.limits)) settings.limits = FIRST_LIMITS;
export function change(changes) {
  Object.assign(settings, changes);
  write('settings', settings);
}
export const country = () => countryOf(settings.country);

// ---- Places: { name, country, lat, lon, elev, zone } ----

/** Two with the same key are the same place. */
export const placeKey = p => `${p.name}|${p.lat}|${p.lon}|${p.elev ?? 0}`;
const isSame = (a, b) => placeKey(a) === placeKey(b);
export const isPlace = p => !!p && typeof p.name === 'string' && Math.abs(p.lat) <= 90 && Math.abs(p.lon) <= 180 && isZone(p.zone);
const MOST_COMPARED = 8, MOST_RECENT = 6;

/** saved is a list of { label, place }; the others are lists of places. */
export const places = {
  saved: [], used: [], compared: [], defaultPlace: null, ...read('places', {}),

  keep() {
    write('places', { saved: this.saved, used: this.used, compared: this.compared, defaultPlace: this.defaultPlace });
  },
  find(p) { return this.saved.find(s => isSame(s.place, p)); },
  labelOf(p) { return this.find(p)?.label ?? p.name; },
  isDefault(p) { return !!this.defaultPlace && isSame(this.defaultPlace, p); },
  use(p) {
    change({ place: p });
    this.used = [p, ...this.used.filter(other => !isSame(other, p))].slice(0, 20);
    this.keep();
  },
  save(p) {
    if (!this.find(p)) this.saved.push({ label: p.name, place: p });
    this.keep();
  },
  rename(p, label) {
    this.find(p).label = label.replace(/\s+/g, ' ').trim() || p.name;
    this.keep();
  },
  remove(p) {
    if (this.isDefault(p)) this.defaultPlace = null;
    this.saved = this.saved.filter(s => !isSame(s.place, p));
    this.keep();
  },
  makeDefault(p) {
    this.defaultPlace = p;
    if (p) this.save(p);
    this.keep();
  },
  get recent() { return this.used.filter(p => !this.find(p)).slice(0, MOST_RECENT); },
  forgetRecent(p) {
    this.used = this.used.filter(other => !isSame(other, p));
    this.keep();
  },
  forgetAllRecent() {
    this.used = [];
    this.keep();
  },
  compare(p) {
    this.compared = [...this.compared.filter(other => !isSame(other, p)), p].slice(-MOST_COMPARED);
    this.keep();
  },
  stopComparing(p) {
    this.compared = this.compared.filter(other => !isSame(other, p));
    this.keep();
  },
};

// ---- The sightings log. Lines are only ever added, so nothing can be changed without leaving a trace. ----

/** Entries: { kind, written, evening, place, seenWith, source, authority, announcedAt, country, month, start, note, replaces }. */
const RECORDS = ['SEEN', 'NOT_SEEN', 'CLOUDY', 'ANNOUNCEMENT'];
export const log = {
  lines: read('log', []),
  /** Every line with its number, oldest first. */
  history() { return this.lines.map((line, index) => ({ ...line, number: index + 1 })); },
  /** The records that count, newest evening first: not those that were corrected or withdrawn. */
  records() {
    const all = this.history(), replaced = new Set(all.map(line => line.replaces).filter(Boolean));
    return all.filter(line => RECORDS.includes(line.kind) && !replaced.has(line.number))
      .sort((a, b) => b.evening - a.evening || b.number - a.number);
  },
  add(line) {
    // Another tab may have written something in the meantime.
    const kept = read('log', []);
    if (kept.length > this.lines.length) this.lines = kept;
    const { number, ...entry } = line;
    this.lines.push({ ...entry, written: Math.floor(Date.now() / 1000) });
    write('log', this.lines);
  },
};

// ---- Month starts ----

/** No announcement has ever been this far from the Umm al-Qura calendar, so it must be a mistake. */
const MOST_DAYS_FROM_TABLE = 3;
/** Reads the list of announced month starts. Throws if it is damaged, and skips entries that make no sense. */
export function parseStarts(file) {
  if (!(file.format <= 1)) throw new Error('This file is for a newer version of the app');
  const updated = Date.parse(file.updated) / 1000, byCountry = {};
  if (!updated) throw new Error('This file has no date');
  for (const { code } of COUNTRIES) {
    const known = byCountry[code] = new Map();
    for (const entry of file.countries[code]?.months ?? []) {
      const [year, number] = String(entry.month).split('-').map(Number), m = year * 12 + number - 1;
      if (!/^\d{4}-\d\d-\d\d$/.test(entry.start) || !(number >= 1 && number <= 12)) continue;
      const date = parseDate(entry.start);
      if (!(Math.abs(table.startOf(m) - date) <= MOST_DAYS_FROM_TABLE)) continue;
      if (typeof entry.source !== 'string' || !entry.source.startsWith('https://')) continue;
      known.set(m, { date, source: entry.source });
    }
  }
  return { updated, byCountry };
}

export let starts = { updated: 0, byCountry: Object.fromEntries(COUNTRIES.map(c => [c.code, new Map()])) };
function accept(file) {
  const found = parseStarts(file);
  if (found.updated <= starts.updated) return false;
  starts = found;
  return true;
}
let spots = {};
const fetchJson = async (address, options) => {
  const answer = await fetch(address, options);
  if (!answer.ok) throw new Error(`${address} gave ${answer.status}`);
  return answer.json();
};
export const loadData = name => fetchJson(new URL(`../data/${name}.json`, import.meta.url));

/** Loads what the calendar needs. */
export async function loadStarts() {
  const [shipped, areas] = await Promise.all([loadData('month-starts'), loadData('spots')]);
  spots = areas;
  accept(shipped);
  try {
    const saved = read('starts', null);
    if (saved) accept(saved);
  } catch { /* the shipped list is still good */ }
}
/** Downloads the list if the last download was hours ago. Gives true if there was something new. */
export async function updateStarts() {
  const since = Date.now() - read('startsTried', 0);
  if (isInsideClaude || !navigator.onLine || (since >= 0 && since < 6 * 3600_000)) return false;
  try {
    const file = await fetchJson(STARTS_ADDRESS, { credentials: 'omit', referrerPolicy: 'no-referrer' });
    write('startsTried', Date.now());
    if (!accept(file)) return false;
    write('starts', file);
    return true;
  } catch {
    return false; // The last good list is kept.
  }
}
export const announcedIn = code => starts.byCountry[code];

/** Whether both months can begin on these days, when every month has 29 or 30 days. */
function fits(m, date, other, otherDate) {
  const months = Math.abs(other - m), days = Math.abs(date - otherDate);
  return days >= months * 29 && days <= months * 30;
}
/** The month starts that the person set, for each country. */
export const own = {
  starts: read('own', {}),
  kept: read('kept', []),
  setIn(code) { return new Map(Object.entries(this.starts[code] ?? {}).map(([m, date]) => [+m, date])); },
  /** Sets when a month begins, or forgets it if date is null. */
  set(code, m, date) {
    const mine = this.setIn(code);
    if ((mine.get(m) ?? null) !== date) log.add({ kind: 'MONTH_SET', country: code, month: m, start: date });
    if (date === null) {
      mine.delete(m);
    } else {
      // The newest choice pushes out older ones that it rules out.
      for (const [other, otherDate] of mine) if (!fits(m, date, other, otherDate)) mine.delete(other);
      mine.set(m, date);
    }
    this.starts[code] = Object.fromEntries(mine);
    this.kept = this.kept.filter(key => key !== `${code} ${m}`);
    write('own', this.starts);
    write('kept', this.kept);
  },
  /** Whether the person chose to keep their own date although a different one was announced. */
  isKept(code, m) { return this.kept.includes(`${code} ${m}`); },
  keep(code, m) {
    this.kept.push(`${code} ${m}`);
    write('kept', this.kept);
  },
};
/** Every month start that is known: announced, unless that isn't wanted, or set by the person, which wins. */
export function knownStarts(code, withAnnounced = true) {
  const announced = withAnnounced ? announcedIn(code) : new Map(), known = new Map(announced);
  for (const [m, date] of own.setIn(code)) {
    const isPossible = [...announced].every(([other, start]) => other === m || fits(m, date, other, start.date));
    if (announced.get(m)?.date !== date && isPossible) known.set(m, { date, source: null });
  }
  return known;
}

// ---- How the calendar begins its months ----

export const METHODS = ['AUTHORITY', 'LOCAL', 'REGIONAL', 'GLOBAL', 'CALCULATED', 'CUSTOM'];
export const REGIONS = ['MIDDLE_EAST', 'AFRICA', 'EUROPE', 'SOUTH_ASIA', 'EAST_ASIA', 'AMERICAS'];
export const FARTHEST_LATITUDE = 60;
export const countriesWithSpots = () => Object.keys(spots).filter(name => name.length === 2);
export const regionInUse = () => [settings.region, settings.place?.country].find(area => area && spots[area]) ?? 'WORLD';
const spotsIn = area => spots[area].map(([lat, lon]) => ({ lat, lon, elev: 0 }));
/** The place to work out the sky for, by the date that its clocks keep. */
function lookout(p) {
  const date = toDays(2027, 1, 1), daysBehind = date - solarDate(date, p, p.zone);
  return {
    lat: Math.min(Math.max(p.lat, -FARTHEST_LATITUDE), FARTHEST_LATITUDE), lon: p.lon + 360 * daysBehind, elev: p.elev ?? 0,
  };
}
export const usesAnnouncements = () => settings.method === 'AUTHORITY' || settings.waits;
/** The rule of any method with the choices that were made, for comparing them. */
export function ruleOf(method) {
  const prediction = { sighting: settings.sighting, model: settings.methodModel };
  switch (method) {
    case 'LOCAL': return sightingRule([lookout(settings.place)], prediction);
    case 'REGIONAL': return sightingRule(spotsIn(regionInUse()), prediction);
    case 'GLOBAL': return sightingRule(spotsIn('WORLD'), prediction);
    case 'CALCULATED': return settings.published === 'UMM_AL_QURA' ? ummAlQuraRule : globalCalendarRule(spotsIn('GRID_AMERICAS'));
    case 'CUSTOM': return sightingRule(
      settings.reach === 'MY_PLACE' ? [lookout(settings.place)] : spotsIn(settings.reach === 'WORLD' ? 'WORLD' : regionInUse()), settings.limits,
    );
    default: return country();
  }
}
/** What the calendar is made from. Every screen that shows "the" calendar must use this one. */
export function calendarBasis() {
  const rule = ruleOf(settings.method);
  return { rule: usesAnnouncements() ? rule : finalRule(rule), known: knownStarts(settings.country, usesAnnouncements()) };
}

// ---- A copy of everything ----

const KEPT = ['settings', 'places', 'log', 'own', 'kept'];
export const backup = () => JSON.stringify({ app: 'ahilla-web', format: 1, ...Object.fromEntries(KEPT.map(key => [key, read(key, null)])) }, null, 1);
/** Puts back what backup() gave. The page must be loaded again after it. Throws if the text is something else. */
export function restore(text) {
  const copy = JSON.parse(text);
  if (copy?.app !== 'ahilla-web' || copy.format !== 1) throw new Error('Not a copy');
  if (copy.settings?.place && !isPlace(copy.settings.place)) throw new Error('Not a place');
  if (copy.log && !Array.isArray(copy.log)) throw new Error('Not a log');
  for (const key of KEPT) if (copy[key]) write(key, copy[key]); else forget(key);
}
const forget = key => {
  try {
    localStorage.removeItem(PREFIX + key);
  } catch { /* nothing is kept */ }
};
export const forgetEverything = () => [...KEPT, 'starts', 'startsTried', 'noted', 'weather'].forEach(forget);
