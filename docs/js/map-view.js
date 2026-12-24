// A flat map of the world on a canvas, coloured by zones, that can be dragged, zoomed and tapped.
import { OUTLOOKS } from './sky.js';
import { WORLD_STEP } from './visibility-map.js';
import { zoneClass } from './ui.js';

export const NAMES_FROM_ZOOM = 1.4;
const FINE_FROM_ZOOM = 3, LARGEST_ZOOM = 60, LARGEST_SQUARE = 1.7, LETTER_GAP = 44, MARKER = 9, FINGER = 14, FARTHEST_CITY = 1.4;
const clamp = (x, low, high) => Math.min(Math.max(x, low), high);
const overlaps = (a, b) => a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom;

/** Lines as world.json has them: steps of a hundredth of a degree. As canvas paths, with the area each covers. */
function toPaths(lines) {
  return lines.map(steps => {
    const path = new Path2D();
    let x = 0, y = 0, west = 999, east = -999, south = 999, north = -999;
    for (let i = 0; i < steps.length; i += 2) {
      x += steps[i];
      y += steps[i + 1];
      const lon = x / 100, lat = y / 100;
      if (i) path.lineTo(lon, lat); else path.moveTo(lon, lat);
      [west, east, south, north] = [Math.min(west, lon), Math.max(east, lon), Math.min(south, lat), Math.max(north, lat)];
    }
    return { path, west, east, south, north };
  });
}

export class MapView {
  /** on: { tap(point, reach), name(place), moved() } */
  constructor(canvas, on, view = null) {
    Object.assign(this, { canvas, on, zoom: view?.zoom ?? 0, lat: view?.lat ?? 0, lon: view?.lon ?? 0, cities: [], names: [], covered: [], marker: null, home: null, world: null, closeUp: null });
    this.context = canvas.getContext('2d');
    this.sizes = new ResizeObserver(() => this.resize());
    this.sizes.observe(canvas);
    this.listen();
  }
  destroy() { this.sizes.disconnect(); }
  get view() { return { zoom: this.zoom, lat: this.lat, lon: this.lon }; }
  setOutlines(world) {
    this.outlines = world;
    this.draw();
  }

  /** Pixels in a degree. */
  get scale() { return Math.min(this.width / 360, this.height / 180) * this.zoom; }
  x(lon) { return (lon - this.lon) * this.scale + this.width / 2; }
  y(lat) { return (this.lat - lat) * this.scale + this.height / 2; }
  lonAt(x) { return this.lon + (x - this.width / 2) / this.scale; }
  latAt(y) { return this.lat - (y - this.height / 2) / this.scale; }
  get area() {
    return { west: clamp(this.lonAt(0), -180, 180), east: clamp(this.lonAt(this.width), -180, 180), south: clamp(this.latAt(this.height), -90, 90), north: clamp(this.latAt(0), -90, 90) };
  }
  /** The size of square that is worth working out at this zoom, in degrees. */
  get worthwhileStep() {
    let step = WORLD_STEP;
    while (step * this.scale > LARGEST_SQUARE) step /= 2;
    return step;
  }

