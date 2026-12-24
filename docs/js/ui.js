// The pieces that every screen is built from. Text always goes in as text, never as HTML, unless it is one of our own strings.
import icons from './icons.js';
import { Certainty } from './hijri.js';
import { t } from './text.js';
import { MODELS, OUTLOOKS, dividesModels, outlookOf } from './sky.js';
import * as text from './text.js';
import { isInsideClaude } from './store.js';

/** Makes an element: h('button.main', { onclick }, 'Save'). null and false children are left out. */
export function h(name, ...rest) {
  const [tag, ...classes] = name.split('.');
  const element = document.createElement(tag || 'div');
  if (classes.length) element.className = classes.join(' ');
  const isAttributes = rest[0] && typeof rest[0] === 'object' && !(rest[0] instanceof Node) && !Array.isArray(rest[0]);
  for (const [key, value] of Object.entries(isAttributes ? rest.shift() : {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key.startsWith('on')) element.addEventListener(key.slice(2), value);
    else if (key === 'style') element.style.cssText = value;
    else if (['value', 'checked', 'disabled', 'selected'].includes(key)) element[key] = value;
    else element.setAttribute(key, value === true ? '' : value);
  }
  element.append(...rest.flat(3).filter(child => child !== null && child !== undefined && child !== false));
  return element;
}

export function svg(markup, attributes) {
  const holder = document.createElement('template');
  holder.innerHTML = `<svg ${attributes}>${markup}</svg>`;
  return holder.content.firstElementChild;
}
export const icon = (name, more = '') => svg(icons[name], `class="icon ${more}" viewBox="0 0 24 24" aria-hidden="true"`);

/** One of our own strings with <b> in it, as paragraphs with line breaks. */
export const richText = words => words.split('\n\n').map(paragraph => {
  const p = h('p');
  p.innerHTML = paragraph.replaceAll('\n', '<br>');
  return p;
});
export const paragraphs = (words, kind = 'p') => words.split('\n\n').map(p => h(kind, p.split('\n').flatMap((line, i) => i ? [h('br'), line] : [line])));

export const iconButton = (name, label, onclick, more = {}) => h('button.icon-button', { type: 'button', 'aria-label': label, title: label, onclick, ...more }, icon(name));
export const button = (words, onclick, kind = '', more = {}) => h(`button.button${kind && `.${kind}`}`, { type: 'button', onclick, ...more }, words);
export const outside = (words, address) => h('a.outside', { href: address, target: '_blank', rel: 'noopener noreferrer' }, words, icon('open_outside'));

export const card = (...children) => h('section.card', ...children);
export const cardTitle = words => h('h2.card-title', words);
/** A card that opens and closes. */
export function fold(title, isOpen, content, onToggle) {
  const details = h('details.card.fold', { open: isOpen }, h('summary', h('h2.card-title', title), icon('down', 'turn')), content);
  if (onToggle) details.addEventListener('toggle', () => onToggle(details.open));
  return details;
}

/** Two or more choices beside each other, of which one is taken. choices: [value, words]. */
export function segments(label, choices, current, onchange) {
  return h('div.segments', { role: 'group', 'aria-label': label }, choices.map(([value, words]) =>
    h('button', { type: 'button', id: `choice-${label}-${value}`.replace(/\W+/g, '-'), 'aria-pressed': String(value === current), onclick: () => onchange(value) }, words)));
}

// ---- Rows, for lists of things to open and choose ----

export const group = (title, ...rows) => [title && h('h2.group', title), h('div.rows', ...rows)];
export function row(title, detail, action, { iconName, address, id } = {}) {
  const inside = [iconName && icon(iconName), h('span.row-words', h('span.row-title', title), detail && h('span.row-detail', detail))];
  if (address) {
    return h('a.row', address.startsWith('#') ? { href: address, id } : { href: address, target: '_blank', rel: 'noopener noreferrer', id },
      inside, icon(address.startsWith('#') ? 'next' : 'open_outside', 'end'));
  }
  if (action) return h('button.row', { type: 'button', onclick: action, id }, inside, icon('next', 'end'));
  return h('div.row', { id }, inside);
}
export function switchRow(title, detail, isOn, onchange, id) {
  return h('label.row', { id: `${id}-row` }, h('span.row-words', h('span.row-title', title), detail && h('span.row-detail', detail)),
    h('input.switch', { type: 'checkbox', role: 'switch', id, checked: isOn, onchange: event => onchange(event.target.checked) }));
}
/** A line with a name and the value that was chosen, which can be changed. */
export const option = (label, value, action, id) =>
  h('button.option', { type: 'button', onclick: action, id }, h('span.option-label', label), h('span.option-value', value), icon('edit_line', 'end'));

// ---- Marks ----

/** Marks a date as confirmed, printed or predicted. What comes from a calculation never looks like something confirmed. */
export function certaintyChip(certainty) {
  const isWorkedOut = certainty === Certainty.PREDICTED || certainty === Certainty.CALCULATED;
  return h(`span.certainty${isWorkedOut ? '.worked-out' : ''}`, certainty === Certainty.CONFIRMED && icon('check'), t(certainty));
}

const ZONE_COLOURS = ['easy', 'perhaps', 'optical-first', 'optical-only', 'not-visible'];
export const zoneClass = found => found.letter
  ? found.key === 'yallop_f' ? 'zone-below-limit' : `zone-${ZONE_COLOURS[found.aid]}`
  : { state_no_sunset: 'zone-no-sunset', state_before_new_moon: 'zone-before', state_moon_sets_first: 'zone-sets-first', state_not_new: 'zone-not-new' }[found.key];
/** A zone as its letter and words, or why there is none, on a colour that never stands alone. */
export const outcome = found => h(`span.outcome.${zoneClass(found)}`, text.outlook(found));
export const outcomeOf = (crescent, model) => outcome(outlookOf(crescent, model));
export const letter = (crescent, model) => {
  const found = outlookOf(crescent, model);
  return h(`span.outcome.letter.${zoneClass(found)}`, { role: 'img', 'aria-label': `${text.author(model)} ${text.outlook(found)}` }, found.letter ?? '–');
};
export const zonesOf = model => [...model.zones, OUTLOOKS[3], OUTLOOKS[2], OUTLOOKS[1], OUTLOOKS[0]];
/** Why there is no zone, or that the models disagree. */
export function noteOn(crescent) {
  const found = outlookOf(crescent, MODELS[0]);
  return !found.letter ? t(found.key) : dividesModels(crescent) ? t('they_disagree') : null;
}
/** A row with a name and what each model says in a letter. */
export function outcomesRow(name, crescent, { onclick, isCurrent, end, id } = {}) {
  const note = noteOn(crescent);
  return h('div.outcomes', { 'aria-current': isCurrent ? 'true' : null },
    h('button.outcomes-name', { type: 'button', onclick, id }, name, note && h('span.note-small', note)), MODELS.map(model => letter(crescent, model)), end);
}

export const waiting = words => h('p.waiting', { role: 'status' }, words);

// ---- Dialogs ----

/** Shows content from the bottom on a phone and in the middle on a computer. Gives a function that closes it. */
export function sheet(content, { label, kind = '', onClose } = {}) {
  const dialog = h(`dialog.sheet${kind && `.${kind}`}`, { 'aria-label': label });
  const close = () => dialog.close();
  dialog.append(h('div.sheet-inside', h('span.handle'), typeof content === 'function' ? content(close) : content));
  dialog.addEventListener('click', event => event.target === dialog && close());
  dialog.addEventListener('close', () => {
    dialog.remove();
    onClose?.();
  });
  document.body.append(dialog);
  dialog.showModal();
  return close;
}

/** Asks a question. Gives true for yes, and false for no or for closing it. */
export function ask(title, words, yes, no = t('cancel')) {
  return new Promise(resolve => {
    let answer = false;
    sheet(close => [
      title && h('h2.sheet-title', title), words && paragraphs(words),
      h('div.buttons', button(yes, () => {
        answer = true;
        close();
      }, 'main'), no && button(no, close)),
    ], { label: title ?? words, onClose: () => resolve(answer) });
  });
}
export const tell = words => ask(null, words, t('ok'), null);

/** Asks for one of [value, words]. */
export function choose(title, choices, current, onChosen) {
  sheet(close => [
    h('h2.sheet-title', title),
    h('div.choices', { role: 'radiogroup', 'aria-label': title }, choices.map(([value, words]) => h('button.choice', {
      type: 'button', role: 'radio', 'aria-checked': String(value === current), autofocus: value === current, onclick: () => {
        close();
        onChosen(value);
      },
    }, h('span.dot'), words))),
    h('div.buttons', button(t('cancel'), close)),
  ], { label: title });
}

/** Asks for what is typed into fields. check gives a message for the first field that is wrong, as [index, words], or null. */
export function askFor(title, fields, yes, check, more = []) {
  const inputs = fields.map(field => h('input', { id: `field-${field.id}`, autocomplete: 'off', ...field.attributes }));
  const problem = h('p.problem', { role: 'alert' });
  sheet(close => h('form', {
    novalidate: true, onsubmit: event => {
      event.preventDefault();
      const wrong = check(inputs.map(input => input.value.trim()), close);
      if (!wrong) return close();
      problem.textContent = wrong[1];
      inputs.forEach((input, index) => input.setAttribute('aria-invalid', String(index === wrong[0])));
      inputs[wrong[0]]?.focus();
    },
  }, h('h2.sheet-title', title), fields.map((field, index) => h('label.field', field.label && h('span', field.label), inputs[index])), problem,
  h('div.buttons', h('button.button.main', yes), more.map(([words, action]) => button(words, () => {
    close();
    action();
  })), button(t('cancel'), close))), { label: title });
  inputs[0].select?.();
}

let toastTimer;
/** Says something for a few seconds. */
export function toast(words) {
  const place = document.getElementById('toast');
  place.textContent = words;
  place.classList.add('shown');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => place.classList.remove('shown'), 4500);
}

