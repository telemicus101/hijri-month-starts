// The Moon and the evening sky, drawn as SVG.
import { atBest } from './facts.js';
import { t } from './text.js';
import * as text from './text.js';
import { svg } from './ui.js';

const point = value => value.toFixed(2);
/** The Moon with its real lit shape, as it looks from the northern half of the Earth. */
function moonAt(x, y, radius, phase, opacity = 1) {
  const bulge = Math.cos(phase * Math.PI / 180), side = phase > 180 ? 1 : 0;
  // The lit part is half of the disc, less half an ellipse for a crescent or plus half an ellipse for a gibbous Moon.
  const lit = `M0,${-radius}A${radius},${radius} 0 0,${1 - side} 0,${radius}A${point(radius * Math.abs(bulge))},${radius} 0 0,${bulge > 0 ? side : 1 - side} 0,${-radius}Z`;
  return `<g transform="translate(${point(x)},${point(y)})" opacity="${opacity}"><circle r="${radius}" fill="var(--moon-dark)"/><path d="${lit}" fill="var(--moon-lit)"/></g>`;
}
export const moon = phase => svg(moonAt(12, 12, 11, phase), 'class="moon" viewBox="0 0 24 24" aria-hidden="true"');

/** A whole lunar month as an arc of small Moons. The big one is the shown day's, so its place tells how far the month has come. */
export function moonArc(phase) {
  const WIDE = 360, HIGH = 70, SMALL = 4, BIG = 16, MARGIN = 28, NIGHTS = 30;
  const x = angle => MARGIN + (WIDE - 2 * MARGIN) * angle / 360;
  const y = angle => HIGH - SMALL - 4 - (HIGH - SMALL - 5 - BIG) * Math.sin(Math.PI * angle / 360);
  let moons = '';
  for (let night = 0; night < NIGHTS; night++) {
    const angle = 360 * night / (NIGHTS - 1);
    if (Math.abs(x(angle) - x(phase)) >= 22) moons += moonAt(x(angle), y(angle), SMALL, angle, angle > phase ? 0.5 : 1);
  }
  return svg(moons + moonAt(x(phase), Math.min(y(phase), HIGH - BIG - 1), BIG, phase), `class="arc" viewBox="0 0 ${WIDE} ${HIGH}" aria-hidden="true"`);
}

/** The western sky at the best time to look: how high the Moon is, and how far from where the Sun went down. */
export function skyPicture(crescent, where) {
  const WIDE = innerWidth < 640 ? 340 : 640, HIGH = WIDE < 400 ? 130 : 190, HORIZON = HIGH * 0.68, WORDS = 12;
  const sky = crescent.skyAtBestTime, { altitude, sideways } = atBest(crescent), sunAltitude = sky.sunAltitude(crescent.place);
  // The same scale upwards and sideways, as large as it fits.
  const scale = Math.min((HORIZON - WORDS - 18) / Math.max(altitude, 0.5), (HIGH - HORIZON - 16) / Math.max(-sunAltitude, 0.5), WIDE * 0.5 / Math.max(Math.abs(sideways), 0.5), 16);
  const moonX = WIDE / 2 + sideways * scale / 2, sunX = WIDE / 2 - sideways * scale / 2;
  const moonY = HORIZON - altitude * scale, sunY = HORIZON - sunAltitude * scale, isMoonLeft = moonX < sunX;
  const words = (label, x, y, anchor) => {
    const wide = label.length * WORDS * 0.52, left = anchor === 'end' ? x - wide : anchor === 'middle' ? x - wide / 2 : x;
    return `<text x="${point(Math.min(Math.max(left, 8), WIDE - wide - 8))}" y="${point(y)}">${label}</text>`;
  };
  const between = text.degrees(Math.abs(sideways)), turn = sky.litSideDirection(crescent.place);
  return svg(`<defs><linearGradient id="dusk" x2="0" y2="1"><stop stop-color="var(--night-sky)"/><stop offset=".55" stop-color="var(--dusk-middle)"/><stop offset="1" stop-color="var(--sky-glow)"/></linearGradient></defs>
    <rect width="${WIDE}" height="${HIGH}" fill="var(--sky-ground)"/><rect width="${WIDE}" height="${HORIZON}" fill="url(#dusk)"/>
    <path d="M0,${HORIZON}H${WIDE}" stroke="var(--sun)"/><path d="M${point(moonX)},${point(moonY)}H${point(sunX)}V${point(sunY)}" fill="none" stroke="#f4eaf2a0" stroke-dasharray="4 3"/>
    <circle cx="${point(sunX)}" cy="${point(sunY)}" r="6" fill="var(--sun)"/>
    <g transform="translate(${point(moonX)},${point(moonY)}) rotate(${point(turn)})"><circle r="8" fill="var(--moon-dark)"/><path d="M-6.6,-2.4A7,7 0 0,1 6.6,-2.4" fill="none" stroke="var(--moon-lit)" stroke-width="2" stroke-linecap="round"/></g>
    <g fill="var(--night-text)" font-size="${WORDS}">${words(t('sky_moon', text.degrees(altitude)), isMoonLeft ? moonX + 16 : moonX - 16, moonY - 14, isMoonLeft ? 'end' : 'start')}
    ${words(t('sky_sun'), isMoonLeft ? sunX + 12 : sunX - 12, sunY + 4, isMoonLeft ? 'start' : 'end')}
    ${Math.abs(sunX - moonX) > between.length * 6.2 + 24 ? words(between, WIDE / 2, moonY - 5, 'middle') : ''}</g>`,
  `class="sky" viewBox="0 0 ${WIDE} ${HIGH}" role="img" aria-label="${t('sky_description', where).replaceAll('"', '&quot;')}"`);
}
