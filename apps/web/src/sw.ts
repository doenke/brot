/// <reference lib="webworker" />
export {};
// Network first for everything: after a deploy the new HTML and new scripts always arrive together.
// The cache is only used offline or when the network takes longer than 4 s.
declare const self: ServiceWorkerGlobalScope & { __WB_MANIFEST: (string | { url: string })[] };

const VERSION = '__VERSION__';
const CACHE = `brot-${VERSION}`;
const TIMEOUT_MS = 4000;
const PRECACHE = self.__WB_MANIFEST.map((e) => (typeof e === 'string' ? e : e.url)).map((u) => (u.startsWith('/') ? u : `/${u}`));

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches
      .open(CACHE)
      .then((c) => c.addAll(['/', ...PRECACHE.filter((u) => u !== '/index.html')]))
      .then(() => self.skipWaiting()),
  );
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) => Promise.all(keys.filter((k) => k.startsWith('brot-') && k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  );
});

/** API calls, login and the health check are never cached. */
const NEVER = /^\/(api|auth|healthz)(\/|$)/;

self.addEventListener('fetch', (event) => {
  const req = event.request;
  const url = new URL(req.url);
  if (req.method !== 'GET' || url.origin !== self.location.origin || NEVER.test(url.pathname)) return;
  event.respondWith(networkFirst(req));
});

async function networkFirst(req: Request): Promise<Response> {
  const cache = await caches.open(CACHE);
  const network = fetch(req).then((res) => {
    if (res.ok && res.type === 'basic') void cache.put(req, res.clone());
    return res;
  });
  const timeout = new Promise<undefined>((resolve) => setTimeout(() => resolve(undefined), TIMEOUT_MS));
  try {
    const res = await Promise.race([network, timeout]);
    if (res) return res;
  } catch {
    // offline: fall through to the cache
  }
  const cached = (await cache.match(req)) ?? (req.mode === 'navigate' ? await cache.match('/') : undefined);
  return cached ?? network;
}
