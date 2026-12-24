// Every measurement of an evening, in words, for the screen and for sharing.
import { Aid, MODELS, State, dividesModels, moonsetBefore, refraction } from './sky.js';
import { crescentOn, moonriseOn } from './evenings.js';
import * as text from './text.js';
import { chosenModel, t } from './text.js';
import { fold, h, icon } from './ui.js';

const fact = (label, value, about) => ({ label: t(label), values: [value], about: t(about) });
const both = (label, about, value) => ({ label: t(label), values: MODELS.map(value), about: t(about) });
const authors = () => MODELS.map(text.author);

/** Where the Moon stands at the best time to look: how high, and how far to the side of the Sun. */
export function atBest(crescent) {
  const sky = crescent.skyAtBestTime, altitude = sky.moonAltitude(crescent.place);
  return { altitude: altitude + refraction(altitude, crescent.place.elev ?? 0), sideways: sky.azimuthDifference(crescent.place) };
}
export function whereToLook(crescent) {
  const { altitude, sideways } = atBest(crescent);
  return t(sideways < 0 ? 'left_of_sunset' : 'right_of_sunset', text.degrees(altitude), text.degrees(Math.abs(sideways)));
}
function litSide(crescent) {
  const fromDown = crescent.skyAtBestTime.litSideDirection(crescent.place) - 180, angle = text.degrees(Math.abs(fromDown));
  return Math.abs(fromDown) < 1 ? t('lit_side_down') : Math.abs(fromDown) > 90 ? t('lit_side_up') : t(fromDown > 0 ? 'lit_side_left' : 'lit_side_right', angle);
}

/** Groups of facts: { title, facts, columns, isOpen }. */
export function factsOf(date, place, crescent) {
  const { zone } = place, moonrise = moonriseOn(date, place, zone);
  const rise = fact('moonrise', moonrise === null ? t('none') : text.time(moonrise, zone), moonrise === null ? 'about_no_moonrise' : 'about_moonrise');
  if (!crescent) return [{ title: t('times'), facts: [rise, fact('sunset', t('none'), 'about_no_sunset')], isOpen: true }];
  const isPast = crescent.isNewMoonPast, moonset = crescent.moonset ?? moonsetBefore(crescent.sunset, crescent.place);
  const lag = crescent.moonset !== null ? fact('lag', text.minutes(crescent.lag), 'about_lag')
    : moonset !== null && crescent.state === State.MOON_SETS_FIRST ? fact('lag', text.minutes(moonset - crescent.sunset), 'about_lag_before') : null;
  const p = crescent.place, sky = crescent.sky;
  return [
    {
      title: t('times'), isOpen: true, facts: [
        fact('conjunction', t('time_and_utc', text.dateAndTime(crescent.newMoon, zone), text.dateAndTime(crescent.newMoon, 'UTC')), isPast ? 'about_conjunction_past' : 'about_conjunction_ahead'),
        fact('moon_age', isPast ? text.age(crescent.age) : t('age_ahead', text.age(crescent.age)), 'about_age'),
        fact('sunset', text.time(crescent.sunset, zone), 'about_sunset'),
        fact('moonset', moonset === null ? t('none') : text.dateAndTime(moonset, zone), crescent.moonset !== null ? 'about_moonset_after' : 'about_moonset_before'),
        lag, rise,
      ].filter(Boolean),
    },
    {
      title: t('at_sunset'), isOpen: true, facts: [
        fact('moon_altitude', text.degrees(crescent.altitude), 'about_moon_altitude'),
        fact('sun_altitude', text.degrees(sky.sunAltitude(p)), 'about_sun_altitude'),
        fact('elongation_centre', text.degrees(sky.elongation), 'about_elongation'),
        fact('elongation_here', text.degrees(sky.elongationFrom(p)), 'about_elongation'),
        fact('moon_radius', text.arcminutes(sky.moonRadiusFrom(p)), 'about_moon_radius'),
      ],
    },
    ...crescent.isUp ? [
      {
        title: t('looking'), isOpen: true, facts: [
          fact('when_to_look', t('from_to', text.time(crescent.sunset, zone), text.time(crescent.moonset, zone)), 'about_when_to_look'),
          fact('best_time_short', text.time(crescent.bestTime, zone), 'about_best_time'),
          { label: t('where_to_look'), values: [whereToLook(crescent)], about: litSide(crescent) },
        ],
      },
      {
        title: t('at_best_time', text.time(crescent.bestTime, zone)), isOpen: true, columns: authors(), facts: [
          both('arcv', 'about_arcv', model => text.degrees(model.measures(crescent).height)),
          both('daz', 'about_daz', model => text.degrees(model.measures(crescent).sideways)),
          both('arcl', 'about_arcl', model => text.degrees(model.measures(crescent).elongation)),
          both('crescent_width', 'about_width', model => text.arcminutes(model.measures(crescent).width)),
          both('scores', 'about_scores', model => text.score(model, model.score(crescent))),
        ],
      },
    ] : [],
  ];
}

