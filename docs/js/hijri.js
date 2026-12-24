// The Hijri calendar: the same rules, tables and events as the Android app's hijri/ package.
//
// A date is a number of days since 1970. A month is one number too, year * 12 + (month - 1), so the
// month after it is month + 1. monthYear() and monthNumber() take it apart.
import { Aid, Crescent, DAY, ODEH, Sky, YALLOP, place } from './sky.js';

export const month = (year, number) => year * 12 + number - 1;
export const monthYear = m => Math.floor(m / 12);
export const monthNumber = m => m - monthYear(m) * 12 + 1;
const RAMADAN = 9, SHAWWAL = 10, DHU_AL_HIJJA = 12;
const isMonthOfWorship = m => [RAMADAN, SHAWWAL, DHU_AL_HIJJA].includes(monthNumber(m));
const clamp = (x, low, high) => Math.min(Math.max(x, low), high);

export const toDays = (year, number, day) => {
  const date = new Date(0);
  date.setUTCFullYear(year, number - 1, day);
  return Math.round(date.getTime() / 86400000);
};
export function fromDays(date) {
  const d = new Date(date * 86400000);
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1, day: d.getUTCDate(), weekday: d.getUTCDay() };
}
export const parseDate = text => toDays(...text.split('-').map(Number));
export const isoDate = date => new Date(date * 86400000).toISOString().slice(0, 10);

/** Where the last of the sorted starts is that is not after a date, or -1. */
function lastStart(starts, date) {
  let low = 0, high = starts.length;
  while (low < high) {
    const middle = (low + high) >> 1;
    if (starts[middle] <= date) low = middle + 1; else high = middle;
  }
  return low - 1;
}

// ---- The published Umm al-Qura calendar, 1300 to 1500 AH ----

/** One 3-digit hex number per year. Bit 0 is Muharram; a set bit means the month has 30 days. */
const MONTH_LENGTHS = `555 2ab 937 2b6 576 36c b55 aaa 956 49e 95d 2ba 5b5 3aa b4b a96 52e 2ad 56d b5a
  752 f25 e8a d16 a56 ab5 6b4 da9 b92 b25 64b a9b 35a 6d9 5d4 da5 d4a a95 536 975
  2f4 6e9 6d4 6a9 535 25d 4bd 9ba 3b4 b69 b2a a55 4ad a5d 2da 6d9 eaa e94 d2a c56
  4ae a6d 56a d55 d4a a93 52b a5b 53a 6b5 ea9 d52 d29 a55 4ad 56d aea 6e4 ed1 da2
  aaa 95a 2da 5b9 bb2 764 6c9 555 2ab 4db aba 5b4 da9 d52 aa5 92d 26d 8ed 2da ad5
  aa5 a4b 497 937 2b6 975 d69 d52 c95 92b 25b 4db 9d5 5d2 da5 d4a a95 54d aad 3aa
  bd2 bc4 b89 a95 52d 5ad b6a 6d4 dc9 d92 aa6 956 2ae 56d 36a b55 aaa 94d 49d 95d
  2ba 5b5 5aa d55 a9a 92e 26e 55d ada 6d4 6a5 54b a97 54e aae 5ac ba9 d92 b25 64b
  cab 55a b55 6d2 ea5 e4a a95 52d aad 36c 759 6d2 695 52d a5b 4ba 9ba 3b4 b69 b52
  aa6 4b6 96d 2ec 6d9 eb2 d54 d2a a56 4ae 96d d6a b54 b29 a93 52b a57 536 ab5 6aa
  e93`;
const TABLE_START = (() => {
  const starts = [toDays(1882, 11, 12)];
  for (const hex of MONTH_LENGTHS.split(/\s+/)) {
    const bits = parseInt(hex, 16);
    for (let i = 0; i < 12; i++) starts.push(starts.at(-1) + (bits >> i & 1 ? 30 : 29));
  }
  return starts;
})();
const TABLE_FIRST = month(1300, 1);

export const table = {
  firstDate: TABLE_START[0],
  lastDate: TABLE_START.at(-1) - 1,
  firstYear: 1300,
  lastYear: 1500,
  monthOf: date => TABLE_FIRST + lastStart(TABLE_START, date),
  startOf: m => TABLE_START[m - TABLE_FIRST],
};

