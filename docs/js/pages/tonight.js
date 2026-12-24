// The crescent on one evening in one place: a summary for everybody, and every measurement for those who want it.
import { MODELS, Sky, State, outlookOf } from '../sky.js';
import { change, settings } from '../store.js';
import * as text from '../text.js';
import { chosenModel, now, otherModel, t, todayHere } from '../text.js';
import { button, fold, h, iconButton, outcomeOf, paragraphs, segments, shareReport } from '../ui.js';
import { asBlocks, assess, factCards, factsOf, howWorkedOut, whereToLook, workedOut } from '../facts.js';
import { moon, skyPicture } from '../pictures.js';
import { eveningBar, viewing } from '../viewing.js';
import { dateIn } from '../zones.js';
import { go, refresh } from '../app.js';
import { weatherCard } from '../weather.js';
import { newRecord } from './log.js';

export function tonight() {
  const { evening, place, crescent } = viewing, { headline, explanation } = assess(evening, place, crescent);
  return {
    title: t('section_tonight'), bar: eveningBar(),
    actions: iconButton('share', t('share'), () => shareReport(reportOf(evening, place, crescent))),
    content: h('div.columns', h('div',
      note(evening, place),
      segments(t('detailed_reports'), [[false, t('simple')], [true, t('detailed')]], settings.detailed, detailed => {
        change({ detailed });
        refresh();
      }),
      h('section.card.report', crescent?.isUp && skyPicture(crescent, whereToLook(crescent)),
        h('p.accent', t('evening_of_date', text.full(evening)), h('br'), text.fullName(place)), h('h2.headline', headline), paragraphs(explanation),
        crescent?.isUp && looking(crescent, place)),
      h('section.card', crescent?.isUp
        ? [chosenModel(), otherModel()].map(model => h('div.model-row', h('span', text.modelLabel(model)), outcomeOf(crescent, model)))
        : h('p', outcomeOf(crescent, MODELS[0])),
      h('p.small', t('assess_not_a_sighting')),
      h('div.buttons.two', button(t('see_the_map'), () => go('map')), button(t('section_compare'), () => go('compare')),
        evening <= todayHere() && button(t('record_sighting'), () => newRecord(evening, place)))),
      !settings.detailed && weatherCard(place, crescent)),
    settings.detailed && h('div', factCards(factsOf(evening, place, crescent), 'tonight'), weatherCard(place, crescent),
      fold(t('how_worked_out'), false, howWorkedOut().map(words => h('p', words))), h('p.small.foot', workedOut(place, place.name)))),
  };
}

/** Why this is the evening on show, if it was not chosen, and otherwise the way back to the next one to watch. */
function note(evening, place) {
  const today = dateIn(now(), place.zone), next = viewing.nextToWatch;
  if (evening === next) return evening === today ? null : h('p.note', moon(new Sky(now()).phaseAngle), h('span', t('next_to_watch', text.distanceInSentence(today, evening))));
  return h('button.note', { type: 'button', id: 'to-next-crescent', onclick: () => viewing.change(null) }, t(next < evening ? 'back_to_next_to_watch' : 'on_to_next_to_watch', text.medium(next)));
}

function looking(crescent, place) {
  const time = moment => text.time(moment, place.zone);
  return [
    h('dl.times', [['sunset', crescent.sunset], ['best_time_short', crescent.bestTime], ['moonset', crescent.moonset]].map(([name, when]) => h('div', h('dt', t(name)), h('dd', time(when))))),
    h('div.looking-bar', h('span')),
    h('p', t('look_between', time(crescent.sunset), time(crescent.moonset), text.minutes(crescent.lag)), ' ', text.clockNote(place.zone), h('br'), t('where_at_best', whereToLook(crescent))),
  ];
}

function reportOf(evening, place, crescent) {
  const { headline, explanation } = assess(evening, place, crescent);
  return {
    title: t('report_title'), subtitle: `${text.fullName(place)}\n${t('evening_of_date', text.full(evening))}`, blocks: [
      { heading: headline }, { words: explanation },
      ...crescent?.state === State.CRESCENT_UP ? MODELS.map(model => ({ outcome: text.modelLabel(model), words: text.outlook(outlookOf(crescent, model)) })) : [],
      { words: t('assess_not_a_sighting'), small: true }, ...asBlocks(factsOf(evening, place, crescent)), { heading: t('how_worked_out') },
      ...[...howWorkedOut(), workedOut(place, text.fullName(place)), text.madeBy()].map(words => ({ words, small: true })),
    ],
  };
}
