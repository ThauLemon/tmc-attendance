// Service worker: lưu sẵn trang, app.js và thư viện vẽ QR để mở được khi điện thoại mất mạng (Issue 1).
// Lời gọi /api/ luôn đi mạng thật, không bao giờ trả từ cache.
'use strict';

const CACHE = 'tmc-qr-v1';
const ASSETS = [
  './',
  './index.html',
  './app.js',
  'https://cdn.jsdelivr.net/npm/qrcode-generator@1.4.4/qrcode.js'
];

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(ASSETS)).then(() => self.skipWaiting()));
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()));
});

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== 'GET' || url.pathname.includes('/api/')) {
    return;
  }
  // Ưu tiên mạng để nhận bản mới; mất mạng thì dùng bản đã lưu.
  event.respondWith(
    fetch(event.request)
      .then((response) => {
        const copy = response.clone();
        caches.open(CACHE).then((cache) => cache.put(event.request, copy));
        return response;
      })
      .catch(() => caches.match(event.request, { ignoreSearch: true })));
});
