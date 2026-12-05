(function(){
 const me=document.currentScript.src,base=me.slice(0,me.lastIndexOf('/')+1);
 if('serviceWorker'in navigator&&location.protocol!=='file:')addEventListener('load',()=>navigator.serviceWorker.register(base+'sw.js').catch(()=>{}));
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
