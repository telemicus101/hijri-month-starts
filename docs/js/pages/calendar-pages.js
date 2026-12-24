// The pages about dates: new moons, when months begin, the year ahead, adding dates to a calendar, and the converter.
import { COUNTRIES, Certainty, DateConverter, ENTRY_KINDS, MonthCalendar, YearAhead, firstWhiteDay, fromDays, isoDate, month, monthNumber, monthYear, table, toDays } from '../hijri.js';
import { Aid, Sky, nextPhase } from '../sky.js';
import { crescentOn, datesAfter, newMoonsBetween } from '../evenings.js';
import { announcedIn, calendarBasis, country, isInsideClaude, knownStarts, own, places, read, settings, starts, usesAnnouncements, write } from '../store.js';
import * as text from '../text.js';
import { chosenModel, now, t, todayHere } from '../text.js';
import { askFor, button, cardTitle, certaintyChip, group, h, icon, iconButton, letter, option, outside, paragraphs, row, saveFile, shareReport, sheet, switchRow, toast } from '../ui.js';
import { moon } from '../pictures.js';
import { dateIn, deviceZone } from '../zones.js';
import { FIRST_EVENING, LAST_EVENING, askDate, lookAt, viewing } from '../viewing.js';
import { go, refresh } from '../app.js';
import { findPlace } from './places.js';
import { showInCalendar } from './home.js';
import { methodTitle } from './ways.js';

const dateBox = (date, ...more) => h('span.date-box', h('span', text.shortMonth(date)), h('strong', fromDays(date).day), more);

// ---- New moons by year ----

let newMoonYear = null;
/** Every new moon of a year, and when its crescent can first be seen from the chosen place. */
export function newMoons() {
  const { place } = settings, { zone } = place, model = chosenModel();
  const year = newMoonYear ?? fromDays(dateIn(nextPhase(now(), 0), zone)).year, [first, last] = [FIRST_EVENING, LAST_EVENING].map(date => fromDays(date).year);
  const show = other => {
    newMoonYear = other;
    refresh(true);
  };
  const typeYear = () => askFor(t('type_year'), [{ id: 'year', label: t('year'), attributes: { inputmode: 'numeric', value: String(year) } }], t('ok'), ([typed]) => {
    if (!/^\d{4}$/.test(typed) || +typed < first || +typed > last) return [0, t('year_wrong', first, last)];
    show(+typed);
  });
  const rows = newMoonsBetween(toDays(year, 1, 1), toDays(year + 1, 1, 1), zone).map(newMoon => {
    const evenings = datesAfter(newMoon, zone).filter(date => date <= LAST_EVENING), day = crescentOn(evenings[0], place, zone);
    const seen = evenings.find(date => {
      const crescent = crescentOn(date, place, zone), found = crescent && model.zoneOf(crescent);
      return found && found.aid <= Aid.PERHAPS_BY_EYE;
    });
    const clock = text.clockFor(zone), date = dateIn(newMoon, clock);
    const words = !day ? t('no_sunset_that_day') : t(newMoon < day.sunset ? 'before_sunset' : 'after_sunset_at', text.time(day.sunset, zone));
    return h('button.year-row-item', { type: 'button', onclick: () => lookAt('tonight', seen ?? evenings[0], place) }, dateBox(date),
      h('span.row-words', h('span.row-title', text.weekdayAndTime(newMoon, zone), h('span.light', ` · ${text.distance(dateIn(now(), clock), date)}`)), h('span.row-detail', t('time_utc', text.dateAndTime(newMoon, 'UTC'))),
        h('span.row-detail', words), h('span.row-detail.accent', seen === undefined ? t('not_visible_soon') : t('first_visible', text.medium(seen)))),
      seen !== undefined && letter(crescentOn(seen, place, zone), model));
  });
  return {
    title: t('new_moons'), bar: h('div.chips', h('button.chip', { type: 'button', id: 'place-chip', 'aria-label': t('place_and_change', text.fullName(place)), onclick: () => findPlace(found => {
      viewing.visited = null;
      places.use(found);
      refresh();
    }) }, icon('pin'), h('span', places.labelOf(place))),
    h('div.chip.stepper', iconButton('previous', t('previous_year'), () => show(year - 1), { id: 'year-before', disabled: year <= first }), h('button.date', { type: 'button', id: 'year', 'aria-label': t('year_and_change', year), onclick: typeYear }, year),
      iconButton('next', t('next_year'), () => show(year + 1), { id: 'year-after', disabled: year >= last }))),
    content: [h('div.rows', rows), h('div.foot', h('p', t('about_new_moons', text.modelLabel(model), place.name)), text.clockNote(zone) && h('p', text.clockNote(zone)))],
  };
}

