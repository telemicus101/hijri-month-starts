// The way to everything that has no section of its own, the settings, and what Ahilla is.
import { COUNTRIES } from '../hijri.js';
import { MODELS } from '../sky.js';
import { backup, change, country, forgetEverything, isInsideClaude, own, places, restore, settings, starts, storageProblem, write } from '../store.js';
import * as text from '../text.js';
import { fullName, methodLabel, t } from '../text.js';
import { ask, choose, group, h, row, saveFile, switchRow, tell } from '../ui.js';
import { dateIn, deviceZone } from '../zones.js';
import { refresh, useTheme } from '../app.js';
import { findPlace } from './places.js';
import { PAPERS } from './compare.js';
import { methodTitle } from './ways.js';

const describe = place => places.labelOf(place) === place.name ? fullName(place) : t('label_and_place', places.labelOf(place), fullName(place));
const page = (iconName, name, title, detail) => row(t(title), detail, null, { iconName, address: `#${name}` });

export const more = () => ({
  title: t('section_more'), content: h('div.columns', h('div',
    group(t('group_moon'), page('section_tonight', 'new-moons', 'new_moons'), row(t('past_sightings'), t('past_detail'), null, { iconName: 'eye', address: 'https://astronomycenter.net/icop.html?l=en' }), page('book', 'log', 'sightings_log', t('log_detail'))),
    group(t('group_calendar'), page('year', 'year-ahead', 'year_ahead', t('year_ahead_detail')), page('calendar_add', 'add-dates', 'export_title', t('export_detail')), page('layers', 'ways', 'ways_to_begin', methodTitle()),
      page('section_home', 'month-starts', 'month_starts_heading', t('month_starts_detail')), page('flag', 'set-month', 'set_month_start'), page('swap', 'converter', 'date_converter'))),
  h('div', group(t('group_app'), page('help', 'guide', 'guide', t('guide_detail')), page('pin', 'places', 'places', describe(settings.place)), page('settings', 'options', 'settings'), page('info', 'about', 'about_sources', t('about_sources_detail'))))),
});

const UNITS = { DECIMAL_METRES: 'units_decimal_metres', ARCMINUTES_METRES: 'units_arcminutes_metres', DECIMAL_FEET: 'units_decimal_feet', ARCMINUTES_FEET: 'units_arcminutes_feet' };
const THEMES = { DEVICE: 'theme_phone', LIGHT: 'theme_light', DARK: 'theme_dark' };
const CLOCKS = { false: 'clocks_of_place', true: 'clocks_of_phone' };

/** Every choice in one place. The address can't be #settings, because claude.ai uses that itself. */
export function options() {
  const set = changes => {
    change(changes);
    refresh();
  };
  const pick = (title, choices, key, detail = words => words) => row(t(title), detail(choices.find(([value]) => value === settings[key])[1]), () => choose(t(title), choices, settings[key], value => set({ [key]: value })), { id: `set-${key}` });
  const named = names => Object.entries(names).map(([value, words]) => [value, t(words)]);
  const flip = (key, title, detail) => switchRow(t(title), detail && t(detail), settings[key], isOn => set({ [key]: isOn }), `set-${key}`);
  const count = own.setIn(settings.country).size;
  const defaultPlace = places.defaultPlace ? describe(places.defaultPlace) : t('no_default_place');
  const chooseDefault = () => {
    const known = [settings.place, ...places.saved.map(s => s.place)].filter((p, i, all) => all.findIndex(o => o.name === p.name && o.lat === p.lat) === i);
    choose(t('default_place'), [[-1, t('no_default_place')], ...known.map((p, i) => [i, describe(p)])], places.defaultPlace ? known.findIndex(places.isDefault.bind(places)) : -1, index => {
      places.makeDefault(known[index] ?? null);
      refresh();
    });
  };
  return {
    title: t('settings'), content: [
      storageProblem && h('p.notice', t(storageProblem)),
      h('div.columns', h('div',
        group(t('group_location'), row(t('observing_place'), describe(settings.place), () => findPlace(found => {
          places.use(found);
          refresh();
        }), { id: 'set-place' }), row(t('default_place'), defaultPlace, chooseDefault, { id: 'set-default' }), row(t('your_saved_places'), places.saved.map(s => s.label).join(', ') || t('no_saved_places'), null, { address: '#places' }),
        pick('show_times_in', Object.entries(CLOCKS).map(([value, words]) => [value === 'true', t(words)]), 'timesByDevice')),
        group(t('group_astronomy'), pick('model_to_use', MODELS.map(m => [m.name, text.modelLabel(m)]), 'model', name => t('model_detail', name)), pick('units', named(UNITS), 'units'),
          flip('detailed', 'detailed_reports', 'detailed_reports_detail'), !isInsideClaude && switchRow(t('weather_with_reports'), t('weather_detail'), settings.weather, isOn => {
            if (!isOn) write('weather', {});
            set({ weather: isOn });
          }, 'set-weather'))),
      h('div', group(t('group_islamic_calendar'), row(t('ways_to_begin'), t('method_detail', methodLabel(settings.method)), null, { address: '#ways' }),
        // Choosing a country here means following it, whatever method was used before.
        row(t('authority'), text.countryLabel(country()), () => choose(t('choose_country'), COUNTRIES.map(c => [c.code, text.countryLabel(c)]), settings.country, code => set({ country: code, method: 'AUTHORITY' })), { id: 'set-country' }),
        row(t('set_month_start'), count ? text.plural('own_starts', count) : t('no_own_starts'), null, { address: '#set-month' }), flip('hijriFirst', 'hijri_first', 'hijri_first_detail'), flip('commemorations', 'show_commemorations')),
      group(t('group_app'), row(t('theme'), t(THEMES[settings.theme]), () => choose(t('theme'), named(THEMES), settings.theme, theme => {
        change({ theme });
        useTheme();
        refresh();
      }), { id: 'set-theme' }), row(t('data_and_privacy'), t('privacy_detail'), null, { address: '#privacy' }), row(t('about_ahilla'), null, null, { address: '#about' })))),
    ],
  };
}

