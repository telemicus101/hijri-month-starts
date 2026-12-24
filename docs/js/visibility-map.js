// The zones of the world map, worked out square by square along their edges. Only the inside of a zone
// is filled in, where the corners and the middle of a block agree. The same as VisibilityMap.kt.
import { Crescent, modelNamed, outlookIndex } from './sky.js';

export const WORLD = { west: -180, south: -90, east: 180, north: 90 };
export const WORLD_STEP = 0.5;
const BLOCK = 8;
export const UNKNOWN = 255;

/** The whole squares that cover an area. */
export function gridOf(area, step) {
  const west = Math.floor(area.west / step) * step, north = Math.ceil(area.north / step) * step;
  const columns = Math.ceil((area.east - west) / step), rows = Math.ceil((north - area.south) / step);
  return { west, north, east: west + columns * step, south: north - rows * step, step, columns, rows };
}

/** Works out one share of the rows of blocks, so that several workers can do a map together. */
export function paintShare({ date, model: name, grid, share, shares }) {
  const { west, north, step, columns, rows } = grid, model = modelNamed(name);
  const squares = new Uint8Array(columns * rows).fill(UNKNOWN);

  function outlook(column, row) {
    const square = row * columns + column;
    if (squares[square] === UNKNOWN) {
      const p = { lat: north - (row + 0.5) * step, lon: west + (column + 0.5) * step, elev: 0 };
      squares[square] = outlookIndex(Crescent.on(date, p), model);
    }
    return squares[square];
  }

  function paint(left, top, right, bottom, isSure) {
    const first = outlook(left, top), a = outlook(right, top), b = outlook(left, bottom), c = outlook(right, bottom);
    if (right - left <= 1 && bottom - top <= 1) return;
    if (isSure && first === a && first === b && first === c) {
      for (let row = top; row <= bottom; row++) for (let column = left; column <= right; column++) {
        const square = row * columns + column;
        if (squares[square] === UNKNOWN) squares[square] = first;
      }
      return;
    }
    const x = (left + right) >> 1, y = (top + bottom) >> 1;
    paint(left, top, x, y, true);
    if (x < right) paint(x, top, right, y, true);
    if (y < bottom) paint(left, y, x, bottom, true);
    if (x < right && y < bottom) paint(x, y, right, bottom, true);
  }

  let index = 0;
  for (let top = 0; top < Math.max(rows - 1, 1); top += BLOCK) {
    if (index++ % shares !== share) continue;
    for (let left = 0; left < Math.max(columns - 1, 1); left += BLOCK) {
      const right = Math.min(left + BLOCK, columns - 1), bottom = Math.min(top + BLOCK, rows - 1);
      paint(left, top, right, bottom, outlook((left + right) >> 1, (top + bottom) >> 1) === outlook(left, top));
    }
  }
  return squares;
}
