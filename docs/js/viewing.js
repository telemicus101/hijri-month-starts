// Which evening the Moon's pages look at, and from where. They share one, so that the report, the map and the
// comparison are always about the same evening.
import { crescentOn, nextToWatch } from './evenings.js';
import { toDays } from './hijri.js';
import { places, settings } from './store.js';
import { full, fullName, medium, now, t } from './text.js';
import { button, h, icon, iconButton, sheet } from './ui.js';
import { go, refresh } from './app.js';
import { findPlace } from './pages/places.js';

/** What the engine was made for. */
export const FIRST_EVENING = toDays(1800, 1, 1);
export const LAST_EVENING = toDays(2199, 12, 31);

export const viewing = {
  /** A place that is only looked at, instead of the person's own. */
  visited: null,
  /** The evening that was chosen, or null for the next one that is worth watching. */
  chosen: null,
  get place() { return this.visited ?? settings.place; },
  get nextToWatch() { return nextToWatch(now(), this.place, this.place.zone); },
  get evening() { return this.chosen ?? this.nextToWatch; },
  get crescent() { return crescentOn(this.evening, this.place, this.place.zone); },
  change(evening) {
    this.chosen = evening === null ? null : Math.min(Math.max(evening, FIRST_EVENING), LAST_EVENING);
    refresh();
  },
};

/** Opens the report, the map or the comparison about an evening in a place. */
export function lookAt(page, evening, place) {
  viewing.chosen = evening;
  viewing.visited = places.labelOf(place) === places.labelOf(settings.place) && place.lat === settings.place.lat ? null : place;
  go(page);
}

/** Asks for a date from first to last. more is a list of [words, action] for other buttons. */
export function askDate(title, date, first, last, onChosen, more = []) {
  const iso = day => new Date(day * 86400000).toISOString().slice(0, 10);
  const input = h('input', { type: 'date', id: 'field-date', value: iso(date), min: iso(first), max: iso(last), required: true });
  sheet(close => h('form', {
    onsubmit: event => {
      event.preventDefault();
      close();
      onChosen(toDays(...input.value.split('-').map(Number)));
    },
  }, h('h2.sheet-title', title), h('label.field', input),
  h('div.buttons', h('button.button.main', t('ok')), more.map(([words, action]) => button(words, () => {
    close();
    action();
  })), button(t('cancel'), close))), { label: title });
}

/** The place and the evening at the top, where they can be changed. */
export function eveningBar() {
  const { place, evening } = viewing;
  const step = days => () => viewing.change(evening + days);
  return h('div.chips',
    h('button.chip', { type: 'button', id: 'place-chip', 'aria-label': t('place_and_change', fullName(place)), onclick: () => findPlace(found => {
      viewing.visited = null;
      places.use(found);
    }) }, icon('pin'), h('span', places.labelOf(place))),
    h('div.chip.stepper',
      iconButton('previous', t('previous_day'), step(-1), { id: 'day-before', disabled: evening <= FIRST_EVENING }),
      h('button.date', { type: 'button', id: 'evening-chip', 'aria-label': t('date_and_change', full(evening)), onclick: () =>
        askDate(t('evening'), evening, FIRST_EVENING, LAST_EVENING, date => viewing.change(date), [[t('next_crescent'), () => viewing.change(null)]]) }, medium(evening)),
      iconButton('next', t('next_day'), step(1), { id: 'day-after', disabled: evening >= LAST_EVENING })));
}
