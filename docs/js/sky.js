// The Sun and Moon, the young crescent, and Yallop's and Odeh's models: a line-by-line port of the
// Android app's moon/ package. It knows nothing about the calendar or the screen, and needs no internet.
//
// Times are seconds since 1970 (UTC). Dates are days since 1970, so tomorrow is date + 1.
// A place is { lat, lon, elev }, with north and east positive and elev in metres above its horizon.
import { moonAt, sinDeg, cosDeg, mod } from './moon-series.js';

const EARTH_RADIUS_KM = 6378.137;
const MOON_RADIUS_KM = 1737.4;
const degrees = radians => radians * 180 / Math.PI;
const clamp = (x, low, high) => Math.min(Math.max(x, low), high);

export const DAY = 86400;
export const place = (lat, lon, elev = 0) => ({ lat, lon, elev });

/** The Sun or Moon has set when its centre is this low, counting its size and the bending of light. */
const settingAltitude = p => -0.833 - 1.76 / 60 * Math.sqrt(Math.max(p.elev || 0, 0));
const radiusKm = p => EARTH_RADIUS_KM + (p.elev || 0) / 1000;

/** How far clocks lag behind an even flow of time ("Delta T"), every ten years from 1600. See DeltaT.kt for the sources. */
const DELTA_T = [
  109.1, 93.8, 79.5, 66.3, 54.4, 44.0, 35.0, 27.6, 21.6, 17.2, // 1600 to 1690
  14.1, 12.4, 12.1, 13.0, 14.7, 16.9, 19.0, 20.7, 21.4, 20.8, // 1700 to 1790
  18.4, 15.7, 16.5, 10.8, 7.6, 9.3, 9.0, 2.4, -3.2, -3.9, // 1800 to 1890
  -2.0, 11.1, 21.6, 24.4, 24.4, 28.9, 33.1, 39.9, 50.5, 56.9, // 1900 to 1990
  63.8, 66.1, 69.4, 69.1, 69.7, 71.4, 74.2, 78.1, 83.0, 88.9, // 2000 to 2090
  95.9, 104.0, 113.0, 123.1, 134.2, 146.3, 159.4, 173.4, 188.5, 204.6, 221.6, // 2100 to 2200
];

function deltaT(centuries) {
  const position = clamp((400 + centuries * 100) / 10, 0, DELTA_T.length - 1);
  const before = Math.min(Math.trunc(position), DELTA_T.length - 2);
  return DELTA_T[before] + (DELTA_T[before + 1] - DELTA_T[before]) * (position - before);
}

/** The Sun and Moon at one moment. The Moon takes most of the work, so it is only worked out when asked for. */
export class Sky {
  constructor(time) {
    this.time = time;
    this.days = Math.floor(time * 1000 + 1e-6) / 86400000 - 10957.5;
    const century = this.century = (this.days + deltaT(this.days / 36525) / 86400) / 36525;
    const moonNode = 125.04452 - 1934.136261 * century;
    const meanLongitude = 280.46646 + 36000.76983 * century;
    this.nutation = (-17.20 * sinDeg(moonNode) - 1.32 * sinDeg(2 * meanLongitude)) / 3600;
    this.tilt = 23.4392911 - 0.0130042 * century + 9.20 / 3600 * cosDeg(moonNode);

    const anomaly = 357.52911 + century * (35999.05029 - 0.0001537 * century);
    const centre = (1.914602 - 0.004817 * century) * sinDeg(anomaly) +
      (0.019993 - 0.000101 * century) * sinDeg(2 * anomaly) + 0.000289 * sinDeg(3 * anomaly);
    // The small terms are the pull of Venus, Jupiter and the Moon on the Earth, counted from 1900.
    const since1900 = century + 1;
    const pulls = 0.00134 * cosDeg(153.23 + 22518.7541 * since1900) + 0.00154 * cosDeg(216.57 + 45037.5082 * since1900) +
      0.00200 * cosDeg(312.69 + 32964.3577 * since1900) + 0.00179 * sinDeg(350.74 + 445267.1142 * since1900);
    this.sunLongitude = meanLongitude + 0.0003032 * century * century + centre + pulls - 0.00569 + this.nutation;
  }

