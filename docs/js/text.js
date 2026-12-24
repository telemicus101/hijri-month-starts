// Words, dates and numbers as people read them. The words are English, so dates use the reader's own kind of English.
import strings from './strings.js';
import webStrings from './web-strings.js';
import { fromDays, monthNumber, monthYear } from './hijri.js';
import { MODELS, Sky, modelNamed, phaseIndex } from './sky.js';
import { dateIn, deviceZone, offsetAt } from './zones.js';
import { settings } from './store.js';

const WORDS = { ...strings, ...webStrings };
const LOCALE = (navigator.languages ?? [navigator.language]).find(name => /^en\b/i.test(name)) ?? 'en-GB';

const fill = (words, values) => words.replace(/%(\d)\$[sd]/g, (_, index) => values[index - 1]);
/** The words with this key, with values in the places marked %1$s and so on. */
export function t(key, ...values) {
  if (!(key in WORDS)) throw new Error(`No words for ${key}`);
  return typeof WORDS[key] === 'string' ? fill(WORDS[key], values) : WORDS[key];
}
export const plural = (key, count, ...values) => fill(WORDS[key][count === 1 ? 'one' : 'other'], [...values, count]);

// ---- Dates, which are days since 1970 ----

const formats = new Map();
function format(options, zone = 'UTC') {
  const key = JSON.stringify(options) + zone;
  if (!formats.has(key)) formats.set(key, new Intl.DateTimeFormat(LOCALE, { timeZone: zone, ...options }));
  return formats.get(key);
}
const show = options => date => format(options).format(date * 86400000);