// ---- When months begin, country by country ----

let comparedMonth = null;
export function monthStarts() {
  const thisMonth = table.monthOf(todayHere()), m = comparedMonth ?? thisMonth + 1, sky = new Sky(now());
  const step = by => () => {
    comparedMonth = m + by;
    refresh();
  };
  const isElsewhere = text.clockFor(settings.place.zone) !== deviceZone();
  return {
    title: t('month_starts_heading'), content: [
      h('section.card.moon-now', moon(sky.phaseAngle), h('div', h('strong', text.describeMoon(sky)), h('p', t('next_new_moon', text.dateAndTime(nextPhase(now(), 0))), h('br'), t('next_full_moon', text.dateAndTime(nextPhase(now(), 180)))), isElsewhere && h('p.small', t('phone_time')))),
      h('div.stepper-row', iconButton('previous', t('previous_month'), step(-1), { id: 'month-before', disabled: m <= thisMonth - 12 }), h('div', h('p.small.accent', t('month_begins')), h('h2.headline', text.hijriMonth(m))),
        iconButton('next', t('next_month'), step(1), { id: 'month-after', disabled: m >= thisMonth + 14 })),
      h('div.card-grid', COUNTRIES.map(c => countryCard(c, new MonthCalendar(c, knownStarts(c.code), m - 1, m), m))),
      row(t('open_methods'), null, null, { address: '#ways' }),
      h('div.foot', h('p', t('about_predictions', text.medium(dateIn(starts.updated, deviceZone())))), isInsideClaude && h('p', t('starts_offline'))),
    ],
  };
}
function countryCard(c, calendar, m) {
  const start = calendar.startOf(m);
  return h('section.card', h('div.card-head', cardTitle(text.countryLabel(c)), certaintyChip(start.certainty)), h('p.month-start', text.full(start.date)),
    h('p', eveningBefore(c, calendar.startOf(m - 1).date)), h('p.small', t(`rule_${c.key}`)), start.source && start.certainty === Certainty.CONFIRMED && outside(t('open_source'), start.source));
}
/** Where the Moon is on the evening that decides whether a month begins. */
function eveningBefore(c, previousStart) {
  const crescent = c.crescentBefore(previousStart), evening = text.medium(previousStart + 28), where = t(`place_${crescent.place.key}`), future = crescent.sunset < now() ? '' : '_future';
  if (!crescent.setsAfterSun) return t(`evidence_down${future}`, evening, where);
  return t(`evidence_up${future}`, evening, text.degrees(crescent.altitude), where, text.degrees(crescent.elongation), crescent.lagMinutes);
}

// ---- The year ahead ----