  get moon() { return this._moon ??= moonAt(this.century); }
  get moonLongitude() { return this.moon.longitude + this.nutation; }

  /** How far the Moon has moved ahead of the Sun: 0 is new moon, 90 first quarter, 180 full moon. */
  get phaseAngle() { return mod(this.moonLongitude - this.sunLongitude, 360); }

  /** The angle between the Moon and the Sun, from the centre of the Earth. */
  get elongation() {
    return this._elongation ??= degrees(Math.acos(cosDeg(this.moon.latitude) * cosDeg(this.moonLongitude - this.sunLongitude)));
  }

  /** The lit part of the Moon's face, from 0 to 1. */
  get illumination() {
    const sun = 149597870.7;
    return (1 + Math.cos(Math.atan2(sun * sinDeg(this.elongation), this.moon.distanceKm - sun * cosDeg(this.elongation)))) / 2;
  }

  /** The Moon's radius and horizontal parallax from the centre of the Earth, in arcminutes. */
  get moonRadius() { return 60 * degrees(Math.asin(MOON_RADIUS_KM / this.moon.distanceKm)); }
  get moonParallax() { return 60 * degrees(Math.asin(EARTH_RADIUS_KM / this.moon.distanceKm)); }

  /** The height of the Sun's centre above the horizon, ignoring the bending of light by air. */
  sunAltitude(p) { return this.altitude(this.sunLongitude, 0, p); }

  /** The height of the Moon's centre, as seen from the place rather than from the Earth's centre. */
  moonAltitude(p) {
    const fromCentre = this.moonAltitudeFromCentre(p);
    return degrees(Math.atan2(sinDeg(fromCentre) - radiusKm(p) / this.moon.distanceKm, cosDeg(fromCentre)));
  }

  moonAltitudeFromCentre(p) { return this.altitude(this.moonLongitude, this.moon.latitude, p); }

  moonRadiusFrom(p) { return this.moonRadius * (1 + sinDeg(this.moonAltitude(p)) * EARTH_RADIUS_KM / this.moon.distanceKm); }

  elongationFrom(p) {
    const sun = this.sunAltitude(p), moon = this.moonAltitude(p);
    const cos = sinDeg(sun) * sinDeg(moon) + cosDeg(sun) * cosDeg(moon) * cosDeg(this.azimuthDifference(p));
    return degrees(Math.acos(clamp(cos, -1, 1)));
  }

  /** Which way the lit side points, in degrees clockwise from straight up. */
  litSideDirection(p) {
    const moon = this.moonAltitude(p), sun = this.sunAltitude(p), sideways = -this.azimuthDifference(p);
    return mod(degrees(Math.atan2(
      cosDeg(sun) * sinDeg(sideways), sinDeg(sun) * cosDeg(moon) - cosDeg(sun) * sinDeg(moon) * cosDeg(sideways),
    )), 360);
  }

  /** The thickness of the crescent in arcminutes, as seen from the place. */
  crescentWidth(p) { return this.moonRadiusFrom(p) * (1 - cosDeg(this.elongationFrom(p))); }

  /** How far the Moon is to the right of the Sun along the horizon, from -180 to 180. */
  azimuthDifference(p) {
    return mod(this.azimuth(this.moonLongitude, this.moon.latitude, p) - this.azimuth(this.sunLongitude, 0, p) + 180, 360) - 180;
  }

  altitude(longitude, latitude, p) {
    const [hourAngle, declination] = this.hourAngleAndDeclination(longitude, latitude, p);
    return degrees(Math.asin(sinDeg(p.lat) * sinDeg(declination) + cosDeg(p.lat) * cosDeg(declination) * cosDeg(hourAngle)));
  }

  azimuth(longitude, latitude, p) {
    const [hourAngle, declination] = this.hourAngleAndDeclination(longitude, latitude, p);
    return degrees(Math.atan2(
      -cosDeg(declination) * sinDeg(hourAngle),
      sinDeg(declination) * cosDeg(p.lat) - cosDeg(declination) * cosDeg(hourAngle) * sinDeg(p.lat),
    ));
  }

