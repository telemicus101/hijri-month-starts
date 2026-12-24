// Starts the app, and shows the page that the address names, such as #tonight.
import { CalendarModel, MECCA } from './hijri.js';
import { loadCities } from './cities.js';
import { calendarBasis, isInsideClaude, isPlace, loadStarts, places, settings, starts, storageProblem, updateStarts } from './store.js';
import { t, todayHere } from './text.js';
import { h, icon, iconButton, toast } from './ui.js';
import { deviceZone } from './zones.js';
import { home } from './pages/home.js';
import { tonight } from './pages/tonight.js';
import { map } from './pages/map.js';
import { compare } from './pages/compare.js';
import { more, options, about, privacy } from './pages/more.js';
import { guide } from './pages/guide.js';
import { placesPage } from './pages/places.js';
import { newMoons, monthStarts, yearAhead, addDates, converter, setMonth } from './pages/calendar-pages.js';
import { noteMethod, ways } from './pages/ways.js';
import { log, record } from './pages/log.js';

const SECTIONS = { home: 'section_home', tonight: 'section_tonight', map: 'section_map', compare: 'section_compare', more: 'section_more' };
/** Each gives { title, actions, bar, content, kind, done }. bar goes under the title, and done is called when the page is left. */
const PAGES = {
  home, tonight, map, compare, more, 'new-moons': newMoons, 'month-starts': monthStarts, 'year-ahead': yearAhead, 'add-dates': addDates,
  converter, 'set-month': setMonth, ways, log, record, places: placesPage, options, about, privacy, guide,
};

let shown = { name: null, page: null };
const positions = new Map();
const nameInAddress = () => PAGES[location.hash.slice(1)] ? location.hash.slice(1) : 'home';

export const go = name => {
  if (nameInAddress() === name) refresh(true); else location.hash = name;
};
/** The page before this one, or More if this was opened directly. */
export function goBack() {
  if (visited > 1) history.back(); else go('more');
}
let visited = 0;

/** Draws the page again after something has changed, and keeps the place on the page and the focus. */
export function refresh(fromTop = false) {
  const focused = document.activeElement?.id, top = fromTop ? 0 : scrollY;
  draw(shown.name);
  scrollTo(0, top);
  if (focused) document.getElementById(focused)?.focus({ preventScroll: true });
}

function draw(name) {
  shown.page?.done?.();
  const page = PAGES[name]();
  shown = { name, page };
  const section = SECTIONS[name] ? name : 'more';
  document.body.className = `page-${name} ${page.kind ?? ''}`;
  document.title = name === 'home' ? 'Ahilla' : `${page.title} – Ahilla`;
  const main = document.getElementById('main');
  main.replaceChildren(...[
    page.title && h('header.top', h('div.title-row', !SECTIONS[name] && iconButton('previous', t('go_back'), goBack, { id: 'go-back' }),
      h('h1', page.title), page.actions), page.bar),
    h('div.content', page.content),
  ].filter(Boolean));
  for (const link of document.querySelectorAll('#sections a')) {
    if (link.hash === `#${section}`) link.setAttribute('aria-current', 'page'); else link.removeAttribute('aria-current');
  }
  page.shown?.();
}

function onAddress() {
  document.querySelectorAll('dialog').forEach(dialog => dialog.close());
  const name = nameInAddress();
  if (shown.name) positions.set(shown.name, scrollY);
  visited++;
  draw(name);
  // The main pages stay where they were left.
  scrollTo(0, SECTIONS[name] ? positions.get(name) ?? 0 : 0);
}

export function useTheme() {
  const root = document.documentElement;
  if (settings.theme !== 'DEVICE') root.dataset.theme = settings.theme.toLowerCase();
  else if (startTheme) root.dataset.theme = startTheme; else delete root.dataset.theme;
}
/** Claude can have its own choice of theme, which stands for that of the device. */
const startTheme = document.documentElement.dataset.theme;

let calendar = null, calendarKey = '';
/** The calendar that the person follows, around today. It is only made again when something that matters has changed. */
export function theCalendar() {
  const { country, method, region, sighting, methodModel, published, limits, reach, waits, place, commemorations, hijriFirst } = settings;
  const basis = calendarBasis(), today = todayHere();
  const key = JSON.stringify([today, country, method, region, sighting, methodModel, published, limits, reach, waits, method === 'AUTHORITY' ? 0 : place, commemorations, hijriFirst, starts.updated, [...basis.known].filter(([, s]) => !s.source)]);
  if (key !== calendarKey) {
    noteMethod();
    calendar = new CalendarModel({ today, ...basis, commemorations, hijriFirst });
    calendarKey = key;
  }
  return calendar;
}

/** A good first guess: the biggest city that keeps the same time as this device. */
async function chooseFirstPlace() {
  if (isPlace(settings.place)) {
    if (isPlace(places.defaultPlace)) settings.place = places.defaultPlace;
    return;
  }
  const makkah = { name: 'Makkah', country: 'SA', lat: MECCA.lat, lon: MECCA.lon, elev: 0, zone: 'Asia/Riyadh' };
  settings.place = await loadCities().then(cities => cities.biggestInZone(deviceZone())).catch(() => null) ?? makkah;
  places.use(settings.place);
}

async function start() {
  useTheme();
  document.getElementById('sections').append(...Object.entries(SECTIONS).map(([name, words]) =>
    h('a', { href: `#${name}` }, h('span.pill', icon(`section_${name}`)), h('span', t(words)))));
  try {
    await loadStarts();
    await chooseFirstPlace();
  } catch (problem) {
    document.getElementById('main').replaceChildren(h('p.failed', { role: 'alert' }, t('failed', problem.message)));
    return;
  }
  addEventListener('hashchange', onAddress);
  onAddress();
  if (storageProblem) toast(t(storageProblem));
  const update = async () => {
    if (await updateStarts() && !document.querySelector('dialog') && ['home', 'month-starts', 'year-ahead'].includes(shown.name)) refresh();
  };
  update();
  // Midnight moves "today" on, and coming back to an open page brings it up to date.
  let day = todayHere();
  const check = () => {
    if (day !== todayHere() && !document.querySelector('dialog') && shown.name !== 'record') {
      day = todayHere();
      refresh();
    }
  };
  setInterval(check, 60_000);
  document.addEventListener('visibilitychange', () => {
    if (document.hidden) return;
    check();
    update();
  });
  if (!isInsideClaude && 'serviceWorker' in navigator && isSecureContext) {
    navigator.serviceWorker.register('service-worker.js').catch(() => {}); // Only needed without internet.
  }
}
start();
