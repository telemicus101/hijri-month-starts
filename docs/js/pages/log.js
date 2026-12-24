// The sightings and announcements that the person wrote down, and every change that was made.
import { Aid, MODELS, State, outlookOf } from '../sky.js';
import { Certainty, MonthCalendar, countryOf, isoDate, table, toDays } from '../hijri.js';
import { crescentOn } from '../evenings.js';
import { announcedIn, calendarBasis, country, log as book, own, settings } from '../store.js';
import * as text from '../text.js';
import { chosenModel, fullName, now, t, todayHere } from '../text.js';
import { ask, button, cardTitle, choose, h, option, paragraphs, sheet, tell } from '../ui.js';
import { askDate } from '../viewing.js';
import { dateIn } from '../zones.js';
import { go, goBack, refresh } from '../app.js';
import { findPlace } from './places.js';

const KINDS = { SEEN: 'record_seen', NOT_SEEN: 'record_not_seen', CLOUDY: 'record_cloudy', ANNOUNCEMENT: 'record_announcement' };
const SEEN_WITH = { NAKED_EYE: 'seen_naked_eye', BINOCULARS: 'seen_binoculars', TELESCOPE: 'seen_telescope' };
let changesShown = 20;

/** announcedAt is like "2027-02-07T20:15", by the clocks of whoever wrote it down. */
const showAnnounced = when => t('announced_on', text.medium(dayOf(when)), when.slice(11));
const dayOf = when => toDays(...when.slice(0, 10).split('-').map(Number));
const showStart = (m, start) => m === null || m === undefined || start === null || start === undefined ? null : t('month_begins_on', text.hijriMonth(m), text.full(start));
const details = record => [
  record.authority && t('announced_by', record.authority), record.announcedAt && showAnnounced(record.announcedAt), showStart(record.month, record.start), record.place && fullName(record.place),
  record.seenWith && t('method_and_detail', t('record_seen_with'), t(SEEN_WITH[record.seenWith])), record.source && t('record_from', record.source), record.note,
].filter(Boolean);

export function log() {
  const records = book.records(), history = book.history().reverse(), model = chosenModel();
  const offer = record => choose(t(KINDS[record.kind]), [['correct', t('correct')], ['withdraw', t('withdraw')]], null, async what => {
    if (what === 'correct') {
      draft = { ...record, replaces: record.number, place: record.place ?? settings.place, seenWith: record.seenWith ?? 'NAKED_EYE' };
      return go('record');
    }
    if (!await ask(null, t('withdraw_why'), t('withdraw'))) return;
    book.add({ kind: 'WITHDRAWN', replaces: record.number });
    refresh();
  });
  return {
    title: t('sightings_log'), content: [
      h('div.buttons', button(t('record_sighting'), () => newRecord(lastEvening(), settings.place), 'main')), !records.length && h('section.card', h('p', t('log_empty'))),
      records.map(record => {
        const found = record.place && outlookOf(crescentOn(record.evening, record.place, record.place.zone), model);
        return h('button.card.record', { type: 'button', id: `record-${record.number}`, onclick: () => offer(record) }, h('strong', text.full(record.evening)), h(`span.outcome.log-${record.kind.toLowerCase().replace('_', '-')}`, t(KINDS[record.kind])),
          details(record).map(words => h('span', words)), found && h('span.small.accent', t('model_said', text.modelLabel(model), text.outlook(found))));
      }),
      history.length > 0 && h('section.card', cardTitle(t('every_change')), h('p.small', t('about_history')), h('ul.history', history.slice(0, changesShown).map(entry => h('li', h('span.small.accent', t('change_number', entry.number, text.dateAndTime(entry.written))), h('span', describe(entry))))),
        history.length > changesShown && button(t('show_older'), () => {
          changesShown += 100;
          refresh();
        }, 'plain', { id: 'show-older' })),
      h('div.foot', h('p', t('about_log'))),
    ],
  };
}
function describe(entry) {
  const m = entry.month === undefined || entry.month === null ? '' : text.hijriMonth(entry.month), where = entry.country ? text.countryLabel(countryOf(entry.country)) : '';
  if (entry.kind === 'WITHDRAWN') return t('change_withdrawn', entry.replaces);
  if (entry.kind === 'METHOD') return t('change_method', entry.note);
  if (entry.kind === 'MONTH_SET') return entry.start === null ? t('change_month_undone', m, where) : t('change_month_set', m, text.medium(entry.start), where);
  const all = [t('record_summary', t(KINDS[entry.kind]), text.medium(entry.evening)), ...details(entry)].join('; ');
  return entry.replaces ? t('change_corrected', entry.replaces, all) : t('change_recorded', all);
}