// ---- How sure the start of a month is ----

export const Certainty = {
  CONFIRMED: 'confirmed', SET_BY_PERSON: 'set_by_you', PRINTED: 'printed',
  CALCULATED: 'calculated', UMM_AL_QURA: 'umm_al_qura_short', PREDICTED: 'predicted',
};

// ---- Rules: ways of telling when a month begins, for when nobody has confirmed it ----
// predictStart(month, previousStart) gives a date 29 or 30 days after the month before began.

/** The printed Umm al-Qura calendar for every month, whatever Saudi Arabia announces. */
export const ummAlQuraRule = {
  predictStart: (m, previous) => clamp(table.startOf(m), previous + 29, previous + 30),
  certaintyOf: () => Certainty.PREDICTED,
};

/** The same dates as a rule, but as the calendar itself and not as a forecast of what will be announced. */
export const finalRule = rule => ({ predictStart: (m, previous) => rule.predictStart(m, previous), certaintyOf: () => Certainty.CALCULATED });

const PLACES = {
  morocco: place(23.68, -15.96), mecca: place(21.42, 39.83), cairo: place(30.04, 31.24), aceh: place(5.47, 95.24),
  cornwall: place(50.1, -5.5), canary_islands: place(28.1, -17.2), dakar: place(14.7, -17.5),
  walvis_bay: place(-22.9, 14.5), cape_town: place(-33.9, 18.4),
};
for (const [key, p] of Object.entries(PLACES)) p.key = key;
export const MECCA = PLACES.mecca;

/** Many more people look before the months of worship, so then it is enough that the crescent is just possible to see. */
const isProbablySeen = (evening, m) => evening.visibility >= (isMonthOfWorship(m) ? 2.0 : 3.5);

/** A country, or a region, whose calendar can be followed. Country.kt explains where each limit comes from. */
function country(code, key, places, beginsAfter, more = {}) {
  return {
    code, key, places,
    predictStart(m, previous) { return previous + (beginsAfter(this.crescentBefore(previous), m) ? 29 : 30); },
    certaintyOf: () => Certainty.PREDICTED,
    /** The Moon on the evening that decides the next month, from whichever place has the best view. */
    crescentBefore(previous) {
      return places.map(p => Crescent.on(previous + 28, p)).reduce((a, b) => b.visibility > a.visibility ? b : a);
    },
    ...more,
  };
}

export const COUNTRIES = [
  country('MA', 'morocco', [PLACES.morocco], e => e.visibility >= 4.65),
  country('SA', 'saudi_arabia', [PLACES.mecca], () => false, {
    predictStart: ummAlQuraRule.predictStart,
    certaintyOf: m => isMonthOfWorship(m) ? Certainty.PREDICTED : Certainty.PRINTED,
  }),
  country('EG', 'egypt', [PLACES.cairo], e => e.isNewMoonPast && e.lagMinutes >= 12),
  country('ID', 'indonesia', [PLACES.aceh], e => e.altitude >= 3.0 && e.elongation >= 6.4 - 0.01),
  country('GB', 'uk', [PLACES.cornwall, PLACES.morocco, PLACES.cape_town], isProbablySeen),
  country('X-EAST', 'east', [PLACES.canary_islands, PLACES.dakar, PLACES.walvis_bay, PLACES.cape_town], isProbablySeen),
];
export const countryOf = code => COUNTRIES.find(c => c.code === code);

/** What counts as seeing the crescent: the hardest aid that is still accepted. */
export const SIGHTINGS = { BY_EYE: Aid.PERHAPS_BY_EYE, BY_EYE_ONCE_FOUND: Aid.OPTICAL_FIRST, WITH_OPTICAL_AID: Aid.OPTICAL_ONLY };
const model = name => name === 'ODEH' ? ODEH : YALLOP;

/** Limits: { sighting, model, altitude, elongation, lag, age }, each but the model null if it does not matter. */
export const hasCondition = test => !!test.sighting || [test.altitude, test.elongation, test.lag, test.age].some(x => x > 0);
const neededElongation = test => Math.max(test.elongation ?? 0, test.sighting ? 5 : 0);

