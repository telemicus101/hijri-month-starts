// The same evening in the places that the person compares, on Map and Compare.
import { Crescent } from './sky.js';
import { places } from './store.js';
import { t } from './text.js';
import { button, h, iconButton, outcomeOf, outcomesRow } from './ui.js';
import { findPlace } from './pages/places.js';

/** date is as the Sun counts dates, so that it is the same evening everywhere. With a model only its words are shown. */
export function otherPlaces(date, model, onChosen, onChange) {
  const remove = place => iconButton('close', t('stop_comparing', places.labelOf(place)), () => {
    places.stopComparing(place);
    onChange();
  });
  return [
    h('div.card-head', h('h2.card-title', t('same_evening_elsewhere')), button(t('add_city'), () => findPlace(place => {
      places.compare(place);
      onChange();
    }), 'plain')),
    places.compared.length === 0 && h('p.small', t('add_city_hint')),
    places.compared.map(place => {
      const crescent = Crescent.on(date, place), name = places.labelOf(place), onclick = () => onChosen(place);
      return model ? h('div.outcomes', h('button.outcomes-name', { type: 'button', onclick }, name), outcomeOf(crescent, model), remove(place))
        : outcomesRow(name, crescent, { onclick, end: remove(place) });
    }),
  ];
}