export function yearAhead() {
  const { rule, known } = calendarBasis(), today = todayHere(), year = new YearAhead(today, rule, known);
  const whenIs = date => t('years_and_distance', text.medium(date), text.distanceInSentence(today, date));
  const item = (date, title, details, certainty) => h('button.year-row-item', { type: 'button', onclick: () => showInCalendar(date) }, dateBox(date),
    h('span.row-words', h('span.row-title', title), details.filter(Boolean).map(words => h('span.row-detail', words))), certaintyChip(certainty));
  const whiteDays = start => {
    const day = firstWhiteDay(start.month);
    return day && t('white_days_from', text.shortDay(start.date + day - 1));
  };
  return {
    title: t('year_ahead'), actions: iconButton('share', t('share'), () => {
      const line = (name, date, certainty) => ({ row: name, values: [t('date_and_distance', text.medium(date), t(certainty).toLowerCase())] });
      shareReport({
        title: t('year_ahead'), subtitle: `${t('calendar_follows', methodTitle())}\n${t('year_as_of', text.full(today))}`, blocks: [
          { heading: t('year_big_days') }, ...year.bigDays.map(d => line(text.eventTitle(d.event, d.hijri), d.date, d.certainty)), { heading: t('year_months') },
          ...year.months.map(s => line(text.hijriMonth(s.month), s.date, s.certainty)), ...[t('about_year'), text.madeBy()].map(words => ({ words, small: true })),
        ],
      });
    }), content: [
      h('p.accent', t('calendar_follows', methodTitle())),
      h('div.columns', h('div', group(t('year_big_days'), year.bigDays.map(d => item(d.date, text.eventTitle(d.event, d.hijri), [whenIs(d.date)], d.certainty))), h('div.gap', row(t('export_title'), t('export_detail'), null, { iconName: 'calendar_add', address: '#add-dates' }))),
        h('div', group(t('year_months'), year.months.map(s => item(s.date, text.hijriMonth(s.month), [whenIs(s.date), whiteDays(s)], s.certainty))))),
      h('div.foot', h('p', t('about_year'))),
    ],
  };
}

// ---- Dates for another calendar ----

const FIRST_KINDS = ['remind_ramadan_and_eids', 'export_hajj', 'remind_ashura'];
export function addDates() {
  const chosen = read('export', { kinds: FIRST_KINDS, remind: true }), { rule, known } = calendarBasis(), entries = new YearAhead(todayHere(), rule, known).entries(chosen.kinds.filter(kind => ENTRY_KINDS[kind]));
  const keep = changes => {
    write('export', { ...chosen, ...changes });
    refresh();
  };
  const download = async () => {
    try {
      await saveFile('ahilla-dates.ics', calendarFile(entries, chosen.remind), 'text/calendar');
      toast(t('export_done'));
    } catch { /* the person changed their mind */ }
  };
  return {
    title: t('export_title'), content: [
      group(t('export_what'), Object.keys(ENTRY_KINDS).map(kind => switchRow(t(kind), null, chosen.kinds.includes(kind), isOn => keep({ kinds: isOn ? [...chosen.kinds, kind] : chosen.kinds.filter(k => k !== kind) }), `kind-${kind}`))),
      h('div.gap', group(null, switchRow(t('export_reminder'), t('export_reminder_detail'), chosen.remind, remind => keep({ remind }), 'export-remind'))),
      h('div.buttons', button(entries.length ? text.plural('export_add', entries.length) : t('export_nothing'), download, 'main', { id: 'download', disabled: !entries.length })),
      group(t('export_good_to_know'), row(t('export_how'), t('export_how_detail')), row(t('export_moves'), t('export_moves_detail')), row(t('export_evening'), t('export_evening_detail'))),
    ],
  };
}
const DETAILS = { predicted: 'entry_predicted_detail', calculated: 'entry_calculated_detail', printed: 'entry_printed_detail', set_by_you: 'entry_set_detail', confirmed: 'entry_confirmed_detail' };
/** An iCalendar file (RFC 5545). The same event keeps its UID, so that importing a newer file moves it. */
export function calendarFile(entries, withReminder) {
  const plain = words => words.replace(/[\\;,]/g, '\\$&').replaceAll('\n', '\\n'), day = date => isoDate(date).replaceAll('-', '');
  const stamp = new Date().toISOString().replace(/[-:]|\.\d+/g, ''), sequence = Math.floor(Date.now() / 60000) - 29_000_000;
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Ahilla//Web//EN', 'CALSCALE:GREGORIAN', 'METHOD:PUBLISH', 'X-WR-CALNAME:Ahilla'];
  for (const { event, hijri, date, certainty, length } of entries) {
    const name = event === 'white_day' ? t('entry_white_days') : text.eventTitle(event, hijri);
    const title = certainty === Certainty.PREDICTED ? t('entry_predicted', name) : certainty === Certainty.CALCULATED ? t('entry_calculated', name) : name;
    lines.push('BEGIN:VEVENT', `UID:${event}-${monthYear(hijri.month)}-${monthNumber(hijri.month)}-${hijri.day}@ahilla`, `DTSTAMP:${stamp}`, `SEQUENCE:${sequence}`, `DTSTART;VALUE=DATE:${day(date)}`, `DTEND;VALUE=DATE:${day(date + length)}`,
      `SUMMARY:${plain(title)}`, `DESCRIPTION:${plain(`${text.hijri(hijri)}. ${t(DETAILS[certainty] ?? DETAILS.predicted)}`)}`, 'TRANSP:TRANSPARENT');
    // Six hours before midnight is 18:00 the evening before.
    if (withReminder) lines.push('BEGIN:VALARM', 'ACTION:DISPLAY', 'TRIGGER:-PT6H', `DESCRIPTION:${plain(title)}`, 'END:VALARM');
    lines.push('END:VEVENT');
  }
  return [...lines, 'END:VCALENDAR'].map(folded).join('\r\n') + '\r\n';
}
/** No line may be longer than 75 bytes. */
function folded(line) {
  const parts = [''], encoder = new TextEncoder();
  let size = 0;
  for (const character of line) {
    const bytes = encoder.encode(character).length;
    if (size + bytes > 73) {
      parts.push('');
      size = 0;
    }
    parts[parts.length - 1] += character;
    size += bytes;
  }
  return parts.join('\r\n ');
}