export const about = () => {
  const link = (title, detail, address) => row(t(title), t(detail), null, { address }), words = (title, detail, ...values) => row(t(title), t(detail, ...values));
  return {
    title: t('about_ahilla'), content: h('div.columns', h('div',
      group(t('app_name'), words('about_what', 'about_app', text.VERSION), words('how_worked_out', 'about_report'), words('about_certainty_title', 'about_certainty'), row(t('data_and_privacy'), t('privacy_detail'), null, { address: '#privacy' })),
      group(t('scientific_references'), link('yallop', 'about_yallop', PAPERS.YALLOP), link('odeh', 'about_odeh', PAPERS.ODEH), words('reference_meeus', 'reference_meeus_detail'), words('reference_elp', 'reference_elp_detail'), words('reference_jpl', 'reference_jpl_detail'))),
    h('div', group(t('data_sources'), row(t('source_starts'), t('source_starts_detail', text.medium(dateIn(starts.updated, deviceZone()))), null, { address: '#month-starts' }), words('source_table', 'source_table_detail'),
      link('past_sightings', 'reports_outside', 'https://astronomycenter.net/icop.html?l=en'), link('source_cities', 'source_cities_detail', 'https://www.geonames.org/'), link('source_heights', 'source_heights_detail', 'https://registry.opendata.aws/terrain-tiles/'),
      link('source_map', 'source_map_detail', 'https://www.naturalearthdata.com/'), !isInsideClaude && link('source_weather', 'source_weather_detail', 'https://open-meteo.com/'), link('source_font', 'source_font_detail', 'https://github.com/aliftype/amiri')))),
  };
};

export function privacy() {
  const words = (title, detail) => row(t(title), t(detail));
  const file = h('input', { type: 'file', accept: '.json,application/json', hidden: true, onchange: async () => {
    const copy = await file.files[0]?.text();
    file.value = '';
    if (!copy || !await ask(null, t('backup_question'), t('backup_replace'))) return;
    try {
      restore(copy);
    } catch {
      return tell(t('backup_wrong'));
    }
    location.reload();
  } });
  const save = () => saveFile('ahilla-copy.json', backup(), 'application/json').catch(() => {}); // The person can say no to it.
  return {
    title: t('data_and_privacy'), content: h('div.columns', h('div',
      group(t('on_this_phone'), words('privacy_kept', 'privacy_kept_detail'), words('privacy_location', 'privacy_location_detail'), words('privacy_sharing', 'privacy_sharing_detail')),
      group(t('online'), words('source_starts', isInsideClaude ? 'privacy_starts_off' : 'privacy_starts_detail'), words('weather_with_reports', isInsideClaude ? 'privacy_weather_off' : 'privacy_weather_detail'))),
    h('div', group(t('your_choices'), row(t('backup_save'), t('backup_save_detail'), save), row(t('backup_open'), t('backup_open_detail'), () => file.click()),
      places.used.length > 0 && row(t('forget_places'), t('forget_places_detail'), async () => {
        if (!await ask(null, t('forget_places_question'), t('forget'))) return;
        places.forgetAllRecent();
        refresh();
      }), row(t('delete_all'), t('delete_all_detail'), async () => {
        if (!await ask(null, t('delete_all_question'), t('delete_all'))) return;
        forgetEverything();
        location.reload();
      })), file)),
  };
}