  sunHourAngle(p) { return mod(this.hourAngleAndDeclination(this.sunLongitude, 0, p)[0] + 180, 360) - 180; }

  hourAngleAndDeclination(longitude, latitude, p) {
    const x = cosDeg(latitude) * cosDeg(longitude);
    const y = cosDeg(latitude) * sinDeg(longitude) * cosDeg(this.tilt) - sinDeg(latitude) * sinDeg(this.tilt);
    const z = cosDeg(latitude) * sinDeg(longitude) * sinDeg(this.tilt) + sinDeg(latitude) * cosDeg(this.tilt);
    const sidereal = 280.46061837 + 360.98564736629 * this.days + this.nutation * cosDeg(this.tilt);
    return [sidereal + p.lon - degrees(Math.atan2(y, x)), degrees(Math.atan2(z, Math.sqrt(x * x + y * y)))];
  }
}

/** Finds when value falls to zero between two whole seconds, guessing along a straight line. */
function whenZero(from, to, value) {
  let before = Math.floor(from), after = Math.floor(to), valueBefore = value(from), valueAfter = value(to), lastMoved = 0;
  while (after - before > 1) {
    const share = valueBefore / (valueBefore - valueAfter);
    const guess = clamp(before + Math.trunc((after - before) * share), before + 1, after - 1);
    const at = value(guess);
    if (at > 0) {
      before = guess;
      valueBefore = at;
      if (lastMoved === 1) valueAfter /= 2;
      lastMoved = 1;
    } else {
      after = guess;
      valueAfter = at;
      if (lastMoved === 2) valueBefore /= 2;
      lastMoved = 2;
    }
  }
  return after;
}

/** The moment the Sun sets on a date (by the Sun, not by the clocks), or null if it does not set then. */
export function sunsetOrNull(date, p) {
  const meanNoon = date * DAY + DAY / 2 - Math.trunc(p.lon * 240);
  const noon = meanNoon - Math.trunc(new Sky(meanNoon).sunHourAngle(p) * 240);
  const midnight = noon + DAY / 2;
  const height = time => new Sky(time).sunAltitude(p) - settingAltitude(p);
  if (height(noon) <= 0 || height(midnight) > 0) return null;
  return whenZero(noon, midnight, height);
}

export const isMoonUp = (time, p) => new Sky(time).moonAltitude(p) > settingAltitude(p);
const whenMoonSets = (from, to, p) => whenZero(from, to, t => new Sky(t).moonAltitude(p) - settingAltitude(p));

/** When the Moon next sets after sunset, or null if it set before the Sun or stays up for a day. */
export function moonsetAfter(sunset, p) {
  if (!isMoonUp(sunset, p)) return null;
  let hour = 6;
  while (isMoonUp(sunset + hour * 3600, p)) if (++hour > 25) return null;
  return whenMoonSets(hour === 6 ? sunset : sunset + (hour - 1) * 3600, sunset + hour * 3600, p);
}

export function moonsetBefore(sunset, p) {
  if (isMoonUp(sunset, p)) return null;
  for (let hour = 1; hour <= 25; hour++) {
    const earlier = sunset - hour * 3600;
    if (isMoonUp(earlier, p)) return whenMoonSets(earlier, earlier + 3600, p);
  }
  return null;
}

/** The first moonrise from one moment until before another, or null if there is none. */
export function moonriseBetween(from, to, p) {
  let before = from, wasUp = isMoonUp(before, p);
  while (before < to) {
    const after = Math.min(before + 1200, to), isUp = isMoonUp(after, p);
    if (isUp && !wasUp) return whenZero(before, after, t => settingAltitude(p) - new Sky(t).moonAltitude(p));
    before = after;
    wasUp = isUp;
  }
  return null;
}

/** The last new moon at or before a time. */
export function newMoonBefore(time) {
  const days = new Sky(time).phaseAngle / 12.19 + 2.5;
  return nextPhase(time - Math.trunc(days * DAY), 0);
}

