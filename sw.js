// YaMousahil Service Worker - offline cache + in-app updates
const VERSION = '2.4.4';
const CACHE = 'yamousahil-' + VERSION;
const SHELL = [
  './',
  'index.html',
  'manifest.webmanifest',
  'Logo.png',
  'pattern-star.svg',
  'assets/icons/icon-192.png',
  'assets/icons/icon-512.png',
  'assets/data/quran-index.json',
  'assets/data/fm6oa-times.json',
  'assets/data/habous/2026-12.json',
  'assets/vendor/adhan.umd.min.js'
];

self.addEventListener('install', function (event) {
  self.skipWaiting();
  event.waitUntil(
    caches.open(CACHE).then(function (cache) {
      return Promise.all(SHELL.map(function (u) {
        return cache.add(u).catch(function () { return null; });
      }));
    })
  );
});

self.addEventListener('activate', function (event) {
  event.waitUntil(
    caches.keys().then(function (keys) {
      return Promise.all(keys.map(function (k) {
        if (k.indexOf('yamousahil-') === 0 && k !== CACHE) return caches.delete(k);
      }));
    }).then(function () { return self.clients.claim(); })
      .then(function () {
        return self.clients.matchAll({ type: 'window' }).then(function (cls) {
          cls.forEach(function (c) { c.postMessage({ type: 'YM_NEW_VERSION', version: VERSION }); });
        });
      })
  );
});

self.addEventListener('message', function (event) {
  if (event.data === 'SKIP_WAITING') self.skipWaiting();
});

self.addEventListener('fetch', function (event) {
  const req = event.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);

  // Never cache live APIs or streams
  if (/open-meteo|er-api|gold-api|alquran\.cloud|mp3quran|overpass|nominatim|\.m3u8|youtube|googlevideo/.test(url.href)) return;

  // version.json: always fresh, never cached
  if (url.origin === location.origin && /version\.json/.test(url.pathname)) {
    event.respondWith(fetch(req));
    return;
  }

  // Navigations + index.html: network-first so updates arrive immediately
  if (req.mode === 'navigate' || (url.origin === location.origin && /(^|\/)index\.html$/.test(url.pathname))) {
    event.respondWith(
      fetch(req).then(function (res) {
        const copy = res.clone();
        caches.open(CACHE).then(function (c) { c.put(req, copy); });
        return res;
      }).catch(function () {
        return caches.match(req).then(function (m) { return m || caches.match('index.html'); });
      })
    );
    return;
  }

  // App data JSON: network-first, fall back to cache
  if (url.origin === location.origin && /assets\/data\/.*\.json/.test(url.pathname)) {
    event.respondWith(
      fetch(req).then(function (res) {
        const copy = res.clone();
        caches.open(CACHE).then(function (c) { c.put(req, copy); });
        return res;
      }).catch(function () { return caches.match(req); })
    );
    return;
  }

  // Same-origin + CDN libs/fonts/images: cache-first, then network (and cache it)
  event.respondWith(
    caches.match(req).then(function (hit) {
      if (hit) return hit;
      return fetch(req).then(function (res) {
        if (res && (res.status === 200 || res.type === 'opaque')) {
          const copy = res.clone();
          caches.open(CACHE).then(function (c) { c.put(req, copy); });
        }
        return res;
      }).catch(function () {
        if (req.mode === 'navigate') return caches.match('index.html');
      });
    })
  );
});

self.addEventListener('notificationclick', function (event) {
  event.notification.close();
  event.waitUntil((async function () {
    const all = await clients.matchAll({ type: 'window', includeUncontrolled: true });
    for (const c of all) {
      if ('focus' in c) { try { await c.focus(); return; } catch (e) {} }
    }
    if (clients.openWindow) {
      try { await clients.openWindow('./'); } catch (e) {}
    }
  })());
});
