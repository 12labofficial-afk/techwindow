const V='tw-v12',SHELL=['./','index.html','theme.css?v=12','tw.js?v=12','chat.js?v=12','seed.js?v=12','pwa.js?v=12','manifest.webmanifest','favicon.ico','icons/icon-192.png','icons/icon-512.png','icons/logo-emblem.png'];
self.addEventListener('install',e=>{e.waitUntil(caches.open(V).then(c=>c.addAll(SHELL)).then(()=>self.skipWaiting()))});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(k=>Promise.all(k.filter(x=>x!==V).map(x=>caches.delete(x)))).then(()=>self.clients.claim()))});
self.addEventListener('fetch',e=>{
 const r=e.request;if(r.method!=='GET')return;const u=new URL(r.url);
 if(/googleapis\.com|youtube\.com|supabase\.(co|in)|accounts\.google\.com/.test(u.hostname))return; // live data & auth: never cache
 if(u.origin===location.origin){
  if(u.pathname.includes('/admin/')||u.pathname.endsWith('/config.js'))return; // always fresh
  e.respondWith(fetch(r).then(res=>{const cp=res.clone();caches.open(V).then(c=>c.put(r,cp));return res}).catch(()=>caches.match(r).then(m=>m||caches.match('index.html'))));
 }else if(r.destination==='image'){
  e.respondWith(caches.match(r).then(m=>m||fetch(r).then(res=>{const cp=res.clone();caches.open(V).then(c=>c.put(r,cp));return res}).catch(()=>m)));
 }
});

/* ---- Web Push (admin chat alerts) ---- */
self.addEventListener('push',e=>{
 let d={};try{d=e.data.json()}catch(_){d={title:'Tech Window',body:e.data?e.data.text():''}}
 e.waitUntil((async()=>{
  const cl=await self.clients.matchAll({type:'window',includeUncontrolled:true});
  const adm=d.aud==='admin';
  if(cl.some(c=>c.visibilityState==='visible'&&(adm?c.url.includes('/admin/'):!c.url.includes('/admin/'))))return; // user is already looking at the site/panel: in-page alert instead
  await self.registration.showNotification(d.title||'Tech Window',{body:d.body||'',icon:new URL('icons/icon-192.png',self.registration.scope).href,badge:new URL('icons/icon-192.png',self.registration.scope).href,tag:d.tag||'tw',renotify:true,data:{url:d.url||'/admin/#chat',aud:d.aud||'admin'}});
 })())});
self.addEventListener('notificationclick',e=>{
 e.notification.close();
 const u=new URL(String((e.notification.data&&e.notification.data.url)||'/admin/#chat').replace(/^\//,''),self.registration.scope).href;
 e.waitUntil(self.clients.matchAll({type:'window',includeUncontrolled:true}).then(cl=>{const adm=u.includes('/admin/'),c=cl.find(x=>adm?x.url.includes('/admin/'):!x.url.includes('/admin/'));if(c){c.focus();if(c.navigate)c.navigate(u);return c}return self.clients.openWindow(u)}))});