/** Today's, once the Sun has set, and yesterday's before that. */
function lastEvening() {
  const { place } = settings, today = dateIn(now(), place.zone), sunset = crescentOn(today, place, place.zone)?.sunset;
  return sunset && sunset < now() ? today : today - 1;
}

// ---- Writing one down ----

/** What will be saved. It is kept while the person looks at other pages. */
let draft = null;
export function newRecord(evening, place) {
  draft = { kind: 'SEEN', evening, place, seenWith: 'NAKED_EYE', source: '', authority: text.countryLabel(country()), announcedAt: null, month: null, start: null, note: '' };
  go('record');
}
export function record() {
  draft ??= { kind: 'SEEN', evening: lastEvening(), place: settings.place, seenWith: 'NAKED_EYE', source: '', authority: text.countryLabel(country()), announcedAt: null, month: null, start: null, note: '' };
  const isAnnouncement = draft.kind === 'ANNOUNCEMENT', set = changes => {
    Object.assign(draft, changes);
    refresh();
  };
  const field = (name, label, more = {}) => h('label.field', h('span', t(label)), h(more.rows ? 'textarea' : 'input', { id: `record-${name}`, value: draft[name] ?? '', maxlength: 500, ...more, oninput: event => { draft[name] = event.target.value; } }));
  const evening = () => askDate(t('record_evening'), draft.evening, toDays(1950, 1, 1), todayHere() + (isAnnouncement ? 366 : 0), date => {
    // The month belongs to the evening, so it has to be chosen again.
    set(date === draft.evening ? {} : { evening: date, month: null, start: null });
  });
  const problem = h('p.problem', { role: 'alert' });
  return {
    title: t(draft.replaces ? 'correct_record' : 'record_sighting'), content: [
      h('section.card', cardTitle(t('what_happened')), h('div', { role: 'radiogroup', 'aria-label': t('what_happened') }, Object.entries(KINDS).map(([kind, words]) =>
        h('button.choice', { type: 'button', role: 'radio', id: `kind-${kind}`, 'aria-checked': String(kind === draft.kind), onclick: () => set({ kind }) }, h('span.dot'), t(words))))),
      h('section.card', option(t('record_evening'), text.full(draft.evening), evening, 'record-evening'), h('p.small', t('hijri_that_day', text.hijri(calendarAt(draft.evening).dateOf(draft.evening)))),
        !isAnnouncement && option(t('record_place'), fullName(draft.place), () => findPlace(place => set({ place })), 'record-place'),
        draft.kind === 'SEEN' && option(t('record_seen_with'), t(SEEN_WITH[draft.seenWith]), () => choose(t('record_seen_with'), Object.entries(SEEN_WITH).map(([key, words]) => [key, t(words)]), draft.seenWith, seenWith => set({ seenWith })), 'record-seen-with'),
        isAnnouncement && [field('authority', 'record_authority'), option(t('record_announced'), draft.announcedAt ? showAnnounced(draft.announcedAt) : t('not_said'), () => askAnnounced(set), 'record-announced'),
          option(t('record_start'), showStart(draft.month, draft.start) ?? t('not_said'), () => askStart(set), 'record-start')],
        field('source', isAnnouncement ? 'record_source_announcement' : draft.kind === 'SEEN' ? 'record_source' : 'record_source_looked'), field('note', 'record_note', { rows: 3 }), problem),
      h('div.buttons', button(t('record_save'), () => save(problem), 'main', { id: 'record-save' }), button(t('cancel'), () => {
        draft = null;
        goBack();
      })),
      h('div.foot', paragraphs(t('about_record'))),
    ],
  };
}
/** The calendar as it is now, around an evening. */
function calendarAt(evening) {
  const { rule, known } = calendarBasis(), m = table.monthOf(evening);
  return new MonthCalendar(rule, known, m - 1, m + 1);
}
/** The month whose beginning an evening is about: the next one, or this one just after it began. */
function choiceAt(calendar, evening) {
  const date = calendar.dateOf(evening);
  return calendar.choiceFor(date.day > 15 ? date.month + 1 : date.month);
}
function askAnnounced(set) {
  const before = draft.announcedAt ?? `${isoDate(Math.min(draft.evening, todayHere()))}T20:00`;
  const input = h('input', { type: 'datetime-local', id: 'field-announced', value: before, max: `${isoDate(todayHere())}T23:59` });
  sheet(close => h('form', { onsubmit: event => {
    event.preventDefault();
    close();
    set({ announcedAt: input.value ? input.value.slice(0, 16) : null });
  } }, h('h2.sheet-title', t('record_announced')), h('label.field', input), h('div.buttons', h('button.button.main', t('ok')), button(t('not_said'), () => {
    close();
    set({ announcedAt: null });
  }))), { label: t('record_announced') });
}
function askStart(set) {
  // A day more on both sides, for when the authority began the month before on another day.
  const choice = choiceAt(calendarAt(draft.evening), draft.evening), days = [-1, 0, 1, 2].map(by => choice.ifSeen + by);
  choose(t('record_start'), [[null, t('not_said')], ...days.map(day => [day, showStart(choice.month, day)])], draft.start, start => set({ start, month: start === null ? null : choice.month }));
}

