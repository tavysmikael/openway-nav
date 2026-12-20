import { createHash } from "node:crypto";
import { defineConfig } from "vite";

const routing = {
  "/valhalla": {
    target: process.env.OPENWAY_VALHALLA || "https://valhalla1.openstreetmap.de",
    changeOrigin: true,
    rewrite: path => path.replace(/^\/valhalla/, ""),
  },
};

export default defineConfig({
  server: { proxy: routing },
  preview: { proxy: routing },
  plugins: [{
    name: "openway-offline-shell",
    generateBundle(_options, bundle) {
      const assets = Object.keys(bundle).filter(name => name.startsWith("assets/")).sort();
      const key = createHash("sha256").update(`shell-v2|${assets.join("|")}`).digest("hex").slice(0, 16);
      this.emitFile({ type: "asset", fileName: "sw.js", source: `
const cacheName = "openway-shell-${key}";
const index = new URL("index.html", self.registration.scope).href;
const assets = ${JSON.stringify(assets)}.map(path => new URL(path, self.registration.scope).href);
self.addEventListener("install", event => {
  event.waitUntil(caches.open(cacheName).then(cache => cache.addAll([index, ...assets])));
});
self.addEventListener("activate", event => {
  event.waitUntil((async () => {
    for (const key of await caches.keys()) {
      if (key.startsWith("openway-shell-") && key !== cacheName) await caches.delete(key);
    }
    await self.clients.claim();
  })());
});
self.addEventListener("fetch", event => {
  const request = event.request;
  if (request.method !== "GET" || !request.url.startsWith(self.registration.scope)) return;
  if (request.mode === "navigate") {
    event.respondWith(fetch(request).catch(async () => (await caches.match(index)) || Response.error()));
  } else if (assets.includes(request.url)) {
    event.respondWith(caches.match(request.url, { ignoreVary: true }).then(cached => cached || fetch(request)));
  }
});
` });
    },
  }],
});
