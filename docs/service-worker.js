// Keeps a copy of the app in the browser, so that it opens without internet. Change VERSION whenever a file changes.
const VERSION = 'ahilla-1.0';
const FILES = [
  './', 'css/app.css', 'fonts/amiri.ttf', 'manifest.webmanifest', 'icons/icon.svg', 'icons/icon-192.png',
  'data/cities.json',
  'data/month-starts.json',
  'data/spots.json',
  'data/world.json',
  'js/app.js',
  'js/cities.js',
  'js/evenings.js',
  'js/facts.js',
  'js/hijri.js',
  'js/icons.js',
  'js/map-painter.js',
  'js/map-view.js',
  'js/moon-series.js',
  'js/other-places.js',
  'js/pages/calendar-pages.js',
  'js/pages/compare.js',
  'js/pages/guide.js',
  'js/pages/home.js',
  'js/pages/log.js',
  'js/pages/map.js',
  'js/pages/more.js',
  'js/pages/places.js',
  'js/pages/tonight.js',
  'js/pages/ways.js',
  'js/pictures.js',
  'js/sky.js',
  'js/store.js',
  'js/strings.js',
  'js/text.js',
  'js/ui.js',
  'js/viewing.js',
  'js/visibility-map.js',
  'js/weather.js',
  'js/web-strings.js',
  'js/worker.js',
  'js/zones.js',
];

self.addEventListener('install', event => {
  event.waitUntil(caches.open(VERSION).then(cache => cache.addAll(FILES.map(file => new Request(file, { cache: 'reload' }))))
    .then(() => self.skipWaiting()));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys()
    .then(names => Promise.all(names.filter(name => name.startsWith('ahilla-') && name !== VERSION).map(name => caches.delete(name))))
    .then(() => self.clients.claim()));
});
self.addEventListener('fetch', event => {
  // The month starts and the weather come from other addresses, and always go to the internet.
  if (event.request.method !== 'GET' || new URL(event.request.url).origin !== location.origin) return;
  event.respondWith(caches.open(VERSION).then(async cache =>
    await cache.match(event.request, { ignoreSearch: true }) ?? fetch(event.request)));
});
