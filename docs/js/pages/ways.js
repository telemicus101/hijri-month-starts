// When a month begins by each method, side by side, and which of them the calendar follows.
import { COUNTRIES, MonthCalendar, hasCondition, table } from '../hijri.js';
import { MODELS, modelNamed } from '../sky.js';
import {
  FARTHEST_LATITUDE, METHODS, REGIONS, announcedIn, calendarBasis, change, countriesWithSpots, country, log, places, read, regionInUse, ruleOf, settings, write,
} from '../store.js';
import * as text from '../text.js';
import { PUBLISHED, REACHES, SIGHTING_NAMES, methodLabel, t, todayHere } from '../text.js';
import { askFor, certaintyChip, choose, h, iconButton, option, paragraphs, switchRow, tell, waiting } from '../ui.js';
import { loadCities } from '../cities.js';
import { refresh } from '../app.js';
import { findPlace } from './places.js';

/** Short, for the top of the calendar: a country, or for example "Local sighting: Makkah". */
export function methodTitle() {
  const { method } = settings;
  if (method === 'AUTHORITY') return text.countryLabel(country());
  if (method === 'CALCULATED') return t(PUBLISHED[settings.published]);
  if (method === 'GLOBAL' || method === 'CUSTOM') return methodLabel(method);
  return t('method_and_detail', methodLabel(method), method === 'LOCAL' ? settings.place.name : text.regionName(regionInUse()));
}
/** Adds the method to the log if it is not the one that was last seen. Moving to another place can change it too. */
export function noteMethod() {
  const { method, limits, reach } = settings, words = [methodTitle()], modelOf = name => text.modelLabel(modelNamed(name));
  if (['LOCAL', 'REGIONAL', 'GLOBAL'].includes(method)) words.push(`${t(SIGHTING_NAMES[settings.sighting])}, ${modelOf(settings.methodModel)}`);
  if (method === 'CUSTOM') {
    words.push(reach === 'MY_PLACE' ? settings.place.name : text.regionName(reach === 'WORLD' ? 'WORLD' : regionInUse()), text.limits(limits));
    if (limits.sighting) words.push(`${t(SIGHTING_NAMES[limits.sighting])}, ${modelOf(limits.model)}`);
  }
  if (method !== 'AUTHORITY') words.push(settings.waits ? t('waits', text.countryLabel(country())) : t('does_not_wait'));
  const note = words.join('; '), before = read('noted', null);
  if (note === before) return;
  if (before) log.add({ kind: 'METHOD', note });
  write('noted', note);
}

let shownMonth = null;
export function ways() {
  const thisMonth = table.monthOf(todayHere()), m = shownMonth ?? thisMonth + 1;
  const step = by => () => {
    shownMonth = m + by;
    refresh();
  };
  const set = changes => {
    change(changes);
    refresh();
  };
  const yours = h('div', waiting(t('working_out'))), found = Object.fromEntries(METHODS.map(method => [method, h('div', waiting(t('working_out')))]));
  let isGone = false;
  /** One method after the other, so that the screen stays alive in between. */
  async function work() {
    const pause = () => new Promise(resolve => setTimeout(resolve));
    await pause();
    if (isGone) return;
    const basis = calendarBasis(), start = new MonthCalendar(basis.rule, basis.known, m - 1, m).startOf(m);
    yours.replaceChildren(h('p.month-start', text.full(start.date)), certaintyChip(start.certainty));
    const cities = await loadCities().catch(() => null);
    for (const method of METHODS) {
      await pause();
      if (isGone) return;
      const { date, reason } = findingOf(method, m, cities), days = date - start.date;
      const difference = days === 0 ? t('same_as_yours') : method === settings.method ? t('moved_by_known') : text.plural(days < 0 ? 'days_earlier' : 'days_later', Math.abs(days));
      found[method].replaceChildren(h('p.month-start', text.full(date)), h(`p${days ? '.differs' : ''}`, difference), h('p.small', reason));
    }
  }
  return {
    title: t('ways_to_begin'), content: [
      h('div.stepper-row', iconButton('previous', t('previous_month'), step(-1), { id: 'month-before', disabled: m <= thisMonth - 12 }), h('div', h('p.small.accent', t('month_begins')), h('h2.headline', text.hijriMonth(m))),
        iconButton('next', t('next_month'), step(1), { id: 'month-after', disabled: m >= thisMonth + 14 })),
      h('section.card', h('h2.card-title', t('your_calendar')), yours, h('p.small', t('calendar_follows', methodTitle()))), h('h2.group', t('choose_method')),
      h('div', { role: 'radiogroup', 'aria-label': t('ways_to_begin') }, METHODS.map(method => h(`section.card.method${method === settings.method ? '.chosen' : ''}`,
        h('button.choice', { type: 'button', role: 'radio', id: `method-${method}`, 'aria-checked': String(method === settings.method), onclick: () => set({ method }) }, h('span.dot'), h('strong', methodLabel(method))),
        found[method], method === settings.method && optionsOf(method, set)))),
      settings.method !== 'AUTHORITY' && h('section.card', switchRow(t('wait_for_confirmation'), t(settings.waits ? 'waits_on' : 'waits_off'), settings.waits, waits => set({ waits }), 'waits'),
        settings.waits && option(t('announcements_from'), text.countryLabel(country()), () => chooseCountry(set), 'announcements-from')),
      h('div.foot', paragraphs(t('about_methods'))),
    ],
    shown: work,
    done() { isGone = true; },
  };
}
const chooseCountry = set => choose(t('choose_country'), COUNTRIES.map(c => [c.code, text.countryLabel(c)]), settings.country, code => set({ country: code }));