// ---- The converter ----

const FIRST_CONVERTED = table.startOf(month(1300, 1)), LAST_CONVERTED = table.startOf(month(1501, 1)) - 2;
let converted = null, wasAfterSunset = false;
export function convert(date) {
  converted = Math.min(Math.max(date, FIRST_CONVERTED), LAST_CONVERTED);
  wasAfterSunset = false;
  go('converter');
}
export function converter() {
  const today = todayHere(), { rule, known } = calendarBasis(), dates = new DateConverter(today, rule, known), date = converted ?? today, later = wasAfterSunset ? 1 : 0;
  const hijri = dates.toHijri(date + later), times = dates.nextTimes(hijri, 3);
  const show = other => {
    converted = Math.min(Math.max(other, FIRST_CONVERTED), LAST_CONVERTED);
    refresh();
  };
  return {
    title: t('date_converter'), content: [
      h('section.card', option(t('gregorian_date'), text.full(date), () => askDate(t('gregorian_date'), date, FIRST_CONVERTED, LAST_CONVERTED, show), 'gregorian-date'),
        option(t('hijri_date'), text.hijri(hijri), () => askHijri(hijri, dates, found => show(dates.toGregorian(found) - later)), 'hijri-date'), h('p.arabic.center', { lang: 'ar', dir: 'rtl' }, text.arabicDate(hijri)),
        switchRow(t('after_sunset'), t('after_sunset_why'), wasAfterSunset, isOn => {
          wasAfterSunset = isOn;
          refresh();
        }, 'after-sunset')),
      times.length > 0 && h('section.card', cardTitle(t('next_times')), times.map(time => h('div.next-time', h('div', h('strong', text.medium(time.date)), h('p.small', t('years_and_distance', text.plural('hijri_years', monthYear(time.hijri.month) - monthYear(hijri.month)), text.distance(today, time.date)))), certaintyChip(time.certainty)))),
      h('div.foot', h('p', t('about_converter'))),
    ],
  };
}
function askHijri(hijri, dates, onChosen) {
  const choice = (id, label, values, current, onchange) => h('label.field', h('span', t(label)), h('select', { id, onchange }, values.map(([value, words]) => h('option', { value, selected: value === current }, words))));
  const year = h('input', { id: 'hijri-year', type: 'number', inputmode: 'numeric', min: 1300, max: 1500, required: true, value: monthYear(hijri.month), oninput: () => limitDays() });
  const months = choice('hijri-month', 'month', t('hijri_months').map((name, i) => [i + 1, name]), monthNumber(hijri.month), () => limitDays()), days = choice('hijri-day', 'day', Array.from({ length: 30 }, (_, i) => [i + 1, String(i + 1)]), hijri.day);
  const [monthBox, dayBox] = [months, days].map(field => field.querySelector('select')), chosen = () => month(+year.value, +monthBox.value);
  const limitDays = () => {
    if (!year.checkValidity()) return;
    const isShort = dates.lengthOf(chosen()) === 29;
    dayBox.options[29].disabled = isShort;
    if (isShort && dayBox.value === '30') dayBox.value = '29';
  };
  sheet(close => h('form', { onsubmit: event => {
    event.preventDefault();
    close();
    onChosen({ month: chosen(), day: +dayBox.value });
  } }, h('h2.sheet-title', t('hijri_date')), h('div.fields', days, months, h('label.field', h('span', t('year')), year)), h('div.buttons', h('button.button.main', t('ok')), button(t('cancel'), close))), { label: t('hijri_date') });
  limitDays();
}