/** The new moon must always have passed and the Moon must set after the Sun, so a conjunction alone never begins a month. */
export function passes(test, crescent) {
  if (!crescent.isNewMoonPast || !hasCondition(test)) return false;
  if (crescent.elongation < neededElongation(test)) return false;
  if (test.altitude != null && crescent.altitude < test.altitude) return false;
  if (crescent.moonset === null) return false;
  if (test.lag != null && crescent.lag / 60 < test.lag) return false;
  if (test.age != null && crescent.age / 3600 < test.age) return false;
  if (!test.sighting) return true;
  // Not zoneOf, because a very old crescent still counts here.
  return model(test.model).zone(model(test.model).score(crescent)).aid <= SIGHTINGS[test.sighting];
}

/** Whether the new Moon can be this far from the Sun by sunset in the westernmost spot. This saves most of the work. */
function canReach(elongation, evening, spots) {
  const west = spots.reduce((least, p) => Math.min(least, p.lon), Infinity);
  const sky = new Sky((evening + 1) * DAY - Math.trunc(west * 240));
  return sky.phaseAngle < 180 && sky.elongation >= elongation;
}

const answers = new Map();
function remember(key, work) {
  if (!answers.has(key)) answers.set(key, work());
  return answers.get(key);
}

/** A month begins when the crescent passes a test on the 29th evening in one of the spots. */
export function sightingRule(spots, test) {
  const waitFor = !test.sighting && neededElongation(test) < 6 ? 0 : neededElongation(test);
  const name = JSON.stringify([spots.length, spots[0], spots.at(-1), test]);
  return {
    isSighting: true,
    certaintyOf: () => Certainty.PREDICTED,
    predictStart(m, previous) { return previous + (this.isSeenOn(previous + 28) ? 29 : 30); },
    isSeenOn: evening => remember(name + evening, () => canReach(waitFor, evening, spots) && spots.some(p => {
      const crescent = Crescent.on(evening, p);
      return !!crescent && passes(test, crescent);
    })),
    /** The crescent that the model rates best, if one is up anywhere. If any passes the test, this one does. */
    bestCrescent(evening) {
      const up = spots.map(p => Crescent.on(evening, p)).filter(c => c?.isUp);
      const passing = up.filter(c => passes(test, c)), from = passing.length ? passing : up, by = model(test.model);
      return from.length ? from.reduce((a, b) => by.score(b) > by.score(a) ? b : a) : null;
    },
  };
}

const GISBORNE = place(-38.66, 178.02);

/** When the Sun is 18 degrees below the horizon in the first city of New Zealand to see the dawn. */
function dawnInNewZealand(date) {
  let light = date * DAY + DAY / 2 - Math.trunc(GISBORNE.lon * 240), dark = light - DAY / 2;
  while (light - dark > 30) {
    const middle = dark + Math.trunc((light - dark) / 2);
    if (new Sky(middle).sunAltitude(GISBORNE) < -18) dark = middle; else light = middle;
  }
  return light;
}

/** The Global Hijri Calendar of the congress in Istanbul in 2016. SightingRules.kt gives its rule in words. */
export function globalCalendarRule(america) {
  const isMet = evening => remember('global' + evening, () => {
    if (!canReach(8, evening, america)) return false;
    const midnight = (evening + 1) * DAY;
    let isFirst = true;
    for (const p of america) {
      const c = Crescent.on(evening, p);
      if (!c || !c.isNewMoonPast || c.elongation < 8 || c.elongation > 90 || c.sky.moonAltitudeFromCentre(p) < 5) continue;
      if (isFirst && c.newMoon < dawnInNewZealand(evening + 1)) return true;
      isFirst = false;
      if (c.sunset < midnight) return true;
    }
    return false;
  });
  return { certaintyOf: () => Certainty.PREDICTED, predictStart: (m, previous) => previous + (isMet(previous + 28) ? 29 : 30) };
}

// ---- The calendar ----

/**
 * The months by a rule from first to last. known maps a month to { date, source }, with no source if the
 * person set it. Predictions fill the gaps and always leave each month 29 or 30 days long.
 */