/** The next time that the Moon is this many degrees ahead of the Sun. */
export function nextPhase(from, angle) {
  const remaining = mod(angle - new Sky(from).phaseAngle, 360);
  return whenZero(
    from + Math.trunc(remaining / 15.5 * DAY), from + Math.trunc(remaining / 10.5 * DAY) + 1,
    t => 180 - mod(new Sky(t).phaseAngle - angle + 180, 360),
  );
}

/** How much the air lifts an object near the horizon, in degrees (Saemundsson's formula). */
export function refraction(altitude, elevation = 0) {
  if (altitude < -1) return 0;
  const angle = altitude + 10.3 / (altitude + 5.11);
  return 1.02 / 60 * cosDeg(angle) / sinDeg(angle) * Math.exp(-elevation / 8434);
}

/** Whether a young crescent could be above the horizon after sunset at all, before asking if it can be seen. */
export const State = { BEFORE_NEW_MOON: 'BEFORE_NEW_MOON', MOON_SETS_FIRST: 'MOON_SETS_FIRST', CRESCENT_UP: 'CRESCENT_UP', NOT_NEW: 'NOT_NEW' };

/** The young Moon at sunset in one place. Everything is only worked out when it is asked for. */
export class Crescent {
  constructor(sunset, p) {
    this.sunset = sunset;
    this.place = p;
    this.sky = new Sky(sunset);
  }

  /** The crescent on the evening of a date by the Sun, or null if the Sun does not set. */
  static on(date, p) {
    const sunset = sunsetOrNull(date, p);
    return sunset === null ? null : new Crescent(sunset, p);
  }

  get moonset() { return this._moonset === undefined ? this._moonset = moonsetAfter(this.sunset, this.place) : this._moonset; }

  /** Seconds from sunset to moonset. Zero if the Moon set first. */
  get lag() { return this.moonset === null ? 0 : this.moonset - this.sunset; }
  get lagMinutes() { return Math.floor(this.lag / 60); }

  /** How high the Moon looks at sunset, including the bending of light by air. */
  get altitude() {
    if (this._altitude === undefined) {
      const altitude = this.sky.moonAltitude(this.place);
      this._altitude = altitude + refraction(altitude, this.place.elev || 0);
    }
    return this._altitude;
  }

  get elongation() { return this.sky.elongation; }
  get isNewMoonPast() { return this.sky.phaseAngle < 180; }
  get setsAfterSun() { return this.lagMinutes > 0; }

  /** Four ninths of the way from sunset to moonset (Yallop and Odeh). */
  get bestTime() { return this.sunset + this.lag * 4 / 9; }
  get skyAtBestTime() { return this._best ??= new Sky(this.bestTime); }

  /** The new moon that this Moon belongs to, or the coming one if it is still ahead. */
  get newMoon() { return this._newMoon ??= this.isNewMoonPast ? newMoonBefore(this.sunset) : nextPhase(this.sunset, 0); }

  /** Seconds since the new moon, negative before it. */
  get age() { return this.sunset - this.newMoon; }

  get state() {
    return this._state ??= !this.isNewMoonPast ? State.BEFORE_NEW_MOON : this.age > 4 * DAY ? State.NOT_NEW :
      this.moonset === null ? State.MOON_SETS_FIRST : State.CRESCENT_UP;
  }

  get isUp() { return this.state === State.CRESCENT_UP; }

  /** Odeh's V value. */
  get visibility() { return this._visibility ??= ODEH.score(this); }
}

/** What an author's words say about how the crescent could be seen, from the easiest. */
export const Aid = { EASY_BY_EYE: 0, PERHAPS_BY_EYE: 1, OPTICAL_FIRST: 2, OPTICAL_ONLY: 3, NOT_VISIBLE: 4 };

const neededHeight = (start, width) => start + width * (-6.3226 + width * (0.7319 - width * 0.1018));
const zone = (model, letter, aid) => ({ key: `${model}_${letter}`.toLowerCase(), model, letter, aid });