/** What each model goes by, how the scores come out of it, and what both start from. */
export function comparisonOf(place, crescent) {
  if (!crescent?.isUp) return [];
  const time = moment => text.time(moment, place.zone), needed = model => model.neededHeight(model.measures(crescent).width);
  return [
    {
      title: t('what_each_measures'), isOpen: true, columns: authors(), facts: [
        both('arcv', 'about_arcv', model => text.degrees(model.measures(crescent).height)),
        both('crescent_width', 'about_width', model => text.arcminutes(model.measures(crescent).width)),
        both('arcl', 'about_arcl', model => text.degrees(model.measures(crescent).elongation)),
        both('measured_from', 'about_measured_from', model => t(model.name === 'YALLOP' ? 'earths_centre' : 'from_here')),
        both('observations', 'about_observations', model => model.name === 'YALLOP' ? '295' : '737'),
      ],
    },
    {
      title: t('calculation'), isOpen: false, columns: authors(), facts: [
        both('arcv', 'about_arcv', model => text.number(model.measures(crescent).height, 2)),
        both('needed_height', 'about_needed_height', model => text.number(needed(model), 2)),
        both('height_left', 'about_height_left', model => text.number(model.measures(crescent).height - needed(model), 2)),
        both('score', 'about_score', model => text.score(model, model.score(crescent))),
        both('zone', 'about_zone', model => model.zoneOf(crescent).letter),
      ],
    },
    {
      title: t('common_inputs'), isOpen: false, facts: [
        fact('sunset', time(crescent.sunset), 'about_sunset'), fact('moonset', time(crescent.moonset), 'about_moonset_after'),
        fact('lag', text.minutes(crescent.lag), 'about_lag'), fact('best_time_short', time(crescent.bestTime), 'about_best_time'),
        fact('moon_age', text.age(crescent.age), 'about_age'), fact('moon_altitude', text.degrees(crescent.altitude), 'about_moon_altitude'),
        fact('daz', text.degrees(-crescent.skyAtBestTime.azimuthDifference(crescent.place)), 'about_daz'),
      ],
    },
  ];
}

const openGroups = new Map();
/** The groups on cards that open and close, each fact with a button that explains it. */
export const factCards = (groups, screen) => groups.map((group, index) => fold(group.title, openGroups.get(screen + index) ?? group.isOpen, h('div.facts',
  group.columns && h('div.fact.columns', h('span.fact-label'), group.columns.map(name => h('span.fact-value', name)), h('span.fact-space')),
  group.facts.map(factRow)), isOpen => openGroups.set(screen + index, isOpen)));
export function factRow({ label, values, about }) {
  const explanation = h('p.explanation', { hidden: true }, about.split('\n').flatMap((line, i) => i ? [h('br'), line] : [line]));
  const button = h('button.icon-button', {
    type: 'button', 'aria-label': t('explain', label), 'aria-expanded': 'false', onclick: () => {
      explanation.hidden = !explanation.hidden;
      button.setAttribute('aria-expanded', String(!explanation.hidden));
    },
  }, icon('info'));
  return h('div.fact-box', h(`div.fact${values.length === 1 && values[0].length > 22 ? '.long' : ''}`, h('span.fact-label', label),
    values.map(value => h('span.fact-value', value)), button), explanation);
}
export const asBlocks = groups => groups.flatMap(group =>
  [{ heading: group.title, columns: group.columns }, ...group.facts.map(f => ({ row: f.label, values: f.values }))]);

// ---- In plain words ----

const AIDS = ['easy', 'perhaps', 'optical_first', 'optical_only', 'not_visible'];
const STATES = { BEFORE_NEW_MOON: 'before_new_moon', NOT_NEW: 'not_new', MOON_SETS_FIRST: 'moon_sets_first' };
/** What to expect of an evening, for people who have never read about the Moon: { headline, explanation }. */
export function assess(date, place, crescent) {
  const model = chosenModel(), zone = crescent && model.zoneOf(crescent), divided = !!crescent && dividesModels(crescent);
  const headline = t(`headline_${divided ? 'disagree' : zone ? AIDS[zone.aid] : crescent ? STATES[crescent.state] : 'no_sunset'}`);
  /** What to expect a day later, if there is more to hope for then. */
  const nextEvening = () => {
    const next = crescentOn(date + 1, place, place.zone), aid = next && model.zoneOf(next)?.aid;
    if (aid === null || aid === undefined || aid === Aid.NOT_VISIBLE) return null;
    return t(`next_evening_${aid === 0 ? 'easy' : aid === 1 ? 'perhaps' : 'optical'}`, text.medium(date + 1));
  };
  if (!crescent) return { headline, explanation: t('assess_no_sunset') };
  if (!zone) {
    const next = crescent.state === State.MOON_SETS_FIRST ? nextEvening() : null;
    return { headline, explanation: [t(`assess_${STATES[crescent.state]}`), next].filter(Boolean).join(' ') };
  }
  const words = [
    t('explain_crescent', text.plural('hours_old', Math.round(crescent.age / 3600)), text.degrees(crescent.altitude), text.minutes(crescent.lag)),
    t(divided ? 'assess_disagree' : `explain_${AIDS[zone.aid]}`), zone.aid === Aid.EASY_BY_EYE && !divided ? null : nextEvening(),
  ].filter(Boolean).join(' ');
  return { headline, explanation: Math.abs(place.lat) > 60 ? `${words}\n\n${t('assess_high_latitude')}` : words };
}
export function workedOut(place, name) {
  const values = [text.dateAndTime(text.now()), name, text.latitude(place), text.longitude(place)];
  const words = place.elev > 0 ? t('worked_out_elevation', ...values, text.height(place.elev)) : t('worked_out', ...values);
  return [words, text.clockNote(place.zone)].filter(Boolean).join(' ');
}
export const howWorkedOut = () => [t('about_report'), t('about_yallop'), t('about_odeh'), t('summary_model', text.modelLabel(chosenModel()))];