  resize() {
    const { clientWidth: width, clientHeight: height } = this.canvas;
    if (!width || !height || (width === this.width && height === this.height)) return;
    const covered = this.height && this.scale * 180 >= this.height - 1;
    Object.assign(this, { width, height });
    const sharp = Math.min(devicePixelRatio || 1, 3);
    this.canvas.width = Math.round(width * sharp);
    this.canvas.height = Math.round(height * sharp);
    this.context.setTransform(sharp, 0, 0, sharp, 0, 0);
    const filling = Math.max(height / 180, width / 360) / Math.min(height / 180, width / 360);
    if (!this.zoom) {
      // At first the world fills the height, with the marked place in the middle.
      this.zoom = filling;
      if (this.marker) Object.assign(this, { lon: this.marker.lon, lat: this.marker.lat });
    } else if (covered && this.scale * 180 < height - 1) {
      this.zoom *= height / (180 * this.scale);
    }
    this.keepInWorld();
    this.draw();
    this.on.moved();
  }
  keepInWorld() {
    const spareLon = Math.max(180 - this.width / 2 / this.scale, 0), spareLat = Math.max(90 - this.height / 2 / this.scale, 0);
    this.lon = clamp(this.lon, -spareLon, spareLon);
    this.lat = clamp(this.lat, -spareLat, spareLat);
  }
  /** Zooms around a point that stays where it is. */
  zoomAt(factor, x, y) {
    const lon = this.lonAt(x), lat = this.latAt(y);
    this.zoom = clamp(this.zoom * factor, 1, LARGEST_ZOOM);
    this.lon = lon - (x - this.width / 2) / this.scale;
    this.lat = lat + (y - this.height / 2) / this.scale;
    this.keepInWorld();
    this.drawSoon();
  }
  /** For the buttons and keys, which zoom towards the marker if it is in sight. */
  zoomBy(factor) {
    const x = this.marker ? this.x(this.marker.lon) : -1, y = this.marker ? this.y(this.marker.lat) : -1;
    const isInSight = x >= 0 && x <= this.width && y >= 0 && y <= this.height;
    this.zoomAt(factor, isInSight ? x : this.width / 2, isInSight ? y : this.height / 2);
    this.on.moved();
  }
  get canZoomIn() { return this.zoom < LARGEST_ZOOM; }
  get canZoomOut() { return this.zoom > 1.001; }
  move(x, y) {
    this.lon -= x / this.scale;
    this.lat += y / this.scale;
    this.keepInWorld();
    this.drawSoon();
  }
  lookAt(p) {
    Object.assign(this, { lon: p.lon, lat: p.lat });
    if (!this.width) return;
    this.keepInWorld();
    this.drawSoon();
    this.on.moved();
  }

  /** A map is { grid, squares }, with an index of OUTLOOKS in every square. */
  picture({ grid, squares }) {
    const style = getComputedStyle(document.documentElement);
    const colours = OUTLOOKS.map(found => {
      const hex = parseInt(style.getPropertyValue(`--${zoneClass(found)}`).trim().slice(1), 16);
      return [hex >> 16, hex >> 8 & 255, hex & 255];
    });
    const canvas = document.createElement('canvas');
    canvas.width = grid.columns;
    canvas.height = grid.rows;
    const context = canvas.getContext('2d'), image = context.createImageData(grid.columns, grid.rows);
    for (let i = 0; i < squares.length; i++) {
      const [r, g, b] = colours[squares[i]];
      image.data.set([r, g, b, 255], i * 4);
    }
    context.putImageData(image, 0, 0);
    return { grid, squares, canvas };
  }
  showWorld(map) {
    this.world = this.picture(map);
    this.closeUp = null;
    this.draw();
  }
  showCloseUp(map) {
    this.closeUp = this.picture(map);
    this.draw();
  }