export class MonthCalendar {
  constructor(rule, known, first, last) {
    this.rule = rule;
    this.known = known;
    this.first = first - 6; // Predictions settle onto the Moon within a few months.
    const starts = this.starts = [];
    for (let m = this.first; m <= last + 1; m++) {
      starts.push(known.get(m)?.date ?? (starts.length ? rule.predictStart(m, starts.at(-1)) : table.startOf(m)));
    }
    // An announcement can show that the predictions just before it were a day out. Correct them.
    for (let i = starts.length - 2; i >= 0; i--) {
      if (!known.has(this.first + i)) starts[i] = clamp(starts[i], starts[i + 1] - 30, starts[i + 1] - 29);
    }
  }

  startOf(m) {
    const known = this.known.get(m);
    return {
      month: m, date: this.starts[m - this.first], source: known?.source ?? null,
      certainty: known ? known.source ? Certainty.CONFIRMED : Certainty.SET_BY_PERSON : this.rule.certaintyOf(m),
    };
  }

  dateOf(date) {
    const index = lastStart(this.starts, date);
    if (index < 0 || index >= this.starts.length - 1) throw new RangeError('Outside this calendar');
    return { month: this.first + index, day: date - this.starts[index] + 1 };
  }

  /** The two days on which a month can begin, and the evening that decides it. */
  choiceFor(m) {
    const evening = this.startOf(m - 1).date + 28;
    return { month: m, evening, ifSeen: evening + 1, ifNotSeen: evening + 2 };
  }

  /** The choice for the month that begins next, or for this month until its own 29th day. */
  choiceOn(today) {
    const date = this.dateOf(today);
    return this.choiceFor(date.day >= 29 ? date.month + 1 : date.month);
  }
}

/** The months around today by the person's rule, and the printed Umm al-Qura calendar beyond them. */
class LongCalendar {
  constructor(near, nearFirst, nearLast, rule, first, last) {
    Object.assign(this, { near, nearFirst, nearLast, rule });
    if (first >= nearFirst && last <= nearLast) return;
    // Fixing the near months keeps every month at the seam 29 or 30 days long.
    const fixed = new Map();
    for (let m = nearFirst; m <= nearLast; m++) fixed.set(m, { date: near.startOf(m).date, source: null });
    this.far = new MonthCalendar(ummAlQuraRule, fixed, first, last);
  }

  startOf(m) {
    if (m >= this.nearFirst && m <= this.nearLast) return this.near.startOf(m);
    const certainty = this.rule.certaintyOf(m) === Certainty.PRINTED ? Certainty.PRINTED : Certainty.UMM_AL_QURA;
    return { month: m, date: this.far.startOf(m).date, certainty, source: null };
  }

  dateOf(date) { return (this.far ?? this.near).dateOf(date); }
}

// ---- Events ----

/** The days that Sunni Muslims mark, most important first. look says how the list shows each. */
export const EVENTS = {
  islamic_new_year: { look: 'crescent' }, tasua: { look: 'fasting' }, ashura: { look: 'fasting' },
  mawlid: { look: 'mosque', isCommemoration: true }, isra_miraj: { isCommemoration: true }, mid_shaban: { isCommemoration: true },
  ramadan_start: { look: 'lantern' }, last_ten_nights: {}, laylat_al_qadr: {}, eid_al_fitr: { look: 'mosque' },
  six_days_of_shawwal: { look: 'fasting' }, ten_days_of_dhu_al_hijja: {}, hajj_begins: { look: 'kaaba' },
  day_of_arafah: { look: 'mountain' }, arafah_fasting: { look: 'fasting' }, eid_al_adha: { look: 'kaaba' },
  tashreeq: {}, white_day: { look: 'white' }, first_of_month: {},
};
const ON = {
  1: { 1: ['islamic_new_year'], 9: ['tasua'], 10: ['ashura'] },
  3: { 12: ['mawlid'] },
  7: { 27: ['isra_miraj'] },
  8: { 15: ['white_day', 'mid_shaban'] },
  9: {
    1: ['ramadan_start'], 21: ['last_ten_nights', 'laylat_al_qadr'], 23: ['laylat_al_qadr'], 25: ['laylat_al_qadr'],
    27: ['laylat_al_qadr'], 29: ['laylat_al_qadr'], 13: [], 14: [], 15: [], // The whole month is fasted, so it has no white days.
  },
  10: { 1: ['eid_al_fitr'], 2: ['six_days_of_shawwal'] },
  12: {
    1: ['ten_days_of_dhu_al_hijja'], 8: ['hajj_begins'], 9: ['day_of_arafah', 'arafah_fasting'], 10: ['eid_al_adha'],
    11: ['tashreeq'], 12: ['tashreeq'], 13: ['tashreeq'], // Not to be fasted, so the 13th is no white day here.
  },
};
const IN_ANY_MONTH = { 1: ['first_of_month'], 13: ['white_day'], 14: ['white_day'], 15: ['white_day'] };
export const eventsOn = hijri => ON[monthNumber(hijri.month)]?.[hijri.day] ?? IN_ANY_MONTH[hijri.day] ?? [];

