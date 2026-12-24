// 34,000 cities, biggest first. The file is only loaded when someone looks for a place.
import { countryName, coordinates, t } from './text.js';
import { loadData } from './store.js';
import { isZone } from './zones.js';

let loading = null;
/** Cities have { name, country, lat, lon, elev, zone } like every place, and others: their names in other spellings. */
export function loadCities() {
  loading ??= loadData('cities').then(({ zones, cities }) => new Cities(cities.map(line => {
    const [name, country, lat, lon, zone, height, others] = line.split('\t');
    return { name, country, lat: +lat, lon: +lon, zone: zones[zone], height: +height, others };
  })), problem => {
    loading = null; // So that it is tried again.
    throw problem;
  });
  return loading;
}

const plain = text => text.normalize('NFD').replace(/\p{Mn}+/gu, '').toLowerCase();
const placeOf = city => ({ name: city.name, country: city.country, lat: city.lat, lon: city.lon, elev: 0, zone: usableZone(city) });
/** An old browser may not know a new zone. The Sun's own time is near enough then. */
function usableZone(city) {
  if (isZone(city.zone)) return city.zone;
  const hours = -Math.round(city.lon / 15);
  return hours ? `Etc/GMT${hours > 0 ? '+' : ''}${hours}` : 'UTC';
}
/** What people also call countries. */
const OTHER_NAMES = {
  GB: ['UK', 'Great Britain', 'England', 'Scotland', 'Wales', 'Northern Ireland'], US: ['USA', 'United States of America'],
  AE: ['UAE', 'Emirates'], SA: ['KSA'], TR: ['Turkey'], NL: ['Holland'], CI: ['Ivory Coast'], CZ: ['Czech Republic'], MM: ['Burma'],
  CD: ['DRC', 'Democratic Republic of the Congo'], SZ: ['Swaziland'], BA: ['Bosnia'],
};
const KILOMETRES_IN_A_DEGREE = 111.2;

class Cities {
  constructor(all) {
    this.all = all;
    this.names = all.map(city => plain(`|${city.name}|${city.others ?? ''}`));
  }

  /** Cities with a name that begins with these words, and then those with a later word that does. */
  search(query, country = null, limit = 50) {
    const wanted = plain(query.trim());
    if (!wanted) return country ? this.biggestIn(country, limit) : [];
    const first = [], later = [];
    for (let i = 0; i < this.all.length && first.length < limit; i++) {
      if (country && this.all[i].country !== country) continue;
      if (this.names[i].includes(`|${wanted}`)) first.push(this.all[i]);
      else if (later.length < limit && this.names[i].includes(` ${wanted}`)) later.push(this.all[i]);
    }
    return [...first, ...later].slice(0, limit).map(placeOf);
  }
  searchCountries(query) {
    const wanted = plain(query.trim());
    if (wanted.length < 2) return [];
    this.countries ??= [...new Set(this.all.map(city => city.country))];
    const namesOf = code => [countryName(code), ...OTHER_NAMES[code] ?? []].map(plain);
    return this.countries.filter(code => namesOf(code).some(name => name.startsWith(wanted) || name.includes(` ${wanted}`)))
      .sort((a, b) => countryName(a).localeCompare(countryName(b))).slice(0, 5);
  }
  biggestIn(country, limit = 50) { return this.all.filter(city => !country || city.country === country).slice(0, limit).map(placeOf); }
  biggestInZone(zone) {
    const city = this.all.find(c => c.zone === zone);
    return city && placeOf(city);
  }
  inArea({ west, east, south, north }, limit = 60) {
    const found = [];
    for (const city of this.all) {
      if (city.lat > south && city.lat < north && city.lon > west && city.lon < east && found.push(placeOf(city)) === limit) break;
    }
    return found;
  }

  /** Roughly, in degrees, which is enough to compare cities. */
  distance(city, p) {
    const east = ((city.lon - p.lon + 540) % 360 + 360) % 360 - 180;
    return Math.hypot(city.lat - p.lat, east * Math.cos(p.lat * Math.PI / 180));
  }
  biggestNear(p, reach) {
    const city = this.all.find(c => this.distance(c, p) < reach);
    return city && placeOf(city);
  }
  nearest(p) {
    let best = null, least = Infinity;
    for (const city of this.all) {
      const far = this.distance(city, p);
      if (far < least) [best, least] = [city, far];
    }
    return { city: best, far: least };
  }
  /** Roughly how high the city at a place lies above the sea, or null if there is no city there. */
  heightAt(p) {
    const { city, far } = this.nearest(p);
    return far < 0.03 ? city.height : null;
  }
  /** Names a point after the nearest city, or by its coordinates if none is near. */
  describe(p) {
    const { city, far } = this.nearest(p), kilometres = far * KILOMETRES_IN_A_DEGREE;
    const point = { ...placeOf(city), lat: p.lat, lon: p.lon, elev: p.elev ?? 0 };
    if (kilometres < 25) return point;
    if (kilometres < 300) return { ...point, name: t('near_city', city.name) };
    return { ...point, name: coordinates(p), country: '' };
  }
}