  drawSoon() {
    this.waiting ??= requestAnimationFrame(() => {
      this.waiting = null;
      this.draw();
    });
  }
  draw() {
    if (!this.width) return;
    const { context: c, width, height } = this;
    c.fillStyle = '#241733';
    c.fillRect(0, 0, width, height);
    c.imageSmoothingEnabled = false;
    for (const picture of [this.world, this.closeUp]) {
      if (!picture) continue;
      const { grid, canvas } = picture, left = this.x(grid.west), top = this.y(grid.north);
      c.drawImage(canvas, left, top, this.x(grid.east) - left, this.y(grid.south) - top);
    }
    // Nothing is written over the marker, and no letter over a name or a dashed line.
    const taken = [...this.covered];
    if (this.world) for (const limit of [60, -60]) {
      const y = this.y(limit);
      c.strokeStyle = '#ffffffb3';
      c.lineWidth = 1;
      c.setLineDash([6, 5]);
      c.beginPath();
      c.moveTo(this.x(-180), y);
      c.lineTo(this.x(180), y);
      c.stroke();
      c.setLineDash([]);
      taken.push({ left: 0, right: width, top: y - 1, bottom: y + 1 });
    }
    this.drawOutlines(c);
    const spot = this.marker;
    if (spot) taken.push(this.box(this.x(spot.lon), this.y(spot.lat), MARKER));
    this.drawNames(c, taken);
    this.drawLetters(c, taken);
    const circle = (p, radius, colour, line) => {
      c.beginPath();
      c.arc(this.x(p.lon), this.y(p.lat), radius, 0, 7);
      if (line) Object.assign(c, { strokeStyle: colour, lineWidth: line }), c.stroke();
      else c.fillStyle = colour, c.fill();
    };
    if (this.home && (this.home.lat !== spot?.lat || this.home.lon !== spot?.lon)) {
      circle(this.home, 6.5, '#fff');
      circle(this.home, 5, '#e9a25b');
    }
    if (spot) {
      circle(spot, 7, '#000', 5);
      circle(spot, 7, '#fff', 2.5);
    }
  }
  box(x, y, reach) { return { left: x - reach, top: y - reach, right: x + reach, bottom: y + reach }; }
  drawOutlines(c) {
    if (!this.outlines) return;
    const detail = this.zoom < FINE_FROM_ZOOM ? 'rough' : 'fine', { scale, area } = this;
    this.paths ??= {};
    const paths = this.paths[detail] ??= { borders: toPaths(this.outlines[detail].borders), coasts: toPaths(this.outlines[detail].coasts) };
    c.save();
    c.translate(this.width / 2 - this.lon * scale, this.height / 2 + this.lat * scale);
    c.scale(scale, -scale);
    c.lineJoin = 'round';
    for (const [lines, colour, wide] of [[paths.borders, '#ffffff80', 0.7], [paths.coasts, '#ffffffe6', 1.1]]) {
      c.strokeStyle = colour;
      c.lineWidth = wide / scale;
      for (const line of lines) {
        if (line.east >= area.west && line.west <= area.east && line.north >= area.south && line.south <= area.north) c.stroke(line.path);
      }
    }
    c.restore();
  }
  /** The zones' own letters, spread over them, for those who can't tell the colours apart. */
  drawLetters(c, taken) {
    if (!this.world) return;
    const { grid, squares } = this.world, SIZE = 13;
    c.font = `600 ${SIZE}px system-ui, sans-serif`;
    c.fillStyle = '#ffffffbe';
    c.textAlign = 'center';
    // The letters keep to the same spots of the world while it is dragged.
    const startX = (this.x(0) % LETTER_GAP + LETTER_GAP) % LETTER_GAP, startY = (this.y(0) % LETTER_GAP + LETTER_GAP) % LETTER_GAP;
    for (let y = startY - LETTER_GAP / 2; y < this.height + LETTER_GAP; y += LETTER_GAP) for (let x = startX - LETTER_GAP / 2; x < this.width + LETTER_GAP; x += LETTER_GAP) {
      const column = Math.floor((this.lonAt(x) - grid.west) / grid.step), row = Math.floor((grid.north - this.latAt(y)) / grid.step);
      if (column < 0 || row < 0 || column >= grid.columns || row >= grid.rows) continue;
      const { letter } = OUTLOOKS[squares[row * grid.columns + column]], box = this.box(x, y, SIZE / 2 + 3);
      if (letter && !taken.some(other => overlaps(other, box))) c.fillText(letter, x, y + SIZE / 3);
    }
  }
  drawNames(c, taken) {
    const SIZE = 12, { marker } = this;
    c.font = `600 ${SIZE}px system-ui, sans-serif`;
    c.textAlign = 'left';
    this.names = [];
    // The marked place comes first. Its ring stands for the dot, and it needs no second name.
    const cities = this.zoom >= NAMES_FROM_ZOOM ? this.cities.filter(city => city.name !== marker?.name) : [];
    for (const city of marker ? [marker, ...cities] : cities) {
      const x = this.x(city.lon), y = this.y(city.lat), away = city === marker ? MARKER + 2 : 6, toDot = city === marker ? 0 : away + 4;
      const wide = c.measureText(city.name).width + 4, top = y - SIZE, bottom = y + SIZE / 2;
      // After the dot, or before it where there is no room.
      const box = [{ left: x + away - toDot, right: x + away + wide, top, bottom }, { left: x - away - wide, right: x - away + toDot, top, bottom }]
        .find(b => b.left >= 0 && b.right <= this.width && b.top >= 0 && b.bottom <= this.height && !taken.some(other => overlaps(other, b)));
      if (!box) continue;
      taken.push(box);
      this.names.push([box, city]);
      c.fillStyle = '#fff';
      if (city !== marker) {
        c.beginPath();
        c.arc(x, y, 2.5, 0, 7);
        c.fill();
      }
      const start = box.right > x + away ? x + away : x - away - wide + 4;
      c.strokeStyle = '#000000a0';
      c.lineWidth = 3;
      c.strokeText(city.name, start, y + SIZE / 3);
      c.fillText(city.name, start, y + SIZE / 3);
    }
  }

