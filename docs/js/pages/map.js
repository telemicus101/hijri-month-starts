// Where in the world the crescent can be seen on an evening, by the chosen model.
import { Crescent, MODELS } from '../sky.js';
import { datesAfter, newMoonOf, solarDate } from '../evenings.js';
import { change, loadData, placeKey, places, settings } from '../store.js';
import * as text from '../text.js';
import { chosenModel, t } from '../text.js';
import { button, h, iconButton, outcome, outcomeOf, paragraphs, segments, sheet, waiting, zoneClass, zonesOf } from '../ui.js';
import { MapView, NAMES_FROM_ZOOM } from '../map-view.js';
import { paintMap, stopPainting } from '../map-painter.js';
import { WORLD_STEP } from '../visibility-map.js';
import { loadCities } from '../cities.js';
import { eveningBar, lookAt, viewing } from '../viewing.js';
import { otherPlaces } from '../other-places.js';
import { weatherLine } from '../weather.js';
import { refresh } from '../app.js';
import { findPlace } from './places.js';

let outlines = null;
export const loadOutlines = async () => outlines ??= await loadData('world');
let chosen = null, chosenFrom = null; // the place in the panel, which can be another than the person's own
let view = null, isOpen = false, isFull = false;

export function map() {
  const { evening, place } = viewing, { zone } = place, date = solarDate(evening, place, zone), model = chosenModel();
  // Another place was chosen on another screen, so the map goes there.
  if (chosenFrom !== placeKey(place)) {
    if (view) Object.assign(view, { lat: place.lat, lon: place.lon });
    chosen = place;
    chosenFrom = placeKey(place);
  }
  const canvas = h('canvas', { tabindex: 0, id: 'map-canvas', role: 'img', 'aria-label': t('map_description', text.author(model), text.full(date)) });
  const working = h('div.map-working', { hidden: true }, waiting(t('map_working')));
  const panel = h('section.map-panel');
  let world, isGone = false;
  const choose = async (found, isLookedUp) => {
    chosen = found;
    showPanel();
    world.marker = found;
    if (isLookedUp) world.lookAt(found); else world.draw();
  };
  const zoomButtons = [
    iconButton('zoom_in', t('zoom_in'), () => world.zoomBy(2), { id: 'zoom-in' }), iconButton('zoom_out', t('zoom_out'), () => world.zoomBy(0.5), { id: 'zoom-out' }),
  ];
  async function sharpen() {
    view = world.view;
    zoomButtons[0].disabled = !world.canZoomIn;
    zoomButtons[1].disabled = !world.canZoomOut;
    if (world.zoom >= NAMES_FROM_ZOOM) loadCities().then(cities => {
      if (isGone) return;
      world.cities = cities.inArea(world.area);
      world.draw();
    }).catch(() => {}); // The map is still useful without names.
    const step = world.worthwhileStep;
    if (step >= WORLD_STEP || !world.world) return;
    const closeUp = await paintMap(date, settings.model, world.area, step).catch(() => null);
    if (closeUp && !isGone) world.showCloseUp(closeUp);
  }
  async function paintWorld() {
    working.hidden = false;
    try {
      const painted = await paintMap(date, settings.model);
      if (!painted || isGone) return;
      world.showWorld(painted);
      working.hidden = true;
      sharpen();
    } catch {
      working.replaceChildren(waiting(t('map_failed')));
    }
  }
  function showPanel() {
    const crescent = Crescent.on(date, chosen), isUp = !!crescent?.isUp;
    const isOwn = placeKey(chosen) === placeKey(settings.place);
    const value = (label, words) => h('div', h('dt', t(label)), h('dd', words));
    panel.replaceChildren(...[
      h('div.card-head', h('h2.card-title', text.fullName(chosen)), iconButton(isOpen ? 'down' : 'up', t(isOpen ? 'panel_close' : 'panel_open'), () => {
        isOpen = !isOpen;
        showPanel();
      }, { id: 'panel-more', 'aria-expanded': String(isOpen) })),
      h('p.small.accent', t('evening_by_model', text.medium(viewing.evening), text.author(model))), h('p', outcomeOf(crescent, model)),
      isUp && !isOpen && h('p.small', t('evening_measurements', text.degrees(crescent.altitude), text.minutes(crescent.lag), text.score(model, model.score(crescent)))),
      h('div.panel-more', { hidden: !isOpen },
        isUp && h('dl.numbers', value(`score_name_${model.name.toLowerCase()}`, text.number(model.score(crescent), model.digits)), value('moon_altitude_short', text.degrees(crescent.altitude)),
          value('lag', text.minutes(crescent.lag)), value('moon_age_short', text.hoursAndMinutes(crescent.age)), value('elongation', text.degrees(crescent.elongation)), value('best_time_short', text.time(crescent.bestTime, chosen.zone))),
        h('p.small', [text.latitude(chosen), text.longitude(chosen), text.clocks(chosen.zone)].join(' · ')), h('p.small', t('assess_not_a_sighting')),
        weatherLine(chosen, crescent), otherPlaces(date, model, found => choose(found, true), showPanel)),
      h('div.buttons.two', button(t('full_report'), () => lookAt('tonight', viewing.evening, chosen), 'main'), button(t('section_compare'), () => lookAt('compare', viewing.evening, chosen)),
        !isOwn && button(t('use_place'), () => {
          viewing.visited = null;
          places.use(chosen);
          chosenFrom = placeKey(chosen);
          refresh();
        })),
    ].filter(Boolean));
    panel.classList.toggle('open', isOpen);
  }
  const fill = () => {
    isFull = !isFull;
    refresh();
  };
  const frame = h('div.map-frame', canvas, h('div.map-models', segments(t('option_model'), MODELS.map(m => [m.name, text.author(m)]), settings.model, name => {
    change({ model: name });
    refresh();
  })), h('div.map-buttons', iconButton(isFull ? 'leave_full_screen' : 'full_screen', t(isFull ? 'map_leave_full_screen' : 'map_full_screen'), fill, { id: 'map-fill' }), zoomButtons,
    iconButton('my_location', t('map_own_place'), () => choose(settings.place, true), { id: 'map-own' })),
  h('button.map-legend', { type: 'button', id: 'map-legend', onclick: () => legend(model) }, h('span.swatches', model.zones.map(zone => h(`span.${zoneClass(zone)}`))), t('map_legend_short')), working);
  return {
    title: t('world_map'), kind: isFull ? 'map-is-full' : '', bar: [eveningBar(), dateStrip(evening, zone)],
    actions: iconButton('search', t('find_city'), () => findPlace(found => choose(found, true)), { id: 'map-search' }),
    content: [frame, panel],
    shown() {
      world = new MapView(canvas, {
        tap: async (point, reach) => {
          const cities = await loadCities().catch(() => null);
          if (!cities || isGone) return;
          choose(cities.biggestNear(point, reach) ?? cities.describe(point), false);
        },
        name: found => choose(found, false), moved: sharpen,
      }, view);
      // Where buttons lie over the map, so that no name or letter goes under them.
      const box = canvas.getBoundingClientRect();
      world.covered = [...frame.querySelectorAll('.map-models, .map-buttons, .map-legend')].map(part => {
        const { left, right, top, bottom } = part.getBoundingClientRect();
        return { left: left - box.left, right: right - box.left, top: top - box.top, bottom: bottom - box.top };
      });
      Object.assign(world, { marker: chosen, home: settings.place });
      showPanel();
      loadOutlines().then(found => !isGone && world.setOutlines(found)).catch(() => {});
      paintWorld();
    },
    done() {
      isGone = true;
      stopPainting();
      world.destroy();
    },
  };
}

