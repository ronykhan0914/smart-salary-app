const CACHE = 'smart-salary-final-20261114-r5';
const ASSETS = ['./','./index.html','./manifest.webmanifest','./api-config.js','./icon-192.png','./icon-512.png','./Ronykhan_Salaryapp_launcher_2.png','./Ronykhan_Salaryapp_launcher_1.png','./allahu-akbar.mp3'];
self.addEventListener('message',e=>{if(e.data&&e.data.type==='SKIP_WAITING')self.skipWaiting()});
self.addEventListener('install',e=>{e.waitUntil(caches.open(CACHE).then(c=>c.addAll(ASSETS)).then(()=>undefined))});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(k=>k!==CACHE).map(k=>caches.delete(k)))).then(()=>self.clients.claim()))});
self.addEventListener('fetch',e=>{const req=e.request;if(req.method!=='GET')return;const path=new URL(req.url).pathname;if(req.headers.has('range')||/\.(mp3|wav|ogg|m4a|mp4)$/i.test(path))return;e.respondWith(fetch(req).then(res=>{if(res.ok&&res.status===200){const copy=res.clone();caches.open(CACHE).then(c=>c.put(req,copy))}return res}).catch(()=>caches.match(req).then(hit=>hit||caches.match('./index.html'))))});
