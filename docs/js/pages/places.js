// Finding a place by its name, on the map, by coordinates or from this device, and keeping the ones that matter.
import { isInsideClaude, placeKey, places, settings } from '../store.js';
import * as text from '../text.js';
import { countryName, fullName, t } from '../text.js';
import { askFor, button, choose, h, icon, iconButton, paragraphs, sheet, tell, waiting } from '../ui.js';
import { loadCities } from '../cities.js';
import { viewing } from '../viewing.js';
import { refresh } from '../app.js';
import { pickOnMap } from './map.js';

/** Puts up the search for a place. on: what to do with the one that was chosen. */
function finder(onChosen, below) {
  const results = h('div.results', { 'aria-live': 'polite' }), box = h('input', {
    type: 'search', id: 'find-place', placeholder: t('search_city'), 'aria-label': t('search_city'), autocomplete: 'off', spellcheck: 'false', oninput: () => search(),
  });
  let country = null, question = 0;
  async function search() {
    const wanted = ++question, query = box.value;
    box.placeholder = country ? t('search_in', countryName(country)) : t('search_city');
    if (!query.trim() && !country) return results.replaceChildren(...below ? [below()].flat(3).filter(Boolean) : []);
    if (!results.querySelector('.place')) results.replaceChildren(waiting(t('working_out')));
    let cities;
    try {
      cities = await loadCities();
    } catch (problem) {
      return results.replaceChildren(h('p', t('failed', problem.message)));
    }
    if (wanted !== question) return;
    const countries = country ? [] : cities.searchCountries(query), found = cities.search(query, country);
    results.replaceChildren(...[
      country && h('div.card-head', h('h2.group', t('biggest_cities', countryName(country))), iconButton('close', t('clear_search'), () => {
        country = null;
        box.value = '';
        search();
      })),
      ...countries.map(code => h('button.place', { type: 'button', onclick: () => {
        country = code;
        box.value = '';
        search();
        box.focus();
      } }, h('span.row-words', h('span.row-title', countryName(code)), h('span.row-detail', t('country_row'))), icon('next', 'end'))),
      ...found.map(place => placeRow(place, onChosen)), !countries.length && !found.length && h('p', t('nothing_found')),
    ].filter(Boolean));
  }
  search();
  return [
    h('label.search', icon('search'), box),
    h('div.buttons.three', button([icon('my_location'), t('use_location')], () => findMe(onChosen)), button([icon('pin'), t('pick_on_map_short')], () => pickOnMap(onChosen)),
      button([icon('edit_line'), t('type_coordinates')], () => typeCoordinates(onChosen))),
    results,
  ];
}
const placeRow = (place, onclick, end, label = place.name) => h('div.place-row', h('button.place', { type: 'button', onclick: () => onclick(place) },
  h('span.row-words', h('span.row-title', label), h('span.row-detail', label === place.name ? place.country ? countryName(place.country) : text.coordinates(place) : fullName(place)))), end);

/** Asks for a place in a dialog, with the ones that were used before. */
export function findPlace(onChosen) {
  let close;
  const chosen = place => {
    close();
    onChosen(place);
  };
  const known = () => [settings.place, ...places.saved.map(s => s.place), ...places.recent].filter((p, i, all) => all.findIndex(o => placeKey(o) === placeKey(p)) === i)
    .map(place => placeRow(place, chosen, null, places.labelOf(place)));
  sheet(closeSheet => {
    close = closeSheet;
    return [h('div.sheet-head', h('h2.sheet-title', t('choose_place')), iconButton('close', t('close'), close)), finder(chosen, known)];
  }, { label: t('choose_place'), kind: 'tall' });
}

function findMe(onChosen) {
  if (isInsideClaude || !navigator.geolocation) return tell(t('location_not_here'));
  const close = sheet(waiting(t('finding_location')), { label: t('finding_location') });
  navigator.geolocation.getCurrentPosition(async ({ coords }) => {
    // Rounded to about a kilometre, which is all that the predictions need.
    const point = { lat: +coords.latitude.toFixed(2), lon: +coords.longitude.toFixed(2) };
    const cities = await loadCities().catch(() => null);
    close();
    if (cities) onChosen(cities.describe(point)); else tell(t('location_not_found'));
  }, problem => {
    close();
    tell(t(problem.code === 1 ? 'location_denied' : 'location_not_found'));
  }, { timeout: 20_000, maximumAge: 600_000 });
}