// ---- What the calendar screen shows ----

const yearMonth = date => { const d = fromDays(date); return d.year * 12 + d.month - 1; };
const firstOf = ym => toDays(Math.floor(ym / 12), ym % 12 + 1, 1);

export const FIRST_DATE = toDays(1884, 1, 1);
export const LAST_DATE = toDays(2076, 12, 31);
export const HIJRI_YEARS = [1302, 1499];
export const GREGORIAN_YEARS = [1884, 2076];

function span(date) {
  const first = Math.max(yearMonth(date) - 13, yearMonth(FIRST_DATE)), last = Math.min(yearMonth(date) + 14, yearMonth(LAST_DATE));
  return { first, last, hijriFirst: table.monthOf(firstOf(first)) - 1, hijriLast: table.monthOf(firstOf(last + 1) - 1) + 1 };
}

/** The months around one date, which is today at first. around() gives the same calendar somewhere else. */
export class CalendarModel {
  constructor({ today, rule, known, commemorations = true, hijriFirst = false, near }, middle = today) {
    const home = span(today), here = span(middle);
    this.today = today;
    this.hijriFirst = hijriFirst;
    this.near = near ?? new MonthCalendar(rule, known, home.hijriFirst, home.hijriLast);
    this.source = { today, rule, known, commemorations, hijriFirst, near: this.near };
    this.months = new LongCalendar(this.near, home.hijriFirst, home.hijriLast, rule, here.hijriFirst, here.hijriLast);
    this.hijriToday = this.near.dateOf(today);
    this.hasEarlier = here.first > yearMonth(FIRST_DATE);
    this.hasLater = here.last < yearMonth(LAST_DATE);
    this.starts = [];
    if (hijriFirst) {
      const last = this.months.dateOf(firstOf(here.last + 1) - 1).month;
      for (let m = this.months.dateOf(firstOf(here.first)).month; m <= last + 1; m++) this.starts.push(this.months.startOf(m).date);
    } else {
      for (let ym = here.first; ym <= here.last + 1; ym++) this.starts.push(firstOf(ym));
    }
    this.pages = [];
  }

  around(date) { return new CalendarModel(this.source, clamp(date, FIRST_DATE, LAST_DATE)); }
  get pageCount() { return this.starts.length - 1; }
  has(date) { return date >= this.starts[0] && date < this.starts.at(-1); }
  startOf(m) { return this.months.startOf(m).date; }
  pageOf(date) { return clamp(lastStart(this.starts, date), 0, this.pageCount - 1); }

  page(index) {
    if (this.pages[index]) return this.pages[index];
    const days = [];
    for (let date = this.starts[index]; date < this.starts[index + 1]; date++) days.push(this.createDay(date));
    const blanks = fromDays(days[0].date).weekday;
    // The days on which a month of the other calendar begins in the middle of the page.
    const changes = days.map((_, i) => i).filter(i => i > 0 && (this.hijriFirst ? days[i].day === 1 : days[i].hijri.day === 1));
    return this.pages[index] = { index, days, blanks, changes, weeks: Math.floor((blanks + days.length + 6) / 7) };
  }

  day(date) {
    const page = this.page(this.pageOf(date));
    return page.days[date - page.days[0].date];
  }

  createDay(date) {
    const hijri = this.months.dateOf(date);
    const events = eventsOn(hijri).filter(e => this.source.commemorations || !EVENTS[e].isCommemoration);
    return { date, day: fromDays(date).day, hijri, events, certainty: this.months.startOf(hijri.month).certainty };
  }
}

// ---- The year ahead ----

const BIG = ['ramadan_start', 'eid_al_fitr', 'hajj_begins', 'day_of_arafah', 'eid_al_adha'];

