// Măriți versiunea la fiecare modificare a aplicației, altfel telefoanele păstrează varianta veche.
const PREFIX = 'medicamente-';
const CACHE = PREFIX + '2';
const FISIERE = ['./', 'app.js', 'date.js', 'notite.js', 'stil.css', 'manifest.webmanifest', 'icoane/180.png', 'icoane/192.png', 'icoane/512.png'];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE)
    .then((c) => c.addAll(FISIERE.map((f) => new Request(f, { cache: 'reload' }))))
    .then(() => self.skipWaiting()));
});

self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys()
    .then((k) => Promise.all(k.filter((n) => n.startsWith(PREFIX) && n !== CACHE).map((n) => caches.delete(n))))
    .then(() => self.clients.claim()));
});

self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET' || !e.request.url.startsWith(self.registration.scope)) return;
  const cheie = e.request.mode === 'navigate' ? './' : e.request;
  e.respondWith(caches.open(CACHE).then((c) => c.match(cheie)).then((r) => r || fetch(e.request)));
});
