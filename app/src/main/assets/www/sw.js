const C='ghiras-v9';
self.addEventListener('install',e=>e.waitUntil(caches.open(C).then(c=>c.addAll(['./','data.js','assets/4632a4510f.woff2','assets/ff63377f76.woff2','assets/4c6077b0c9.woff2','assets/377469bcc5.woff2','assets/1e6e713d34.woff2','assets/06466eadad.webp','assets/810ac1af70.webp','assets/9e75540c3c.webp','manifest.webmanifest','icon-192.png','icon-512.png'])).then(()=>skipWaiting())));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(n=>n!==C).map(n=>caches.delete(n)))).then(()=>clients.claim())));
// يعرض النسخة المحفوظة فورًا ويجلب التحديث في الخلفية. الصوت والإحصائيات من الشبكة مباشرة
self.addEventListener('fetch',e=>{const q=e.request;if(q.method!=='GET'||!q.url.startsWith(self.registration.scope))return;
e.respondWith(caches.open(C).then(c=>c.match(q).then(h=>{const n=fetch(q,{cache:'no-cache'}).then(r=>{if(r.ok)c.put(q,r.clone());return r});if(h){e.waitUntil(n.catch(()=>{}));return h}return n})))});
self.addEventListener('notificationclick',e=>{e.notification.close();e.waitUntil(clients.openWindow('./'))});
