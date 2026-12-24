// Works out maps with a few workers together. A newer question makes an older one stop.
import { UNKNOWN, WORLD, WORLD_STEP, gridOf } from './visibility-map.js';

const recent = new Map(), MOST_RECENT = 6;
let workers = [], current = null;

/** Gives { grid, squares }, or null if another map was asked for in the meantime. */
export function paintMap(date, model, area = WORLD, step = WORLD_STEP) {
  current?.stop();
  const key = area === WORLD ? `${date} ${model}` : null;
  if (recent.has(key)) return Promise.resolve(recent.get(key));
  const grid = gridOf(area, step), shares = Math.min(Math.max((navigator.hardwareConcurrency || 2) - 1, 1), 4);
  return new Promise((resolve, reject) => {
    const squares = new Uint8Array(grid.columns * grid.rows).fill(UNKNOWN);
    let left = shares;
    const question = current = {
      stop() {
        // A worker can't be interrupted, so those that are still busy are replaced.
        workers.forEach(worker => worker.terminate());
        workers = [];
        current = null;
        resolve(null);
      },
    };
    while (workers.length < shares) workers.push(new Worker(new URL('./worker.js', import.meta.url), { type: 'module' }));
    workers.slice(0, shares).forEach((worker, share) => {
      worker.onerror = event => {
        if (current !== question) return;
        // Whichever is settled first counts, so this must come before stop().
        reject(new Error(event.message || 'The worker could not start'));
        question.stop();
      };
      worker.onmessage = ({ data }) => {
        if (current !== question) return;
        for (let i = 0; i < squares.length; i++) if (data.squares[i] < squares[i]) squares[i] = data.squares[i];
        if (--left) return;
        current = null;
        const map = { grid, squares };
        if (key) {
          recent.set(key, map);
          if (recent.size > MOST_RECENT) recent.delete(recent.keys().next().value);
        }
        resolve(map);
      };
      worker.postMessage({ date, model, grid, share, shares });
    });
  });
}
export const stopPainting = () => current?.stop();