/** B. D. Yallop, NAO Technical Note 69 (1997). The score is his q, mostly from the centre of the Earth. */
export const YALLOP = {
  name: 'YALLOP',
  digits: 3,
  zones: [zone('YALLOP', 'A', 0), zone('YALLOP', 'B', 1), zone('YALLOP', 'C', 2), zone('YALLOP', 'D', 3), zone('YALLOP', 'E', 4), zone('YALLOP', 'F', 4)],
  measures(crescent) {
    const sky = crescent.skyAtBestTime, p = crescent.place;
    const altitude = sky.moonAltitudeFromCentre(p);
    const radius = 0.27245 * sky.moonParallax * (1 + sinDeg(altitude) * sinDeg(sky.moonParallax / 60));
    return {
      height: altitude - sky.sunAltitude(p), sideways: -sky.azimuthDifference(p), elongation: sky.elongation,
      width: radius * (1 - cosDeg(sky.elongation)),
    };
  },
  neededHeight: width => neededHeight(11.8371, width),
  score(crescent) {
    const m = this.measures(crescent);
    return (m.height - this.neededHeight(m.width)) / 10;
  },
  zone(score) { return this.zones[score > 0.216 ? 0 : score > -0.014 ? 1 : score > -0.160 ? 2 : score > -0.232 ? 3 : score > -0.293 ? 4 : 5]; },
  zoneOf(crescent) { return crescent.isUp ? this.zone(this.score(crescent)) : null; },
};

/** M. Sh. Odeh, Experimental Astronomy 18 (2004). The score is his V, all as seen from the place. */
export const ODEH = {
  name: 'ODEH',
  digits: 2,
  zones: [zone('ODEH', 'A', 0), zone('ODEH', 'B', 2), zone('ODEH', 'C', 3), zone('ODEH', 'D', 4)],
  measures(crescent) {
    const sky = crescent.skyAtBestTime, p = crescent.place;
    return {
      height: sky.moonAltitude(p) - sky.sunAltitude(p), sideways: -sky.azimuthDifference(p),
      elongation: sky.elongationFrom(p), width: sky.crescentWidth(p),
    };
  },
  neededHeight: width => neededHeight(7.1651, width),
  score(crescent) {
    const m = this.measures(crescent);
    return m.height - this.neededHeight(m.width);
  },
  zone(score) { return this.zones[score >= 5.65 ? 0 : score >= 2 ? 1 : score >= -0.96 ? 2 : 3]; },
  zoneOf(crescent) { return crescent.isUp ? this.zone(this.score(crescent)) : null; },
};

export const MODELS = [YALLOP, ODEH];
export const modelNamed = name => MODELS.find(m => m.name === name) ?? YALLOP;

/** Whether two authors promise the observer about the same. Their middle zones count as agreeing. */
const isMiddle = aid => aid === Aid.PERHAPS_BY_EYE || aid === Aid.OPTICAL_FIRST;
const agree = (a, b) => a.aid === b.aid || (isMiddle(a.aid) && isMiddle(b.aid));
export function dividesModels(crescent) {
  const [a, b] = MODELS.map(m => m.zoneOf(crescent));
  return !!a && !!b && !agree(a, b);
}

/** Everything a place can have on an evening: the reasons for no crescent, then every zone. The map stores its index. */
export const OUTLOOKS = [
  { key: 'state_no_sunset' }, { key: 'state_before_new_moon' }, { key: 'state_moon_sets_first' }, { key: 'state_not_new' },
  ...YALLOP.zones, ...ODEH.zones,
];
const OBSTACLES = { BEFORE_NEW_MOON: 1, MOON_SETS_FIRST: 2, NOT_NEW: 3 };
export function outlookIndex(crescent, model) {
  if (!crescent) return 0;
  const found = model.zoneOf(crescent);
  return found ? OUTLOOKS.indexOf(found) : OBSTACLES[crescent.state];
}
export const outlookOf = (crescent, model) => OUTLOOKS[outlookIndex(crescent, model)];

/** The eight named phases, by their place in the list of names. The main four last about half a day either side. */
export function phaseIndex(sky) {
  const quarter = mod(Math.floor(sky.phaseAngle / 90 + 0.5), 4);
  const from = mod(sky.phaseAngle - quarter * 90 + 180, 360) - 180;
  return Math.abs(from) <= 6.1 ? quarter * 2 : Math.trunc(sky.phaseAngle / 90) * 2 + 1;
}