// ---- Setting when a month begins, for example after hearing it at the mosque ----

export function setMonth() {
  const today = todayHere(), thisMonth = table.monthOf(today), announced = usesAnnouncements() ? announcedIn(settings.country) : new Map(), { rule, known } = calendarBasis();
  const calendarOf = starts => new MonthCalendar(rule, starts, thisMonth - 3, thisMonth + 3), choice = calendarOf(known).choiceOn(today), m = choice.month;
  const set = known.get(m)?.source === null ? known.get(m).date : null, without = new Map(known);
  if (announced.has(m)) without.set(m, announced.get(m)); else without.delete(m);
  const automatic = calendarOf(without).startOf(m), before = text.hijriMonthName(m - 1);
  const pick = (which, date) => {
    own.set(settings.country, which, date);
    // A choice made here already knows of the announcement, so the calendar need not ask about it.
    if (date !== null && announced.has(which)) own.keep(settings.country, which);
    refresh();
  };
  const reason = { confirmed: 'automatic_confirmed', printed: 'automatic_printed', calculated: 'automatic_calculated' }[automatic.certainty] ?? 'automatic_predicted';
  const answer = (date, title, why) => h('button.choice', { type: 'button', role: 'radio', id: `start-${date}`, 'aria-checked': String(set === date), onclick: () => pick(m, date) }, h('span.dot'), h('span', h('strong', title), h('span.row-detail', why)));
  const others = [...own.setIn(settings.country)].filter(([other]) => other !== m).sort((a, b) => b[0] - a[0]);
  return {
    title: t('set_month_start'), content: [
      h('section.card', h('h2.headline', settings.method === 'AUTHORITY' ? t('when_does_it_begin', text.hijriMonth(m), text.countryInSentence(country())) : t('question_title', text.hijriMonth(m))),
        h('div', { role: 'radiogroup', 'aria-label': t('set_month_start') }, answer(null, t('automatic'), t(reason, text.full(automatic.date))),
          answer(choice.ifSeen, text.full(choice.ifSeen), t('if_seen', before, text.medium(choice.evening))), answer(choice.ifNotSeen, text.full(choice.ifNotSeen), t('if_not_seen', before)))),
      set !== null && automatic.certainty === Certainty.CONFIRMED && automatic.date !== set && h('p.notice', t('announced_differs', text.countryInSentence(country()), text.full(automatic.date))),
      others.length > 0 && h('section.card', cardTitle(t('other_months_set')), others.map(([other, date]) => h('div.next-time', h('div', h('strong', text.hijriMonth(other)), h('p.small', text.full(date))), iconButton('close', t('remove_month', text.hijriMonth(other)), () => pick(other, null))))),
      h('div.foot', paragraphs(t('about_month_start'))),
    ],
  };
}