const HIGHEST = 9000;
function typeCoordinates(onChosen) {
  const inFeet = settings.units.endsWith('FEET'), most = inFeet ? 29500 : HIGHEST;
  const numeric = { inputmode: 'text' };
  askFor(t('type_coordinates'), [
    { id: 'latitude', label: t('latitude'), attributes: numeric }, { id: 'longitude', label: t('longitude'), attributes: numeric },
    { id: 'elevation', label: t(inFeet ? 'elevation_feet' : 'elevation'), attributes: { inputmode: 'decimal' } },
  ], t('ok'), typed => {
    const [lat, lon, high] = typed.map(words => words === '' ? NaN : +words.replace(',', '.').replace('−', '-'));
    if (!(Math.abs(lat) <= 90)) return [0, t('latitude_wrong')];
    if (!(Math.abs(lon) <= 180)) return [1, t('longitude_wrong')];
    if (typed[2] && !(high >= 0 && high <= most)) return [2, t('elevation_wrong', most)];
    loadCities().then(cities => onChosen(cities.describe({ lat, lon, elev: typed[2] ? Math.round(high * (inFeet ? 0.3048 : 1)) : 0 })), () => tell(t('location_not_found')));
    return null;
  });
}

export function placesPage() {
  const { place } = settings, label = places.labelOf(place);
  const use = found => {
    viewing.visited = null;
    places.use(found);
    refresh(true);
  };
  const star = p => iconButton(places.find(p) ? 'star_full' : 'star', t(places.find(p) ? 'place_options' : 'save_place', places.labelOf(p)), () => {
    if (places.find(p)) return placeOptions(p);
    places.save(p);
    refresh();
  });
  const value = (name, words) => h('div', h('dt', t(name)), h('dd', words));
  const above = h('dd', '…');
  loadCities().then(cities => cities.heightAt(place)).catch(() => null).then(metres => {
    above.textContent = metres === null ? t('height_unknown') : text.height(metres);
  });
  const lists = () => [
    places.saved.length > 0 && [h('h2.group', t('saved_places')), places.saved.map(s => placeRow(s.place, use, [places.isDefault(s.place) && h('span.tag', t('default_tag')), star(s.place)], s.label))],
    places.recent.length > 0 && [h('h2.group', t('recent_places')), places.recent.map(p => placeRow(p, use, [star(p), iconButton('close', `${t('remove_recent')}: ${p.name}`, () => {
      places.forgetRecent(p);
      refresh();
    })]))],
  ];
  return {
    title: t('places'), content: [
      h('section.card', h('div.card-head', h('div', h('h2.card-title', label === place.name ? fullName(place) : t('label_and_place', label, fullName(place))), h('p.small.accent', t('used_everywhere'))), star(place)),
        h('dl.numbers', value('latitude_short', text.latitude(place)), value('longitude_short', text.longitude(place)), h('div', h('dt', t('height_above_sea')), above),
          value('height_above_horizon', text.height(place.elev ?? 0)), value('time_zone', text.clocks(place.zone)))),
      finder(use, lists), h('div.foot', paragraphs(t('about_places'))),
    ],
  };
}

function placeOptions(place) {
  const isDefault = places.isDefault(place);
  choose(places.labelOf(place), [['rename', t('rename')], ['default', t(isDefault ? 'stop_default' : 'make_default')], ['remove', t('remove_saved')]], null, what => {
    if (what === 'rename') return askFor(t('rename'), [{ id: 'name', label: t('name_for_place'), attributes: { value: places.labelOf(place), maxlength: 60 } }], t('save'), ([name]) => {
      places.rename(place, name);
      refresh();
    });
    if (what === 'default') places.makeDefault(isDefault ? null : place); else places.remove(place);
    refresh();
  });
}
