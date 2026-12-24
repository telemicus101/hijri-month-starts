// The calendar: the Moon and a month on top, and the list of events below or beside it.
import { COUNTRIES, EVENTS, FIRST_DATE, GREGORIAN_YEARS, HIJRI_YEARS, LAST_DATE, fromDays, month, monthNumber, monthYear, table, toDays } from '../hijri.js';
import { Sky, nextPhase, sunsetOrNull } from '../sky.js';
import { crescentOn, moonriseOn } from '../evenings.js';
import { announcedIn, change, country, own, settings, usesAnnouncements } from '../store.js';
import * as text from '../text.js';
import { chosenModel, now, t } from '../text.js';
import { ask, askFor, button, certaintyChip, choose, h, icon, iconButton, outcomeOf, segments, sheet } from '../ui.js';
import { moonArc } from '../pictures.js';
import { go, refresh, theCalendar } from '../app.js';
import { lookAt } from '../viewing.js';
import { methodTitle } from './ways.js';
import { convert } from './calendar-pages.js';

let selected = null; // the day that was chosen, or null
let middle = null; // a day on the month that is shown, or null for today
let monthsListed = 3;
let showsEarlier = false;
const clamp = (x, low, high) => Math.min(Math.max(x, low), high);

function calendarAround(date) {
  const calendar = theCalendar();
  if (!calendar.has(date)) return calendar.around(date);
  const page = calendar.pageOf(date);
  const isAtTheEdge = (page === 0 && calendar.hasEarlier) || (page === calendar.pageCount - 1 && calendar.hasLater);
  return isAtTheEdge ? calendar.around(date) : calendar;
}

/** Shows a day of the calendar, from another page too. */
export function showInCalendar(date) {
  selected = middle = clamp(date, FIRST_DATE, LAST_DATE);
  go('home');
  scrollTo(0, 0);
}

export function home() {
  const calendar = calendarAround(clamp(middle ?? selected ?? theCalendar().today, FIRST_DATE, LAST_DATE));
  const { today } = calendar, shown = middle ?? selected ?? today, page = calendar.page(calendar.pageOf(shown));
  const goTo = date => {
    middle = clamp(date, FIRST_DATE, LAST_DATE);
    monthsListed = 3;
    showsEarlier = false;
    refresh();
  };
  const goToToday = () => {
    selected = null;
    goTo(today);
  };
  const first = page.days[0].date, last = page.days.at(-1).date;
  const step = side => {
    const date = side < 0 ? first - 1 : last + 1;
    if (date >= FIRST_DATE && date <= LAST_DATE) goTo(date);
  };
  const choice = { goTo, goToToday, page, calendar };
  offerAnnouncement();
  return {
    content: [
      strip(calendar, goToToday),
      h('div.home',
        h('section.month', { 'aria-label': t('month') }, monthHead(calendar, page, step, choice), grid(calendar, page, goTo, step)),
        h('section.events', { 'aria-label': text.gregorianMonth(first) }, eventList(calendar, page, goTo))),
    ],
  };
}

function strip(calendar, goToToday) {
  const isOther = selected !== null && selected !== calendar.today;
  const moment = isOther ? sunsetOrNull(selected, settings.place) ?? selected * 86400 + 64800 : now();
  const sky = new Sky(moment), hijri = isOther ? calendarAround(selected).day(selected).hijri : calendar.hijriToday;
  const next = [['next_new_moon', 0], ['next_full_moon', 180]].map(([words, angle]) => [words, nextPhase(moment, angle)]).sort((a, b) => a[1] - b[1]);
  return h('header.strip', h('div.strip-inside',
    h('div.strip-top',
      h('div', h('h1', t('app_name')), h('button.follows', { type: 'button', id: 'follows', 'aria-label': t('follows_and_change', methodTitle()), onclick: changeWhatItFollows }, methodTitle(), icon('down'))),
      h('div.strip-buttons', iconButton('today', t('go_to_today'), goToToday, { id: 'go-to-today' }), h('a.icon-button', { href: '#options', 'aria-label': t('settings'), title: t('settings') }, icon('settings')))),
    h('a.moon-link', { href: '#tonight', 'aria-label': `${text.describeMoon(sky)}. ${t('section_tonight')}` }, moonArc(sky.phaseAngle)),
    h('div.strip-words',
      h('div', h('strong', text.describeMoon(sky)), isOther ? h('span', t('moon_at', text.medium(selected))) : next.map(([words, when]) => h('span', t(words, text.dateAndTime(when))))),
      h('div.strip-date', h('span.arabic', { lang: 'ar', dir: 'rtl' }, text.arabicDate(hijri)), h('span', text.hijri(hijri))))));
}

