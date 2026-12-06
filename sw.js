// نقطة انتقال: تنظيف الكاش القديم ثم تمرير كل الطلبات للشبكة (الموقع انتقل إلى yamousahil.pages.dev)
self.addEventListener('install', function (e) { self.skipWaiting(); });
self.addEventListener('activate', function (e) {
  e.waitUntil(
    caches.keys().then(function (ks) { return Promise.all(ks.map(function (k) { return caches.delete(k); })); })
      .then(function () { return self.clients.claim(); })
      .then(function () { return self.registration.unregister(); })
  );
});
