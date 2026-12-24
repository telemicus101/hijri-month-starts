// Does the long calculations away from the screen, so that it never stutters.
import { paintShare } from './visibility-map.js';

self.onmessage = ({ data }) => {
  const squares = paintShare(data);
  self.postMessage({ id: data.id, squares }, [squares.buffer]);
};
