// How to use the app: topics that open when tapped, some with a way to the screen that they are about.
import { t } from '../text.js';
import { h, icon, richText } from '../ui.js';

const TOPICS = [
  ['guide_start', ['guide_set_up', 'places', 'places'], ['guide_buttons'], ['guide_install']],
  ['guide_calendar', ['guide_reading'], ['guide_moving'], ['guide_labels']],
  ['guide_crescent', ['guide_tonight'], ['guide_map'], ['guide_compare'], ['guide_share']],
  ['guide_tasks', ['guide_mosque', 'set-month', 'set_month_start'], ['guide_year', 'year-ahead', 'year_ahead'], ['guide_export', 'add-dates', 'export_title'], ['guide_birthday', 'converter', 'date_converter'],
    ['guide_saving', 'places', 'places'], ['guide_recording', 'log', 'sightings_log'], ['guide_method', 'ways', 'ways_to_begin'], ['guide_bigger', 'options', 'settings']],
  ['guide_problems', ['guide_other_date', 'set-month', 'set_month_start'], ['guide_other_times', 'options', 'settings'], ['guide_no_place', 'places', 'places'], ['guide_no_weather']],
];
const opened = new Set();

export const guide = () => ({
  title: t('guide'), content: TOPICS.map(([title, ...topics]) => [h('h2.group', t(title)), h('div.rows', topics.map(([key, page, name]) => {
    const topic = h('details.topic', { open: opened.has(key) }, h('summary', h('span.row-title', t(key)), icon('down', 'turn')), h('div.topic-words', richText(t(`${key}_words`)), page && h('a.button', { href: `#${page}` }, t('guide_open', t(name)))));
    topic.addEventListener('toggle', () => topic.open ? opened.add(key) : opened.delete(key));
    return topic;
  }))]),
});