/** The rest of this Hijri month and the twelve after it. */
export class YearAhead {
  constructor(today, rule, known) {
    const roughly = table.monthOf(today);
    const calendar = this.calendar = new MonthCalendar(rule, known, roughly - 1, roughly + 14);
    const thisMonth = calendar.dateOf(today).month;
    this.today = today;
    this.months = Array.from({ length: 12 }, (_, i) => calendar.startOf(thisMonth + 1 + i));
    this.days = [];
    for (let m = thisMonth; m <= thisMonth + 12; m++) {
      const { date: start, certainty } = calendar.startOf(m), end = calendar.startOf(m + 1).date;
      for (let date = start; date < end; date++) this.days.push({ hijri: { month: m, day: date - start + 1 }, date, certainty });
    }
    const found = new Set();
    this.bigDays = this.days.filter(d => d.date >= today)
      .flatMap(d => eventsOn(d.hijri).filter(e => BIG.includes(e)).map(event => ({ event, ...d })))
      .filter(d => !found.has(d.event) && found.add(d.event));
  }

  /** The dates to put in another calendar, at most one a day. The three white days are one. */
  entries(kinds) {
    const wanted = kinds.flatMap(kind => ENTRY_KINDS[kind]);
    const isWhite = hijri => eventsOn(hijri).includes('white_day');
    return this.days.filter(d => d.date >= this.today).flatMap(d => {
      const events = d.hijri.day === 1 ? [...eventsOn(d.hijri), 'first_of_month'] : eventsOn(d.hijri);
      const before = { ...d.hijri, day: d.hijri.day - 1 };
      const event = events.find(e => wanted.includes(e) && !(e === 'white_day' && isWhite(before)));
      if (!event) return [];
      let length = 1;
      if (event === 'white_day') while (isWhite({ ...d.hijri, day: d.hijri.day + length })) length++;
      return [{ ...d, event, length }];
    });
  }
}

export const ENTRY_KINDS = {
  remind_ramadan_and_eids: ['ramadan_start', 'eid_al_fitr', 'eid_al_adha'],
  export_hajj: ['hajj_begins', 'day_of_arafah'],
  remind_white_days: ['white_day'],
  remind_ashura: ['tasua', 'ashura'],
  show_commemorations: ['mawlid', 'isra_miraj', 'mid_shaban'],
  export_new_months: ['islamic_new_year', 'first_of_month'],
};

export const firstWhiteDay = m => [13, 14, 15].find(day => eventsOn({ month: m, day }).includes('white_day')) ?? null;

// ---- The converter ----

/** Around today it uses the person's own months. Further away only the printed calendar is known. */
export class DateConverter {
  constructor(today, rule, known) {
    this.today = today;
    const first = table.monthOf(today) - 14, count = 66;
    this.calendar = new MonthCalendar(rule, known, first, first + count);
    // Where one calendar takes over from the other, both must begin the month on the same day.
    const agrees = m => this.calendar.startOf(m).date === table.startOf(m);
    const search = Array.from({ length: 11 + 1 }, (_, i) => i);
    this.from = search.map(i => first + i).find(agrees) ?? first;
    this.to = search.map(i => first + count - i).find(agrees) ?? first + count;
  }

  startOf(m) { return m >= this.from && m < this.to ? this.calendar.startOf(m).date : table.startOf(m); }
  lengthOf(m) { return this.startOf(m + 1) - this.startOf(m); }

  toHijri(date) {
    if (date >= this.startOf(this.from) && date < this.startOf(this.to)) return this.calendar.dateOf(date);
    const m = table.monthOf(date);
    return { month: m, day: date - this.startOf(m) + 1 };
  }

  toGregorian({ month: m, day }) { return this.startOf(m) + Math.min(day, this.lengthOf(m)) - 1; }

  /** The next days, from today on, with the same Hijri day and month. */
  nextTimes(hijri, count) {
    const found = [];
    let m = month(monthYear(this.toHijri(this.today).month), monthNumber(hijri.month));
    for (; m >= this.from && m < this.to && found.length < count; m += 12) {
      const time = { month: m, day: Math.min(hijri.day, this.lengthOf(m)) }, date = this.toGregorian(time);
      if (date >= this.today && m > hijri.month) found.push({ date, hijri: time, certainty: this.calendar.startOf(m).certainty });
    }
    return found;
  }
}
