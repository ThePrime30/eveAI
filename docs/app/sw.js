/* NymAsk web: caches the app shell only so it opens fast and offline. API calls (another origin) are never
   intercepted or cached. Bump VERSION when the shell changes. */
const VERSION = "eveai-shell-v4";
const SHELL = [
  "./",
  "index.html",
  "app.css",
  "app.js",
  "md.js",
  "manifest.webmanifest",
  "icons/icon-192.png",
  "icons/icon-512.png",
  "icons/apple-touch-icon.png",
  "icons/favicon-32.png",
  "icons/favicon.svg",
  "../assets/fonts/inter-latin.woff2",
];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(VERSION).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k.startsWith("eveai-shell-") && k !== VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

self.addEventListener("fetch", (e) => {
  const req = e.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  // Only same-origin shell files; everything else (the NymAsk API, links) goes straight to the network.
  if (url.origin !== self.location.origin) return;
  const shellPath = SHELL.some((p) => new URL(p, self.registration.scope).pathname === url.pathname);
  if (!shellPath) return;
  if (req.mode === "navigate") {
    // Network first for the page so updates arrive; cached copy when offline.
    e.respondWith(
      fetch(req).then((r) => {
        if (r.ok) { const copy = r.clone(); caches.open(VERSION).then((c) => c.put("./", copy)); }
        return r;
      }).catch(() => caches.match("./").then((r) => r || caches.match("index.html"))),
    );
    return;
  }
  // Stale-while-revalidate for static shell files.
  e.respondWith(
    caches.match(req).then((cached) => {
      const net = fetch(req).then((r) => {
        if (r.ok) { const copy = r.clone(); caches.open(VERSION).then((c) => c.put(req, copy)); }
        return r;
      }).catch(() => cached);
      return cached || net;
    }),
  );
});
