// Service Worker: macht die Seite installierbar und nimmt geteilte Bilder entgegen.
const SHARE_CACHE = "geteilt";

self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (event.request.method === "POST" && url.pathname.endsWith("/share")) {
    event.respondWith(handleShare(event.request));
  }
});

async function handleShare(request) {
  const base = new URL("./", self.registration.scope);
  try {
    const form = await request.formData();
    const file = form.get("image");
    if (file && typeof file !== "string") {
      const cache = await caches.open(SHARE_CACHE);
      await cache.put(
        new URL("geteiltes-bild", base).href,
        new Response(file, { headers: { "content-type": file.type || "image/jpeg" } })
      );
      return Response.redirect(new URL("./?geteilt=1", base).href, 303);
    }
  } catch (e) {
    // fällt unten durch
  }
  return Response.redirect(base.href, 303);
}