function changeWhatItFollows() {
  if (settings.method !== 'AUTHORITY') return go('ways');
  choose(t('choose_country'), COUNTRIES.map(c => [c.code, text.countryLabel(c)]), settings.country, code => {
    change({ country: code });
    refresh();
  });
}

const pageTitle = (calendar, page) => calendar.hijriFirst ? text.hijriMonth(page.days[0].hijri.month) : text.gregorianMonth(page.days[0].date);

function monthHead(calendar, page, step, choice) {
  const { hijriFirst } = calendar, first = page.days[0];
  // The months of the other calendar on this page, and when they begin.
  const year = day => hijriFirst ? fromDays(day.date).year : monthYear(day.hijri.month);
  const name = (day, withYear) => hijriFirst ? (withYear ? text.gregorianMonth : text.monthName)(day.date) : (withYear ? text.hijriMonth : text.hijriMonthName)(day.hijri.month);
  const later = page.changes.map(index => t('month_from', name(page.days[index], year(page.days[index]) !== year(first)), text.ordinal(index + 1)));
  const title = pageTitle(calendar, page);
  return h('div.month-head',
    h('div', h('button.month-name', { type: 'button', id: 'month-name', 'aria-label': t('month_and_change', title), onclick: () => monthSheet(choice) }, title, icon('down')),
      h('p.other-months', name(first, true), later.map(words => [', ', h('span', words)]))),
    h('div.month-steps', iconButton('previous', t('previous_month'), () => step(-1), { id: 'month-before', disabled: first.date <= FIRST_DATE }),
      iconButton('next', t('next_month'), () => step(1), { id: 'month-after', disabled: page.days.at(-1).date >= LAST_DATE })));
}

/** An ordinary day is plum, and a day with an event is garnet. */
function dayKind(day, today) {
  const kind = !day.events.length ? 'plain' : day.events.length === 1 && day.events[0] === 'first_of_month' ? 'month-start' : 'event';
  const isRamadan = monthNumber(day.hijri.month) === 9;
  return `${kind}${isRamadan ? '.ramadan' : ''}${day.date === today ? '.today' : ''}${day.date === selected ? '.selected' : ''}`;
}

function grid(calendar, page, goTo, step) {
  const { hijriFirst, today } = calendar, change = page.changes[0];
  const focusDay = [selected, today].map(date => page.days.findIndex(d => d.date === date)).find(index => index >= 0) ?? 0;
  const cells = page.days.map((day, index) => {
    const [main, other] = hijriFirst ? [day.hijri.day, day.day] : [day.day, day.hijri.day];
    // A line in steps shows where the other calendar's month begins.
    const place = index + page.blanks, start = change + page.blanks, line = change === undefined ? ''
      : place >= start && place < start + 7 ? `.line-above${place === start && start % 7 ? '.line-before' : ''}` : '';
    const label = [text.full(day.date), text.hijri(day.hijri), ...day.events.map(e => text.eventTitle(e, day.hijri))].join('. ');
    return h(`button.day.${dayKind(day, today)}${line}`, {
      type: 'button', id: `day-${day.date}`, tabindex: index === focusDay ? 0 : -1, 'aria-label': label, 'aria-current': day.date === today ? 'date' : null,
      onclick: () => {
        selected = middle = day.date;
        refresh();
        daySheet(day, today);
      },
    }, h('span.main-number', main), h('span.other-number', other));
  });
  const weekdays = Array.from({ length: 7 }, (_, i) => toDays(2023, 1, 1) + i); // This was a Sunday.
  const box = h('div.grid', weekdays.map(date => h('span.weekday', { title: text.weekdayLong(date) }, text.weekdayLong(date)[0])),
    page.blanks > 0 && h('span', { style: `grid-column: span ${page.blanks}` }), cells);
  box.addEventListener('keydown', event => {
    const days = { ArrowLeft: -1, ArrowRight: 1, ArrowUp: -7, ArrowDown: 7 }[event.key], from = +event.target.id?.slice(4);
    if (!days && !['PageUp', 'PageDown'].includes(event.key)) return;
    event.preventDefault();
    if (!days) return step(event.key === 'PageUp' ? -1 : 1);
    const to = from + days;
    if (to < FIRST_DATE || to > LAST_DATE) return;
    if (!document.getElementById(`day-${to}`)) goTo(to);
    document.getElementById(`day-${to}`)?.focus();
  });
  let start = null;
  box.addEventListener('touchstart', event => {
    start = event.touches.length === 1 ? event.touches[0] : null;
  }, { passive: true });
  box.addEventListener('touchend', event => {
    if (!start) return;
    const x = event.changedTouches[0].clientX - start.clientX, y = event.changedTouches[0].clientY - start.clientY;
    if (Math.abs(x) > 50 && Math.abs(x) > 2 * Math.abs(y)) {
      event.preventDefault(); // so that it isn't a tap too
      step(x < 0 ? 1 : -1);
    }
  });
  return box;
}

