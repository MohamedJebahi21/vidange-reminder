const CACHE = 'vidange-reminder-v3'
const SHELL = ['/', '/manifest.webmanifest', '/icon.svg', '/icon.png', '/icons/icon-192.png', '/icons/icon-512.png', '/icons/apple-touch-icon.png']
self.addEventListener('install', event => {
  event.waitUntil(caches.open(CACHE).then(cache => cache.addAll(SHELL)))
  self.skipWaiting()
})
self.addEventListener('activate', event => {
  event.waitUntil(Promise.all([self.clients.claim(), caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('vidange-reminder-') && key !== CACHE).map(key => caches.delete(key))))]))
})
self.addEventListener('fetch', event => {
  if (event.request.method !== 'GET' || new URL(event.request.url).origin !== self.location.origin) return
  const request = event.request
  event.respondWith((async () => {
    const cache = await caches.open(CACHE)
    if (request.mode === 'navigate') {
      try { const response = await fetch(request); if (response.ok) await cache.put('/', response.clone()); return response }
      catch { return (await cache.match('/')) || Response.error() }
    }
    const cached = await cache.match(request)
    if (cached) return cached
    try { const response = await fetch(request); if (response.ok) await cache.put(request, response.clone()); return response }
    catch { return Response.error() }
  })())
})
self.addEventListener('notificationclick', event => {
  event.notification.close()
  event.waitUntil(self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then(windows => windows.length ? windows[0].focus() : self.clients.openWindow('/')))
})