export const full = show({ weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' });
export const medium = show({ weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });
export const shortDate = show({ day: 'numeric', month: 'short', year: 'numeric' });
export const shortDay = show({ day: 'numeric', month: 'short' });
export const shortMonth = show({ month: 'short' });
export const weekdayShort = show({ weekday: 'short' });
export const weekdayLong = show({ weekday: 'long' });
export const weekdayAndDay = date => `${weekdayShort(date)} ${fromDays(date).day}`;
export const monthName = show({ month: 'long' });
export const gregorianMonth = show({ month: 'long', year: 'numeric' });

export const hijriMonthName = m => t('hijri_months')[monthNumber(m) - 1];
export const hijriMonth = m => `${hijriMonthName(m)} ${monthYear(m)}`;
export const hijri = date => `${date.day} ${hijriMonth(date.month)}`;
export const arabicDate = date =>
  `${new Intl.NumberFormat('ar-u-nu-arab').format(date.day)} ${t('hijri_months_arabic')[monthNumber(date.month) - 1]}`;

export function ordinal(number) {
  const ending = { one: 'st', two: 'nd', few: 'rd', other: 'th' };
  return number + ending[new Intl.PluralRules('en', { type: 'ordinal' }).select(number)];
}

/** For example "Today", "Tomorrow" or "in 12 days". */
export function distance(today, date) {
  const days = date - today;
  return days === 0 ? t('today') : days === 1 ? t('tomorrow') : days === -1 ? t('yesterday')
    : days > 0 ? plural('in_days', days) : plural('days_ago', -days);
}
export const distanceInSentence = (today, date) => distance(today, date).toLowerCase();

// ---- Times, which are seconds since 1970 ----

export const now = () => Date.now() / 1000;
export const todayHere = () => dateIn(now(), deviceZone());

/** The clocks that times at a place in a zone are given by: the ones there, or this device's if the person prefers that. */
export const clockFor = zone => settings.timesByDevice && zone !== 'UTC' ? deviceZone() : zone;
const TIME = { hour: 'numeric', minute: '2-digit' };

/** With the day of the week, if it is another day by the clocks of the device than in the zone. */
export function time(moment, zone) {
  const clock = clockFor(zone), sameDay = dateIn(moment, clock) === dateIn(moment, zone);
  return format(sameDay ? TIME : { weekday: 'short', ...TIME }, clock).format(moment * 1000);
}
export const dateAndTime = (moment, zone = deviceZone()) =>
  format({ weekday: 'short', day: 'numeric', month: 'short', ...TIME }, clockFor(zone)).format(moment * 1000);
export const weekdayAndTime = (moment, zone) => format({ weekday: 'short', ...TIME }, clockFor(zone)).format(moment * 1000);

/** For example "London, UTC+01:00", as the clocks there are now. */
export function clocks(zone) {
  const minutes = Math.round(offsetAt(now(), zone) / 60), two = x => String(x).padStart(2, '0'), size = Math.abs(minutes);
  const offset = minutes === 0 ? '' : `${minutes < 0 ? '−' : '+'}${two(Math.floor(size / 60))}:${two(size % 60)}`;
  return t('time_zone_value', zone.split('/').at(-1).replaceAll('_', ' '), offset);
}
/** What to say where times are by the clocks of this device and those of the place differ. */
export function clockNote(zone) {
  const clock = clockFor(zone);
  return offsetAt(now(), clock) === offsetAt(now(), zone) ? null : t('times_by_phone_note', clocks(clock));
}

export const minutes = seconds => t('minutes', number(seconds / 60, 0));
export function hoursAndMinutes(seconds) {
  const all = Math.floor(Math.abs(seconds) / 60);
  return t('hours_and_minutes', Math.floor(all / 60), all % 60);
}
export const age = seconds => t('with_days', hoursAndMinutes(seconds), number(Math.abs(seconds) / 86400, 1));

// ---- Numbers ----

const numbers = new Map();
export function number(value, digits = 0) {
  if (!numbers.has(digits)) {
    numbers.set(digits, new Intl.NumberFormat(LOCALE, { minimumFractionDigits: digits, maximumFractionDigits: digits }));
  }
  const words = numbers.get(digits).format(value);
  // No "-0.0".
  return /^-[0.,]*$/.test(words) ? words.slice(1) : words;
}
export const percent = part => `${Math.round(part * 100)}%`;

/** For example "2.6°" or "2° 36′". */
export function degrees(angle, digits = 1) {
  if (!settings.units.startsWith('ARCMINUTES')) return t('degrees', number(angle, digits));
  const all = Math.round(Math.abs(angle) * 60);
  return t('degrees_and_arcminutes', (angle < 0 && all ? '-' : '') + Math.floor(all / 60), String(all % 60).padStart(2, '0'));
}
export const arcminutes = angle => t('arcminutes', number(angle, 2));
const isImperial = () => settings.units.endsWith('FEET');
export const height = metres => isImperial() ? t('feet', number(metres / 0.3048)) : t('metres', number(metres));
export const kilometres = value => isImperial() ? t('miles', number(value / 1.609344, 1)) : t('kilometres', number(value, 1));

// ---- Places ----

const countryNames = new Intl.DisplayNames(['en-GB'], { type: 'region' });
export const countryName = code => {
  try {
    return countryNames.of(code);
  } catch {
    return code;
  }
};
export const fullName = place => place.country ? `${place.name}, ${countryName(place.country)}` : place.name;
export const latitude = p => t(p.lat < 0 ? 'degrees_south' : 'degrees_north', degrees(Math.abs(p.lat), 2));
export const longitude = p => t(p.lon < 0 ? 'degrees_west' : 'degrees_east', degrees(Math.abs(p.lon), 2));
export const coordinates = p => t('coordinates', p.lat.toFixed(2), p.lon.toFixed(2));

// ---- The Moon ----

export const describeMoon = sky => t('moon_lit', t('moon_phases')[phaseIndex(sky)], percent(sky.illumination));
export const modelLabel = model => t(model.name.toLowerCase());
export const author = model => t(`${model.name.toLowerCase()}_name`);
export const chosenModel = () => modelNamed(settings.model);
export const otherModel = () => MODELS.find(model => model.name !== settings.model);
export const score = (model, value) => t(`score_${model.name.toLowerCase()}`, number(value, model.digits));
/** A zone as its letter and words, or why there is none. */
export const outlook = found => found.letter ? t('zone_and_meaning', found.letter, t(found.key)) : t(found.key);
export const phaseNow = () => new Sky(now()).phaseAngle;

// ---- Events and months ----

export function eventTitle(event, date) {
  const value = event === 'first_of_month' ? hijriMonthName(date.month) : monthYear(date.month);
  return t(`event_${event}`, value);
}
export const countryLabel = country => t(`country_${country.key}`);
export const countryInSentence = country => t(['uk', 'east'].includes(country.key) ? `country_${country.key}_in_sentence` : `country_${country.key}`);

const METHOD_NAMES = {
  AUTHORITY: 'method_authority', LOCAL: 'method_local', REGIONAL: 'method_regional', GLOBAL: 'method_global',
  CALCULATED: 'method_calculated', CUSTOM: 'method_custom',
};
export const methodLabel = method => t(METHOD_NAMES[method]);
export const PUBLISHED = { UMM_AL_QURA: 'umm_al_qura', GLOBAL_HIJRI: 'global_hijri' };
export const REACHES = { MY_PLACE: 'reach_my_place', REGION: 'reach_region', WORLD: 'reach_world' };
export const SIGHTING_NAMES = { BY_EYE: 'sighting_by_eye', BY_EYE_ONCE_FOUND: 'sighting_once_found', WITH_OPTICAL_AID: 'sighting_optical' };
export const regionName = area => `region_${area.toLowerCase()}` in WORDS ? t(`region_${area.toLowerCase()}`) : countryName(area);
/** For example "3° high, 6.4° from the Sun". */
export function limits(test) {
  const angle = value => t('degrees', String(value));
  return [
    test.altitude && t('altitude_at_least', angle(test.altitude)), test.elongation && t('elongation_at_least', angle(test.elongation)),
    test.lag && t('lag_at_least', test.lag), test.age && t('age_at_least', test.age),
  ].filter(Boolean).join(', ') || t('limit_none');
}
export const madeBy = () => t('made_by', VERSION);
export const VERSION = '1.0';