  listen() {
    const { canvas } = this, fingers = new Map();
    let moved = 0, lastTap = null, tapTimer;
    const at = event => {
      const box = canvas.getBoundingClientRect();
      return { x: event.clientX - box.left, y: event.clientY - box.top };
    };
    canvas.addEventListener('pointerdown', event => {
      canvas.setPointerCapture(event.pointerId);
      if (!fingers.size) moved = 0;
      fingers.set(event.pointerId, at(event));
    });
    canvas.addEventListener('pointermove', event => {
      const before = fingers.get(event.pointerId), after = at(event);
      if (!before) return;
      const other = [...fingers].find(([id]) => id !== event.pointerId)?.[1];
      moved += Math.hypot(after.x - before.x, after.y - before.y);
      if (other) {
        const far = p => Math.max(Math.hypot(p.x - other.x, p.y - other.y), 20);
        this.move((after.x - before.x) / 2, (after.y - before.y) / 2);
        this.zoomAt(far(after) / far(before), (after.x + other.x) / 2, (after.y + other.y) / 2);
        moved += 20;
      } else if (moved > 6) {
        this.move(after.x - before.x, after.y - before.y);
      }
      fingers.set(event.pointerId, after);
    });
    const up = event => {
      if (!fingers.delete(event.pointerId)) return;
      if (moved > 6 || event.type === 'pointercancel') return fingers.size || this.on.moved();
      const spot = at(event);
      if (lastTap && event.timeStamp - lastTap.time < 300 && Math.hypot(spot.x - lastTap.x, spot.y - lastTap.y) < 30) {
        clearTimeout(tapTimer);
        lastTap = null;
        this.zoomAt(2.5, spot.x, spot.y);
        return this.on.moved();
      }
      lastTap = { ...spot, time: event.timeStamp };
      tapTimer = setTimeout(() => this.tap(spot), 300);
    };
    canvas.addEventListener('pointerup', up);
    canvas.addEventListener('pointercancel', up);
    canvas.addEventListener('wheel', event => {
      event.preventDefault();
      const { x, y } = at(event);
      this.zoomAt(Math.exp(-clamp(event.deltaY, -100, 100) / 300), x, y);
      clearTimeout(this.wheelTimer);
      this.wheelTimer = setTimeout(() => this.on.moved(), 250);
    }, { passive: false });
    canvas.addEventListener('keydown', event => {
      const step = { ArrowLeft: [60, 0], ArrowRight: [-60, 0], ArrowUp: [0, 60], ArrowDown: [0, -60] }[event.key];
      if (step) this.move(...step), this.on.moved();
      else if (event.key === '+' || event.key === '=') this.zoomBy(2);
      else if (event.key === '-') this.zoomBy(0.5);
      else return;
      event.preventDefault();
    });
  }
  tap({ x, y }) {
    const named = this.names.find(([box]) => x >= box.left && x <= box.right && y >= box.top && y <= box.bottom);
    if (named) return this.on.name(named[1]);
    const lat = this.latAt(y), lon = this.lonAt(x);
    if (Math.abs(lat) <= 90 && Math.abs(lon) <= 180) this.on.tap({ lat, lon }, Math.min(FINGER / this.scale, FARTHEST_CITY));
  }
}