/** The evenings of one new moon on a line. */
const dateStrip = (evening, zone) => h('div.date-strip', { role: 'group', 'aria-label': t('other_evenings') }, datesAfter(newMoonOf(evening, zone), zone).map(date =>
  h('button', { type: 'button', id: `strip-${date}`, 'aria-pressed': String(date === evening), 'aria-label': text.full(date), onclick: () => viewing.change(date) }, h('span.dot'), text.weekdayAndDay(date))));

const legend = model => sheet(close => [
  h('div.sheet-head', h('h2.sheet-title', t('map_legend')), iconButton('close', t('close'), close)),
  h('div.zones', zonesOf(model).map(outcome)), paragraphs(t('about_map')),
], { label: t('map_legend') });

/** Asks for a spot on the map. */
export function pickOnMap(onChosen) {
  let world, found = settings.place;
  const canvas = h('canvas', { tabindex: 0, 'aria-label': t('pick_map_description') }), name = h('p', h('strong', text.fullName(found)));
  const choose = place => {
    found = world.marker = place;
    name.replaceChildren(h('strong', text.fullName(place)));
    world.draw();
  };
  const moved = () => loadCities().then(cities => {
    world.cities = cities.inArea(world.area);
    world.draw();
  }).catch(() => {});
  sheet(close => [
    h('div.sheet-head', h('h2.sheet-title', t('pick_on_map')), iconButton('close', t('close'), close)), h('p.small', t('pick_hint')),
    h('div.pick-map', canvas, h('div.map-buttons', iconButton('zoom_in', t('zoom_in'), () => world.zoomBy(2)), iconButton('zoom_out', t('zoom_out'), () => world.zoomBy(0.5)))), name,
    h('div.buttons', button(t('use_this_place'), () => {
      close();
      onChosen(found);
    }, 'main'), button(t('cancel'), close)),
  ], { label: t('pick_on_map'), kind: 'wide', onClose: () => world.destroy() });
  world = new MapView(canvas, { tap: (point, reach) => loadCities().then(cities => choose(cities.biggestNear(point, reach) ?? cities.describe(point))), name: choose, moved });
  world.marker = found;
  loadOutlines().then(lines => world.setOutlines(lines)).catch(() => {});
}