function eventList(calendar, page, goTo) {
  const { today, hijriFirst } = calendar, list = [];
  const pages = Array.from({ length: monthsListed }, (_, i) => page.index + i).filter(index => index < calendar.pageCount);
  let hidesSome = false;
  for (const index of pages) {
    const { days } = calendar.page(index), isNow = days[0].date <= today && days.at(-1).date >= today;
    const all = days.filter(day => day.events.length || day.date === today || day.date === selected);
    // In this month, what is over is only shown when asked for.
    const rows = isNow && !showsEarlier ? all.filter(day => day.date >= today || day.date === selected) : all;
    const hides = rows.length < all.length;
    hidesSome ||= hides;
    list.push(h('div.events-head', h('h2', pageTitle(calendar, calendar.page(index))), hides && button([icon('up'), t('earlier')], () => {
      showsEarlier = true;
      refresh();
    }, 'plain', { id: 'earlier' })));
    list.push(h('ul.event-days', rows.map(day => eventRow(day, today, hijriFirst, goTo))));
  }
  if (pages.at(-1) < calendar.pageCount - 1) list.push(h('div.buttons.center', button(t('later_dates'), () => {
    monthsListed += 3;
    refresh();
  }, '', { id: 'later-dates' })));
  return list;
}

const LOOKS = { crescent: 'event_crescent', mosque: 'event_mosque', lantern: 'event_lantern', kaaba: 'event_kaaba', mountain: 'event_mountain' };
export function eventLabel(event, hijri) {
  const { look } = EVENTS[event], isBig = look in LOOKS;
  return h(`span.event-label${isBig ? '.big' : ''}`, isBig ? icon(LOOKS[look]) : look === 'fasting' ? icon('fasting') : look === 'white' ? icon('full_moon') : null, h('span', text.eventTitle(event, hijri)));
}
function eventRow(day, today, hijriFirst, goTo) {
  return h('li', h('button.event-day', {
    type: 'button', id: `event-${day.date}`, onclick: () => {
      selected = day.date;
      // On a phone the calendar is above the list.
      if (matchMedia('(max-width: 899px)').matches) scrollTo({ top: 0 });
      goTo(day.date);
    },
  }, h('span.event-date', h('span', text.weekdayShort(day.date)), h(`span.event-number.${dayKind(day, today)}`, hijriFirst ? day.hijri.day : day.day)),
  h('span.event-words', day.events.length ? day.events.map(event => eventLabel(event, day.hijri)) : h('span.event-label', t('no_event')),
    h('span.event-foot', h('span', t('date_and_distance', hijriFirst ? text.shortDate(day.date) : text.hijri(day.hijri), text.distanceInSentence(today, day.date))), certaintyChip(day.certainty)))));
}

/** What there is to know about one day, and where to go from it. */
function daySheet(day, today) {
  const { place } = settings, { zone } = place, crescent = crescentOn(day.date, place, zone), isUp = !!crescent?.isUp;
  const about = day.events.map(event => text.eventTitle(event, day.hijri));
  if (day.hijri.day === 29 && day.date >= today) about.push(t('evening_to_look', text.hijriMonthName(day.hijri.month + 1), text.hijriMonthName(day.hijri.month)));
  const time = (label, moment) => h('div', h('dt', t(label)), h('dd', moment === null || moment === undefined ? t('none') : text.time(moment, zone)));
  // Only the evenings around the new moon have a crescent to judge.
  const isJudged = isUp || day.hijri.day >= 29, model = chosenModel(), name = text.fullName(place);
  sheet(close => {
    const then = action => () => {
      close();
      action();
    };
    return [
      h('div.sheet-head', h('h2.sheet-title', text.hijri(day.hijri)), iconButton('close', t('close'), close)),
      h('p', t('date_and_distance', text.full(day.date), text.distanceInSentence(today, day.date))), certaintyChip(day.certainty),
      about.length > 0 && h('div.day-about', about.map(words => h('p', words))),
      h('dl.times', time('sunset', crescent?.sunset), isUp ? [time('moonset', crescent.moonset), time('best_time', crescent.bestTime)] : time('moonrise', moonriseOn(day.date, place, zone))),
      h('p.small', isJudged ? t('from_place_by', name, text.modelLabel(model)) : t('from_place', name)),
      isJudged && h('p', outcomeOf(crescent, model)),
      h('div.buttons.two', button(t('full_report'), then(() => lookAt('tonight', day.date, place)), 'main'), button(t('see_map'), then(() => lookAt('map', day.date, place))),
        button(t('set_month_start'), then(() => go('set-month'))), button(t('convert_date'), then(() => convert(day.date)))),
    ];
  }, { label: text.hijri(day.hijri) });
}