/** Why a sighting is hard to believe, or null if nothing speaks against it. */
function doubtAbout(entry) {
  if (!entry.place) return null;
  const crescent = crescentOn(entry.evening, entry.place, entry.place.zone);
  if (crescent && crescent.sunset > now()) return t('not_yet_evening', entry.place.name);
  if (entry.kind !== 'SEEN') return null;
  const states = { [State.BEFORE_NEW_MOON]: 'impossible_before_new_moon', [State.MOON_SETS_FIRST]: 'impossible_moon_sets_first', [State.NOT_NEW]: 'impossible_not_new' };
  const key = !crescent ? 'impossible_no_sunset' : states[crescent.state] ?? (MODELS.every(model => model.zoneOf(crescent)?.aid === Aid.NOT_VISIBLE) ? 'unlikely_by_both' : null);
  return key && t(key, entry.place.name);
}
async function save(problem) {
  const { kind } = draft, isAnnouncement = kind === 'ANNOUNCEMENT', typed = name => (draft[name] ?? '').trim();
  // Only what belongs to the kind of record.
  const entry = {
    kind, evening: draft.evening, replaces: draft.replaces, place: isAnnouncement ? null : draft.place, seenWith: kind === 'SEEN' ? draft.seenWith : null, authority: isAnnouncement ? typed('authority') : '',
    announcedAt: isAnnouncement ? draft.announcedAt : null, month: isAnnouncement ? draft.month : null, start: isAnnouncement ? draft.start : null, source: typed('source'), note: typed('note'),
  };
  if (isAnnouncement && !entry.authority) {
    problem.textContent = t('authority_needed');
    return document.getElementById('record-authority').focus();
  }
  const doubt = doubtAbout(entry);
  if (doubt && !await ask(t('check_record'), doubt, t('save_anyway'), t('go_back'))) return;
  book.add(Object.fromEntries(Object.entries(entry).filter(([, value]) => value !== null && value !== undefined && value !== '')));
  draft = null;
  const start = kind === 'SEEN' ? entry.evening + 1 : entry.start;
  if (start !== null && ['SEEN', 'ANNOUNCEMENT'].includes(kind)) await offerToBegin(entry, start);
  go('log');
}
/** Asks whether the month should begin on that day, if that fits the month before and would change something. */
async function offerToBegin(entry, start) {
  const calendar = calendarAt(entry.evening), choice = choiceAt(calendar, entry.evening), before = calendar.startOf(choice.month), isSame = before.date === start;
  const isSettled = [Certainty.CONFIRMED, Certainty.SET_BY_PERSON].includes(before.certainty);
  // An old record is history. It should not move the months of a calendar that has long passed.
  if ((isSame && isSettled) || todayHere() - start > 60) return;
  if (start !== choice.ifSeen && start !== choice.ifNotSeen) {
    if (entry.kind === 'ANNOUNCEMENT') await tell(t('does_not_fit', text.hijriMonth(choice.month), text.medium(start), text.hijriMonth(choice.month - 1), start - choice.evening + 28));
    return;
  }
  const title = t(isSame ? 'confirm_month' : 'begin_month', text.hijriMonth(choice.month), text.medium(start)), why = isSame ? t('confirm_month_why') : t('begin_month_why', text.full(before.date));
  if (!await ask(title, why, t(isSame ? 'confirm_start' : 'change_calendar'), t('leave_calendar'))) return;
  own.set(settings.country, choice.month, start);
  if (announcedIn(settings.country).has(choice.month)) own.keep(settings.country, choice.month);
}
