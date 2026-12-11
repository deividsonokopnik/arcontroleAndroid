// Service worker do Ar Controle: permite abrir o app da tela inicial mesmo sem conexão
// (mostra a última versão da página). A API nunca é guardada em cache.
"use strict";
const CACHE = "arcontrole-v2";
const SHELL = ["./", "manifest.webmanifest", "icon-192.png", "icon-512.png", "icon-maskable-512.png", "favicon.png"];

self.addEventListener("install", (ev) => {
  ev.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).catch(() => {}).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (ev) => {
  ev.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (ev) => {
  const req = ev.request;
  if (req.method !== "GET") return;
  const url = new URL(req.url);
  if (url.origin !== location.origin || url.pathname.includes("/api/")) return; // API: sempre na rede

  if (req.mode === "navigate") {
    // Página: tenta a rede primeiro (pega atualizações); sem rede, usa a cópia guardada.
    ev.respondWith(
      fetch(req).then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put("./", copy));
        }
        return res;
      }).catch(() => caches.match("./"))
    );
    return;
  }
  // Ícones e manifesto: cache primeiro.
  ev.respondWith(caches.match(req).then((hit) => hit || fetch(req)));
});
