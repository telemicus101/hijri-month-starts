// The weather at the best time to look, from Open-Meteo, but only once the person has turned that on.
import { change, isInsideClaude, read, settings, write } from './store.js';
import * as text from './text.js';
import { now, t } from './text.js';
import { button, cardTitle, h, outside, waiting } from './ui.js';
import { factRow } from './facts.js';
import { isoDate } from './hijri.js';
import { refresh } from './app.js';

const DAYS_AHEAD = 15, DAYS_BACK = 92, MOST_ANSWERS = 30;
const SKY = 'cloud_cover,cloud_cover_low,cloud_cover_mid,cloud_cover_high,visibility,relative_humidity_2m';
const AIR = 'dust,aerosol_optical_depth';
/** Only to a hundredth of a degree, which is about a kilometre. */
const rounded = p => [p.lat.toFixed(2), (((p.lon + 180) % 360 + 360) % 360 - 180).toFixed(2)];

async function get(service, values, p, hour) {
  const [lat, lon] = rounded(p), day = isoDate(Math.floor(hour / 86400));
  const answer = await fetch(`https://${service}?latitude=${lat}&longitude=${lon}&hourly=${values}&start_date=${day}&end_date=${day}&timezone=GMT&timeformat=unixtime`, { credentials: 'omit', referrerPolicy: 'no-referrer' });
  const found = await answer.json();
  if (!answer.ok) throw Object.assign(new Error(found.reason ?? ''), { status: answer.status });
  const index = found.hourly.time.indexOf(hour);
  return Object.fromEntries(values.split(',').map(name => [name, found.hourly[name]?.[index] ?? null]));
}
/** Gives { weather } or { problem } in words. */
async function weatherAt(p, moment) {
  const hour = Math.round(moment / 3600) * 3600, key = `${rounded(p)} ${hour}`, answers = read('weather', {});
  const known = answers[key], today = Math.floor(now() / 86400), day = Math.floor(hour / 86400);
  // Forecasts change a few times a day. What is over stays as it is.
  if (known && (known.fetched > hour + 86400 || now() - known.fetched < 3600)) return { weather: known };
  if (day > today + DAYS_AHEAD) return { problem: t('weather_too_far', text.medium(day - DAYS_AHEAD + 1)) };
  if (day < today - DAYS_BACK) return { problem: t('weather_too_old') };
  try {
    const [sky, air] = await Promise.all([get('api.open-meteo.com/v1/forecast', SKY, p, hour), get('air-quality-api.open-meteo.com/v1/air-quality', AIR, p, hour).catch(() => ({}))]);
    if (sky.cloud_cover === null) return { problem: t('weather_too_far', text.medium(today + 1)) };
    const weather = { hour, fetched: Math.floor(now()), ...sky, ...air };
    delete answers[key];
    write('weather', Object.fromEntries([...Object.entries(answers), [key, weather]].slice(-MOST_ANSWERS)));
    return { weather };
  } catch (error) {
    if (known) return { weather: known };
    if (error.message.includes('allowed range')) return { problem: day > today ? t('weather_too_far', text.medium(today + 1)) : t('weather_too_old') };
    if (error.status === 429 || /limit/i.test(error.message)) return { problem: t('weather_limit') };
    return { problem: t(error.status || error instanceof SyntaxError ? 'weather_not_understood' : 'weather_not_reached') };
  }
}
/** Meteorologists count the eighths of the sky that are covered. These are their words for them, in percent. */
const cloudWords = cloud => t(cloud <= 25 ? 'clouds_few' : cloud <= 50 ? 'clouds_scattered' : cloud < 88 ? 'clouds_broken' : 'clouds_overcast');
const timeFor = crescent => crescent.isUp ? crescent.bestTime : crescent.sunset;

export function weatherCard(place, crescent) {
  const box = h('section.card', cardTitle(t('weather')));
  if (isInsideClaude) {
    box.append(h('p', t('weather_not_here')));
    return box;
  }
  const isOn = settings.weather, content = h('div');
  const turn = button(t(isOn ? 'weather_turn_off' : 'weather_turn_on'), () => {
    change({ weather: !isOn });
    if (isOn) write('weather', {});
    refresh();
  }, '', { id: 'weather-switch' });
  box.append(content, isOn ? h('p.small', outside(t('weather_credit'), 'https://open-meteo.com/')) : '', h('div.buttons', turn));
  if (!isOn || !crescent) {
    content.append(h('p', t(isOn ? 'weather_no_sunset' : 'weather_off')));
    return box;
  }
  content.append(waiting(t('weather_asking')));
  weatherAt(place, timeFor(crescent)).then(({ weather, problem }) => content.replaceChildren(...problem ? [h('p', problem)] : values(weather, place.zone)));
  return box;
}
function values(weather, zone) {
  const percent = value => value === null || value === undefined ? t('unknown') : text.percent(value / 100), words = cloudWords(weather.cloud_cover);
  const fact = (label, value, about) => factRow({ label: t(label), values: [value ?? t('unavailable')], about });
  const known = (value, show) => value === null || value === undefined ? null : show(value);
  return [
    h('p', h('strong', t(weather.hour > weather.fetched ? 'weather_expected' : 'weather_was', words, text.time(weather.hour, zone)))),
    h('p.small', t('weather_is_separate'), ' ', t('weather_fetched', text.dateAndTime(weather.fetched, zone))),
    fact('clouds', t('cloud_cover', words, percent(weather.cloud_cover)), t('cloud_layers', percent(weather.cloud_cover_low), percent(weather.cloud_cover_mid), percent(weather.cloud_cover_high))),
    fact('visibility', known(weather.visibility, v => text.kilometres(v / 1000)), t('about_visibility')),
    fact('humidity', known(weather.relative_humidity_2m, percent), t('about_humidity')),
    fact('haze', known(weather.aerosol_optical_depth, v => t('optical_depth', text.number(v, 2))), t('about_haze')),
    fact('dust', known(weather.dust, v => t('micrograms', text.number(v))), t('about_dust')),
  ];
}
/** One line for the map's panel, filled in when the answer comes. Null if the weather is off. */
export function weatherLine(place, crescent) {
  if (!settings.weather || isInsideClaude || !crescent) return null;
  const line = h('p.small', t('weather_asking'));
  weatherAt(place, timeFor(crescent)).then(({ weather, problem }) => {
    line.textContent = problem ?? t('weather_line', cloudWords(weather.cloud_cover), text.percent(weather.cloud_cover / 100), text.time(weather.hour, place.zone));
  });
  return line;
}
