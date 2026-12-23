(function(){
 const me=document.currentScript.src,base=me.slice(0,me.lastIndexOf('/')+1);
 /* Cache fix: when a new site version activates (new sw.js), reload every open tab once so it
    picks up the fresh HTML/CSS/JS right away, instead of showing stale cached content (e.g. icons
    missing in the header) until the user does a manual hard refresh. */
 if('serviceWorker'in navigator&&location.protocol!=='file:'){
  // Only a RETURNING visit already has a controller; a brand-new visit does not, and would
  // otherwise see one needless extra reload the moment the first service worker claims it.
  const hadController=!!navigator.serviceWorker.controller;
  addEventListener('load',()=>navigator.serviceWorker.register(base+'sw.js').then(reg=>{
   // Browsers only auto-check an installed PWA's sw.js for changes at most once every ~24h, which is
   // why a device that mostly reopens an already-installed app (never a fresh browser navigation) can
   // stay stuck on a very old version indefinitely. Force an immediate check every time the app opens
   // or comes back to the foreground, instead of waiting for that throttle.
   reg.update().catch(()=>{});
   document.addEventListener('visibilitychange',()=>{if(!document.hidden)reg.update().catch(()=>{})});
   addEventListener('focus',()=>reg.update().catch(()=>{}));
  }).catch(()=>{}));
  // sw.js already self.skipWaiting()s + clients.claim()s on every update, so a new version takes
  // over immediately — reload once so the page's own HTML/CSS/JS (not just the SW) is the fresh one
  // too. This is the fix for icons/styles sometimes missing on devices stuck on an old cached version.
  if(hadController){
   let reloaded=false;
   navigator.serviceWorker.addEventListener('controllerchange',()=>{if(reloaded)return;reloaded=true;location.reload()});
  }
 }
 // install prompt
 const KEY='tw_install_dismissed',standalone=matchMedia('(display-mode: standalone)').matches||navigator.standalone;
 const box=document.createElement('div');box.className='install';box.hidden=true;
 box.innerHTML='<div class="tw">TW</div><p><b>Install Tech Window</b><span id="twIns">Get the app on your home screen.</span></p><button class="btn-y" id="twGo">Install</button><button class="xx" aria-label="Close">×</button>';
 document.body.appendChild(box);
 const hide=()=>{box.hidden=true;localStorage[KEY]=Date.now()};
 box.querySelector('.xx').onclick=hide;
 const recent=()=>Date.now()-(+localStorage[KEY]||0)<7*864e5;
 let ev;
 addEventListener('beforeinstallprompt',e=>{e.preventDefault();ev=e;if(!standalone&&!recent())setTimeout(()=>box.hidden=false,2500)});
 box.querySelector('#twGo').onclick=async()=>{if(ev){ev.prompt();await ev.userChoice;ev=null;hide()}else hide()};
 const ios=/iphone|ipad|ipod/i.test(navigator.userAgent)&&!navigator.standalone;
 if(ios&&!standalone&&!recent()){box.querySelector('#twIns').textContent='Tap Share, then “Add to Home Screen”.';box.querySelector('#twGo').textContent='OK';setTimeout(()=>box.hidden=false,3000)}
 addEventListener('appinstalled',()=>box.hidden=true);
})();