/** Goes to any month of either calendar. */
function monthSheet({ goTo, goToToday, page, calendar }) {
  let isHijri = calendar.hijriFirst;
  const first = page.days[0], shown = { year: fromDays(first.date).year, month: fromDays(first.date).month }, shownHijri = page.days.at(-1).hijri.month;
  let year = isHijri ? monthYear(shownHijri) : shown.year;
  const limits = () => isHijri ? HIJRI_YEARS : GREGORIAN_YEARS;
  const box = h('div');
  function otherYears() {
    if (isHijri) return t('gregorian_years', ...[table.startOf(month(year, 1)), table.startOf(month(year + 1, 1)) - 1].map(date => fromDays(date).year));
    return t('hijri_years_span', ...[toDays(year, 1, 1), toDays(year, 12, 31)].map(date => monthYear(table.monthOf(date))));
  }
  function switchTo(hijri) {
    if (hijri === isHijri) return;
    const half = isHijri ? table.startOf(month(year, 7)) : toDays(year, 7, 1), isOwnYear = year === (isHijri ? monthYear(shownHijri) : shown.year);
    isHijri = hijri;
    year = isOwnYear ? (hijri ? monthYear(shownHijri) : shown.year) : hijri ? monthYear(table.monthOf(half)) : fromDays(half).year;
    fill();
  }
  let close;
  function choice(number) {
    const isShown = isHijri ? shownHijri === month(year, number) : shown.year === year && shown.month === number;
    const go = () => {
      close();
      let date = toDays(year, number, 1);
      if (isHijri) date = clamp(calendar.around(table.startOf(month(year, number))).startOf(month(year, number)), FIRST_DATE, LAST_DATE);
      // In the other calendar's pages it is marked, or it could be missed.
      if (isHijri !== calendar.hijriFirst) selected = date;
      goTo(date);
    };
    return h('button.button', { type: 'button', 'aria-pressed': String(isShown), onclick: go }, isHijri ? t('hijri_months')[number - 1] : text.monthName(toDays(2000, number, 1)));
  }
  const typeYear = () => askFor(t('type_year'), [{ id: 'year', label: t('year'), attributes: { inputmode: 'numeric', value: String(year) } }], t('ok'), ([typed]) => {
    const [from, to] = limits();
    if (!/^\d{4}$/.test(typed) || +typed < from || +typed > to) return [0, t('year_wrong', from, to)];
    year = +typed;
    fill();
  });
  const stepYear = (by, name, words) => iconButton(name, t(words), () => {
    year += by;
    fill();
  }, { id: `year-${name}`, disabled: by < 0 ? year <= limits()[0] : year >= limits()[1] });
  function fill() {
    const focused = document.activeElement?.id;
    box.replaceChildren(
      segments(t('month'), [[false, t('gregorian')], [true, t('hijri')]], isHijri, switchTo),
      h('div.year-row', stepYear(-1, 'previous', 'previous_year'), h('button.year', { type: 'button', id: 'year', onclick: typeYear }, h('strong', year), h('span', otherYears())), stepYear(1, 'next', 'next_year')),
      h('div.months', Array.from({ length: 12 }, (_, i) => choice(i + 1))),
      h('div.buttons.two', button(t('go_to_today'), () => {
        close();
        goToToday();
      }), button(t('type_year'), typeYear)));
    if (focused) document.getElementById(focused)?.focus();
  }
  fill();
  sheet(closeSheet => {
    close = closeSheet;
    return box;
  }, { label: t('choose_month') });
}

let isAsking = false;
/** Asks once what to do when the announcement of a month differs from what the person set. */
async function offerAnnouncement() {
  if (isAsking || !usesAnnouncements()) return;
  const announced = announcedIn(settings.country);
  const found = [...own.setIn(settings.country)].find(([m, date]) => announced.has(m) && announced.get(m).date !== date && !own.isKept(settings.country, m));
  if (!found) return;
  isAsking = true;
  const [m, date] = found;
  const usesAnnounced = await ask(text.hijriMonth(m), t('differs_message', text.countryInSentence(country()), text.full(announced.get(m).date), text.full(date)), t('use_announced'), t('keep_mine'));
  isAsking = false;
  if (usesAnnounced) own.set(settings.country, m, null); else own.keep(settings.country, m);
  refresh();
}
