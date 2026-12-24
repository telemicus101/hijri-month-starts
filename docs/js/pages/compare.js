// What Yallop and Odeh say about the same evening next to each other, from what, and on other evenings and in other places.
import { Crescent, DAY, MODELS, dividesModels, newMoonBefore, nextPhase, outlookOf } from '../sky.js';
import { crescentOn, datesAfter, firstToWatch, newMoonOf, solarDate } from '../evenings.js';
import { change, places, settings } from '../store.js';
import * as text from '../text.js';
import { t } from '../text.js';
import { button, cardTitle, h, iconButton, outcome, outcomeOf, outcomesRow, outside, paragraphs, segments, shareReport, zoneClass } from '../ui.js';
import { asBlocks, assess, comparisonOf, factCards, workedOut } from '../facts.js';
import { eveningBar, viewing } from '../viewing.js';
import { otherPlaces } from '../other-places.js';
import { refresh } from '../app.js';

export const PAPERS = { YALLOP: 'https://astronomycenter.net/pdf/yallop_1997.pdf', ODEH: 'https://astronomycenter.net/pdf/2006_cri.pdf' };

export function compare() {
  const { evening, place, crescent } = viewing, { zone } = place, newMoon = newMoonOf(evening, zone);
  const stepNewMoon = back => () => {
    const other = back ? newMoonBefore(newMoon - 7 * DAY) : nextPhase(newMoon + 7 * DAY, 0);
    viewing.change(firstToWatch(other, place, zone));
  };
  return {
    title: t('compare_models'), bar: eveningBar(),
    actions: iconButton('share', t('share'), () => shareReport(paperOf(evening, place, crescent, newMoon))),
    content: h('div.columns', h('div',
      h('p.accent', text.fullName(place), h('br'), t('evening_of_date', text.full(evening))),
      crescent?.isUp ? h('div.model-cards', MODELS.map(model => modelCard(model, crescent))) : h('p', outcomeOf(crescent, MODELS[0])),
      h('section.card', cardTitle(t('what_this_means')), paragraphs(meaning(evening, place, crescent)), h('p.small.accent', t('assess_not_a_sighting'))),
      factCards(comparisonOf(place, crescent), 'compare')),
    h('div',
      h('section.card', cardTitle(t('other_evenings')), h('p.accent', t('new_moon_on', text.dateAndTime(newMoon, zone))), columnNames(),
        datesAfter(newMoon, zone).map(date => outcomesRow(text.medium(date), crescentOn(date, place, zone), { id: `evening-${date}`, isCurrent: date === evening, onclick: () => viewing.change(date) })),
        h('p.small.accent', t('tap_an_evening')),
        h('div.buttons.two', button(t('previous_new_moon'), stepNewMoon(true), '', { id: 'new-moon-before' }), button(t('next_new_moon_button'), stepNewMoon(false), '', { id: 'new-moon-after' }))),
      h('section.card', otherPlaces(solarDate(evening, place, zone), null, found => {
        viewing.visited = found;
        refresh(true);
      }, refresh)),
      h('section.card', cardTitle(t('model_to_use')), h('p.small', t('about_summary_model')), segments(t('model_to_use'), MODELS.map(m => [m.name, text.author(m)]), settings.model, model => {
        change({ model });
        refresh();
      })),
      MODELS.map(model => h('section.card', cardTitle(t(`${model.name.toLowerCase()}_zones`)), h('div.zones', model.zones.map(outcome)), h('p.small', t(`about_${model.name.toLowerCase()}`)), outside(t('read_paper'), PAPERS[model.name]))),
      h('p.small.foot', t('about_comparison')))),
  };
}
const columnNames = () => h('div.outcomes.columns-head', h('span.outcomes-name'), MODELS.map(model => h('span.letter', text.author(model))));

function modelCard(model, crescent) {
  const zone = model.zoneOf(crescent);
  return h('section.model-card', h('div', h('h2.card-title', text.modelLabel(model)), h('p.small.accent', t(`score_label_${model.name.toLowerCase()}`)), h('p.big-number', text.number(model.score(crescent), model.digits))),
    h(`div.model-zone.${zoneClass(zone)}`, h('strong', t('zone_letter', zone.letter)), h('span', t(zone.key))));
}
function meaning(evening, place, crescent) {
  if (!crescent?.isUp) return assess(evening, place, crescent).explanation;
  return `${t(dividesModels(crescent) ? 'assess_disagree' : 'compare_agree')}\n\n${t('compare_letters', ...MODELS.map(model => model.zoneOf(crescent).letter))}`;
}

function paperOf(evening, place, crescent, newMoon) {
  const columns = MODELS.map(text.author), row = (name, c) => {
    const found = MODELS.map(model => outlookOf(c, model));
    return { row: name, values: found[0].letter ? found.map(f => f.letter) : [text.outlook(found[0])] };
  };
  const others = places.compared.map(p => row(places.labelOf(p), Crescent.on(solarDate(evening, place, place.zone), p)));
  return {
    title: t('comparison_title'), subtitle: `${text.fullName(place)}\n${t('evening_of_date', text.full(evening))}`, blocks: [
      ...crescent?.isUp ? MODELS.map(model => ({ outcome: text.modelLabel(model), words: `${text.outlook(outlookOf(crescent, model))} (${text.score(model, model.score(crescent))})` })) : [],
      { heading: t('what_this_means') }, ...meaning(evening, place, crescent).split('\n\n').map(words => ({ words })), { words: t('assess_not_a_sighting'), small: true },
      ...asBlocks(comparisonOf(place, crescent)), { heading: t('other_evenings'), columns },
      ...datesAfter(newMoon, place.zone).map(date => row(text.medium(date), crescentOn(date, place, place.zone))),
      ...others.length ? [{ heading: t('same_evening_elsewhere'), columns }, ...others] : [], { heading: t('comparison_references') },
      ...[t('about_yallop'), t('about_odeh'), t('about_comparison'), workedOut(place, text.fullName(place)), text.madeBy()].map(words => ({ words, small: true })),
    ],
  };
}
