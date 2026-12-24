// Time zones, with what the browser itself knows about them.

const formatters = new Map();
const offsets = new Map();

function formatter(zone) {
  let found = formatters.get(zone);
  if (!found) {
    found = new Intl.DateTimeFormat('en-US', {
      timeZone: zone, hourCycle: 'h23', era: 'short',
      year: 'numeric', month: 'numeric', day: 'numeric', hour: 'numeric', minute: 'numeric', second: 'numeric',
    });
    formatters.set(zone, found);
  }
  return found;
}

/** The name the browser uses for the zone that this device is in. */
export const deviceZone = () => Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC';

export function isZone(zone) {
  try {
    return !!formatter(zone);
  } catch {
    return false;
  }
}

/** Seconds that the clocks of a zone are ahead of UTC at a time. */
export function offsetAt(time, zone) {
  if (zone === 'UTC') return 0;
  // Clocks only change on a quarter of an hour, so one answer serves for that long.
  const quarter = Math.floor(time / 900), key = zone + quarter;
  let offset = offsets.get(key);
  if (offset === undefined) {
    const start = quarter * 900, parts = {};
    for (const { type, value } of formatter(zone).formatToParts(start * 1000)) parts[type] = value;
    const year = parts.era === 'BC' ? 1 - parts.year : +parts.year;
    offset = Date.UTC(year, parts.month - 1, +parts.day, +parts.hour, +parts.minute, +parts.second) / 1000 - start;
    if (offsets.size > 5000) offsets.clear();
    offsets.set(key, offset);
  }
  return offset;
}

/** The date by the clocks of a zone, in days since 1970. */
export const dateIn = (time, zone) => Math.floor((time + offsetAt(time, zone)) / 86400);

/** When a date begins by the clocks of a zone. */
export function startOfDay(date, zone) {
  const local = date * 86400;
  // The earlier of two answers is right unless the clocks skip midnight, and then the first moment after it is.
  const candidates = [local - offsetAt(local - 86400, zone), local - offsetAt(local + 86400, zone)].sort((a, b) => a - b);
  for (const time of candidates) if (time + offsetAt(time, zone) === local) return time;
  return candidates[1];
}