/** Works out one method by itself. Only the authority's dates include what was announced. */
function findingOf(method, m, cities) {
  const rule = ruleOf(method), calendar = new MonthCalendar(rule, method === 'AUTHORITY' ? announcedIn(settings.country) : new Map(), m - 1, m), { date } = calendar.startOf(m);
  const reason = method === 'AUTHORITY' ? t(`rule_${country().key}`) : rule.isSighting ? sightingReason(rule, calendar.startOf(m - 1).date + 28, method, cities)
    : t(settings.published === 'UMM_AL_QURA' ? 'reason_umm_al_qura' : 'reason_global_hijri');
  return { date, reason };
}
const cityNear = (cities, p) => {
  const city = cities?.nearest(p).city;
  return city && { name: city.name, country: city.country };
};
function sightingReason(rule, evening, method, cities) {
  const best = rule.bestCrescent(evening), isHere = method === 'LOCAL' || (method === 'CUSTOM' && settings.reach === 'MY_PLACE');
  let words = t('reason_down', text.medium(evening));
  if (best) {
    const isSeen = rule.isSeenOn(evening), from = isHere ? settings.place : cityNear(cities, best.place) ?? { name: text.coordinates(best.place) };
    const key = method === 'CUSTOM' ? (isSeen ? 'reason_met' : 'reason_not_met') : isSeen ? 'reason_seen' : 'reason_not_seen';
    words = t(key, text.medium(evening), text.fullName(from), t('crescent_numbers', text.degrees(best.altitude), text.degrees(best.elongation), text.minutes(best.lag)));
  }
  return isHere && Math.abs(settings.place.lat) > FARTHEST_LATITUDE ? `${words} ${t('far_north_note')}` : words;
}

function optionsOf(method, set) {
  const named = names => Object.entries(names).map(([value, words]) => [value, t(words)]), models = MODELS.map(m => [m.name, text.modelLabel(m)]);
  const from = (label, choices, current, onChosen, id) => option(t(label), choices.find(([value]) => value === current)?.[1], () => choose(t(label), choices, current, onChosen), id);
  const place = () => option(t('option_place'), text.fullName(settings.place), () => findPlace(found => {
    places.use(found);
    refresh();
  }), 'option-place');
  const regions = () => {
    const names = area => [area, text.regionName(area)];
    const all = [...REGIONS.map(names), ...countriesWithSpots().map(names).sort((a, b) => a[1].localeCompare(b[1]))];
    return option(t('option_region'), text.regionName(regionInUse()), () => choose(t('option_region'), all, regionInUse(), region => set({ region })), 'option-region');
  };
  const { limits } = settings, setLimits = changes => {
    const changed = { ...limits, ...changes };
    if (hasCondition(changed)) set({ limits: changed }); else tell(t('limits_needed'));
  };
  if (method === 'AUTHORITY') return option(t('option_authority'), text.countryLabel(country()), () => chooseCountry(set), 'option-country');
  if (method === 'CALCULATED') return from('option_published', named(PUBLISHED), settings.published, published => set({ published }), 'option-published');
  if (method === 'CUSTOM') return [
    from('option_reach', named(REACHES), settings.reach, reach => set({ reach }), 'option-reach'), settings.reach === 'MY_PLACE' && place(), settings.reach === 'REGION' && regions(),
    option(t('option_limits'), text.limits(limits), () => typeLimits(limits, setLimits), 'option-limits'),
    from('option_model_too', [[null, t('sighting_none')], ...named(SIGHTING_NAMES)], limits.sighting, sighting => setLimits({ sighting }), 'option-sighting'),
    limits.sighting && from('option_model', models, limits.model, name => setLimits({ model: name }), 'option-model'),
  ];
  return [
    method === 'LOCAL' && place(), method === 'REGIONAL' && regions(), from('option_sighting', named(SIGHTING_NAMES), settings.sighting, sighting => set({ sighting }), 'option-sighting'),
    from('option_model', models, settings.methodModel, methodModel => set({ methodModel }), 'option-model'),
  ];
}
const LIMITS = [['altitude', 30], ['elongation', 40], ['lag', 180], ['age', 72]];
function typeLimits(limits, setLimits) {
  askFor(t('option_limits'), LIMITS.map(([name]) => ({ id: name, label: t(`limit_${name}`), attributes: { inputmode: 'decimal', value: limits[name] ? String(limits[name]) : '' } })), t('ok'), typed => {
    const values = typed.map(words => words === '' ? null : +words.replace(',', '.')), wrong = values.findIndex((value, i) => value !== null && !(value >= 0 && value <= LIMITS[i][1]));
    if (wrong >= 0) return [wrong, t('limit_wrong', LIMITS[wrong][1])];
    setTimeout(() => setLimits(Object.fromEntries(LIMITS.map(([name], i) => [name, values[i] || null]))));
    return null;
  });
}