// ---- Files, copying and printing ----

export async function saveFile(name, content, type) {
  if (isInsideClaude) {
    const downloads = await window.claude.use('downloads');
    if (!downloads) throw new Error('No downloads here');
    await downloads.save({ filename: name, data: new Blob([content], { type }) });
    return;
  }
  const address = URL.createObjectURL(new Blob([content], { type }));
  h('a', { href: address, download: name }).click();
  setTimeout(() => URL.revokeObjectURL(address), 10_000);
}

/**
 * Offers a report to copy, share or print. It is { title, subtitle, blocks }, and a block is
 * { heading, columns }, { row, values }, { outcome, words, colour } or { words, small }.
 */
export function shareReport(paper) {
  const words = asText(paper);
  const area = h('textarea.share-text', { readonly: true, rows: 8, 'aria-label': paper.title }, words);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(words);
      toast(t('copied'));
    } catch {
      area.select();
      toast(t('copy_failed'));
    }
  };
  sheet(close => [
    h('h2.sheet-title', paper.title), area,
    h('div.buttons', button(t('copy_text'), copy, 'main'),
      !isInsideClaude && navigator.share && button(t('share_app'), () => navigator.share({ title: paper.title, text: words }).catch(() => {})),
      !isInsideClaude && button(t('print'), () => {
        close();
        print(paper);
      }), button(t('close'), close)),
  ], { label: paper.title });
}
function asText({ title, subtitle, blocks }) {
  const lines = blocks.map(block => {
    if (block.heading) return `\n${block.heading.toUpperCase()}${block.columns?.length ? ` (${block.columns.join(' / ')})` : ''}`;
    if (block.row) return `${block.row}: ${block.values.join(' / ').replaceAll('\n', ', ')}`;
    return block.outcome ? `${block.outcome}: ${block.words}` : `\n${block.words}`;
  });
  return `${title}\n${subtitle}\n${lines.join('\n')}`.replace(/\n{3,}/g, '\n\n');
}
function print({ title, subtitle, blocks }) {
  document.getElementById('paper')?.remove();
  document.body.append(h('div', { id: 'paper' }, h('h1', title), paragraphs(subtitle), blocks.map(block => {
    if (block.heading) return h('h2', block.heading, block.columns?.length ? h('span', block.columns.join(' / ')) : null);
    if (block.row) return h('div.paper-row', h('span', block.row), h('b', block.values.join(' / ')));
    if (block.outcome) return h('div.paper-row', h('span', block.outcome), h('b', block.words));
    return h(block.small ? 'p.small' : 'p', block.words);
  })));
  window.print();
}

