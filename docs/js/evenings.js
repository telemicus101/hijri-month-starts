// Joins the engine, which counts in UTC and by the Sun, to the dates that people's clocks show.
import { Crescent, DAY, moonriseBetween, newMoonBefore, nextPhase } from './sky.js';
import { dateIn, startOfDay } from './zones.js';

const TO_WATCH = 3, TO_COMPARE = 4;

/** Samoa and others keep the date of the other side of the date line. This gives the date by the Sun. */
export function solarDate(date, p, zone) {
  const noon = date * DAY + DAY / 2 - Math.trunc(p.lon * 240);
  return date + (date - dateIn(noon, zone));
}

/** The crescent on the evening of a date by the clocks of a zone, or null if the Sun does not set. */
export const crescentOn = (date, p, zone) => Crescent.on(solarDate(date, p, zone), p);

export const moonriseOn = (date, p, zone) => moonriseBetween(startOfDay(date, zone), startOfDay(date + 1, zone), p);

/** The new moon that an evening belongs to: one that day or in the three days before, or else the next. */
export function newMoonOf(date, zone) {
  const night = startOfDay(date + 1, zone), last = newMoonBefore(night);
  return dateIn(last, zone) >= date - (TO_COMPARE - 1) ? last : nextPhase(night, 0);
}

export const datesAfter = (newMoon, zone) => Array.from({ length: TO_COMPARE }, (_, i) => dateIn(newMoon, zone) + i);

/** The new moon to watch for: the last one until its evenings are over, and then the next. */
export function newMoonToWatch(now, zone) {
  const last = newMoonBefore(now);
  return dateIn(now, zone) <= dateIn(last, zone) + TO_WATCH - 1 ? last : nextPhase(now, 0);
}

/** The first evening after a new moon with a crescent to look for, or the last one if there is none on any. */
export function firstToWatch(newMoon, p, zone, from = -Infinity) {
  const first = dateIn(newMoon, zone);
  for (let date = first; date < first + TO_WATCH; date++) {
    if (date >= from && crescentOn(date, p, zone)?.isUp) return date;
  }
  return first + TO_WATCH - 1;
}

export const nextToWatch = (now, p, zone) => firstToWatch(newMoonToWatch(now, zone), p, zone, dateIn(now, zone));

/** Every new moon between two dates by the clocks of a zone. */
export function newMoonsBetween(from, to, zone) {
  const end = startOfDay(to, zone), found = [];
  for (let next = nextPhase(startOfDay(from, zone), 0); next < end; next = nextPhase(next + 20 * DAY, 0)) found.push(next);
  return found;
}
