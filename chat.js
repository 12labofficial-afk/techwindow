/* Tech Window — live chat / help widget for customers (Supabase realtime + polling fallback). */
(function(){
 if(!window.TW||!TW.configured||window.__twChat)return;window.__twChat=1;
 const sb=TW.sb,E=TW.esc;
 const S={open:false,thread:null,msgs:[],unread:0,ch:null,poll:null,sending:false};
 const $=s=>box.querySelector(s);
 const fab=document.createElement('button');fab.className='chat-fab';fab.setAttribute('aria-label','Live chat — help & support');
 fab.innerHTML='<svg viewBox="0 0 24 24"><path d="M21 12a8 8 0 01-11.6 7.1L4 20l1-4.6A8 8 0 1121 12z"/></svg><span class="chat-lbl">Help</span><b class="chat-dot" hidden></b>';
 const box=document.createElement('div');box.className='chat-box';box.hidden=true;box.setAttribute('role','dialog');box.setAttribute('aria-label','Live chat');
 box.innerHTML='<div class="chat-hd"><div class="tw">TW</div><div><b>Tech Window Support</b><small>Ask us anything — we reply here</small></div><button class="chat-bell" id="twcBell" aria-label="Reply alerts" title="Reply alerts" hidden><svg viewBox="0 0 24 24"><path d="M6 8a6 6 0 0112 0c0 7 3 8 3 8H3s3-1 3-8M10 21a2 2 0 004 0"/></svg></button><button class="chat-x" aria-label="Close chat">×</button></div>'
  +'<div class="chat-ask" id="twcAsk" hidden></div>'
  +'<div class="chat-msgs" id="twcMsgs" aria-live="polite"></div>'
  +'<form class="chat-form"><input id="twcIn" maxlength="1000" autocomplete="off" placeholder="Type your message…" aria-label="Message"><button class="chat-send" aria-label="Send"><svg viewBox="0 0 24 24"><path d="M3 11l18-8-8 18-2-8z"/></svg></button></form>';
 document.body.appendChild(fab);document.body.appendChild(box);
 const dot=fab.querySelector('.chat-dot');
 const fmt=t=>{try{return new Date(t).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'})}catch(e){return ''}};


 /* ---- reply alerts (Web Push) for the customer ---- */
 const u8=b=>{const p='='.repeat((4-b.length%4)%4),r=atob((b+p).replace(/-/g,'+').replace(/_/g,'/'));return Uint8Array.from(r,c=>c.charCodeAt(0))};
 const pushOK=()=>'serviceWorker' in navigator&&'PushManager' in window&&'Notification' in window;
 const ios=/iphone|ipad|ipod/i.test(navigator.userAgent),standalone=matchMedia('(display-mode: standalone)').matches||navigator.standalone;
 const SWURL=TW.base+'sw.js';
 async function swReg(){let r=await navigator.serviceWorker.getRegistration(TW.base);if(!r)r=await navigator.serviceWorker.register(SWURL,{scope:TW.base});await navigator.serviceWorker.ready;return r}
 async function curSub(){try{if(!pushOK())return null;const r=await navigator.serviceWorker.getRegistration(TW.base);return r?await r.pushManager.getSubscription():null}catch(e){return null}}
 async function enablePush(){
  const perm=await Notification.requestPermission();
  if(perm!=='granted'){TW.toast(perm==='denied'?'Notifications are blocked in your browser settings':'Permission not granted');return false}
  const reg=await swReg();
  const c=await sb.functions.invoke('chat-notify',{body:{action:'init'}});
  if(c.error||!c.data||!c.data.public_key)throw new Error((c.data&&c.data.error)||'Could not enable alerts right now');
  let sub=await reg.pushManager.getSubscription();
  try{if(!sub)sub=await reg.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:u8(c.data.public_key)})}
  catch(e){if(sub)await sub.unsubscribe();sub=await reg.pushManager.subscribe({userVisibleOnly:true,applicationServerKey:u8(c.data.public_key)})}
  const j=sub.toJSON();const {error}=await sb.rpc('save_push_sub',{p_endpoint:j.endpoint,p_p256dh:j.keys.p256dh,p_auth:j.keys.auth});if(error)throw error;
  localStorage.tw_pushask='done';return true}
 async function disablePush(){const s=await curSub();if(s){await sb.rpc('delete_push_sub',{p_endpoint:s.endpoint});await s.unsubscribe()}}
 async function pushUI(){
  const bell=$('#twcBell'),ask=$('#twcAsk');
  if(!pushOK()){bell.hidden=true;
   if(ios&&!standalone&&!localStorage.tw_pushask){ask.hidden=false;ask.innerHTML='<span>🔔 iPhone par reply alerts ke liye site ko <b>Share → Add to Home Screen</b> karein.</span><button class="chat-askx" aria-label="Dismiss">×</button>';ask.querySelector('.chat-askx').onclick=()=>{localStorage.tw_pushask='x';ask.hidden=true}}
   else ask.hidden=true;return}
  const on=Notification.permission==='granted'&&!!(await curSub());
  bell.hidden=false;bell.classList.toggle('on',on);bell.title=on?'Reply alerts are ON (tap to turn off)':'Turn on reply alerts';bell.setAttribute('aria-pressed',on?'true':'false');
  const show=!on&&Notification.permission==='default'&&S.msgs.some(m=>m.sender==='user')&&!localStorage.tw_pushask;
  ask.hidden=!show;
  if(show){ask.innerHTML='<span>🔔 Reply aate hi alert chahiye — chat band hone par bhi?</span><button class="chat-askgo">Turn on</button><button class="chat-askx" aria-label="Dismiss">×</button>';
   ask.querySelector('.chat-askgo').onclick=async()=>{try{if(await enablePush())TW.toast('Reply alerts ON ✓')}catch(e){TW.toast(e.message||'Could not enable alerts')}pushUI()};
   ask.querySelector('.chat-askx').onclick=()=>{localStorage.tw_pushask='x';ask.hidden=true}}
 }
 $('#twcBell').onclick=async()=>{const b=$('#twcBell');b.disabled=true;try{if(b.classList.contains('on')){await disablePush();TW.toast('Reply alerts turned off')}else if(await enablePush())TW.toast('Reply alerts ON ✓')}catch(e){TW.toast(e.message||'Could not change alerts')}b.disabled=false;pushUI()};
 async function refreshSub(){try{if(pushOK()&&Notification.permission==='granted'&&TW.user){const s=await curSub();if(s){const j=s.toJSON();sb.rpc('save_push_sub',{p_endpoint:j.endpoint,p_p256dh:j.keys.p256dh,p_auth:j.keys.auth}).then(()=>{},()=>{})}}}catch(e){}}

 function render(){
  const el=$('#twcMsgs'),near=el.scrollHeight-el.scrollTop-el.clientHeight<80||!el.children.length;
  const hi='<div class="cm adm"><p>Hi! 👋 Kaise help kar sakte hain? Apna sawal likhiye, hum yahin reply karenge.</p></div>';
  el.innerHTML=hi+S.msgs.map(m=>`<div class="cm ${m.sender==='admin'?'adm':'me'}${m.tmp?' tmp':''}"><p>${E(m.body)}</p><small>${m.fail?'Failed — tap send to retry':fmt(m.created_at)}</small></div>`).join('');
  if(near)el.scrollTop=el.scrollHeight;
  if(S.open)pushUI();
 }
 function badge(){dot.hidden=!S.unread;dot.textContent=S.unread>9?'9+':S.unread}
 async function loadThread(){
  const {data}=await sb.from('chat_threads').select('id,unread_user').eq('user_id',TW.user.id).maybeSingle();
  S.thread=data?data.id:null;return data}
 async function loadMsgs(){
  if(!S.thread){const t=await loadThread();if(!t)return}
  const {data,error}=await sb.from('chat_messages').select('id,sender,body,created_at').eq('thread_id',S.thread).order('created_at').limit(300);
  if(error)return;
  const keep=S.msgs.filter(m=>m.tmp||m.fail);
  const sig=x=>x.map(m=>m.id).join();
  if(sig(data)!==sig(S.msgs.filter(m=>!m.tmp&&!m.fail))||keep.length){S.msgs=data.concat(keep);render()}
 }
 const markRead=()=>{if(S.thread&&S.unread){S.unread=0;badge();sb.rpc('chat_mark_read',{p_thread:S.thread}).then(()=>{},()=>{})}};
 function add(m){
  if(S.msgs.some(x=>x.id===m.id))return;
  S.msgs=S.msgs.filter(x=>!(x.tmp&&x.body===m.body&&m.sender==='user'));S.msgs.push(m);render();
  if(m.sender==='admin'){if(S.open){S.unread=1;markRead()}else{S.unread++;badge();TW.toast('💬 New reply from Tech Window support')}}
 }
 function listen(){
  if(S.ch||!TW.user)return;
  try{S.ch=sb.channel('tw-chat-'+TW.user.id).on('postgres_changes',{event:'INSERT',schema:'public',table:'chat_messages'},p=>{
    const m=p.new;if(!m)return;if(!S.thread)loadThread().then(()=>{if(S.thread===m.thread_id)add(m)});else if(m.thread_id===S.thread)add(m)}).subscribe()}catch(e){}
 }
 async function open(){
  if(!TW.configured)return;
  await TW.ready;
  if(!TW.user)return TW.loginModal('Login with Google to chat with our support team.');
  S.open=true;box.hidden=false;fab.classList.add('on');document.documentElement.classList.add('chat-open');
  render();listen();
  try{await loadMsgs();const t=S.thread;if(t)markRead();render()}catch(e){}
  clearInterval(S.poll);S.poll=setInterval(()=>{if(S.open&&!document.hidden)loadMsgs().catch(()=>{})},6000);
  setTimeout(()=>{const i=$('#twcIn');if(i&&matchMedia('(min-width:821px)').matches)i.focus()},50);
 }
 function close(){S.open=false;box.hidden=true;fab.classList.remove('on');document.documentElement.classList.remove('chat-open');clearInterval(S.poll)}
 async function send(text){
  if(S.sending)return;S.sending=true;
  const tmp={id:'tmp'+Date.now(),sender:'user',body:text,created_at:new Date().toISOString(),tmp:true};
  S.msgs=S.msgs.filter(m=>!m.fail);S.msgs.push(tmp);render();
  try{
   const {data,error}=await sb.rpc('chat_send',{p_body:text});if(error)throw error;
   tmp.tmp=false;tmp.id=data;if(!S.thread)await loadThread();
   S.msgs=S.msgs.filter(m=>m!==tmp);if(!S.msgs.some(m=>m.id===data))S.msgs.push(tmp);render();
   sb.functions.invoke('chat-notify',{body:{action:'message',message_id:data}}).catch(()=>{});
  }catch(e){tmp.tmp=false;tmp.fail=true;render();TW.toast(e.message||'Message failed');const i=$('#twcIn');i.value=text}
  finally{S.sending=false}
 }
 fab.onclick=()=>S.open?close():open();
 $('.chat-x').onclick=close;
 box.querySelector('form').onsubmit=e=>{e.preventDefault();const i=$('#twcIn'),v=i.value.trim();if(!v)return;i.value='';send(v)};
 document.addEventListener('keydown',e=>{if(e.key==='Escape'&&S.open)close()});
 // after login / page load: show unread badge + listen for replies
 async function boot(){
  if(!TW.user){close();S.thread=null;S.msgs=[];S.unread=0;badge();if(S.ch){try{sb.removeChannel(S.ch)}catch(e){}S.ch=null}return}
  try{const t=await loadThread();if(t&&t.unread_user){S.unread=t.unread_user;badge()}}catch(e){}
  listen();refreshSub();
 }
 TW.ready.then(async()=>{await boot();if(/[?&]chat=1\b/.test(location.search))open()});TW.onChange(boot);
 TW.openChat=open;
})();
