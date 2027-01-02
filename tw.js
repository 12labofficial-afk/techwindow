/* Tech Window core: Supabase client, Google auth, data loaders, orders, shared UI (login/account). */
(function(){
const C=window.TW_CONFIG||{},SEED=window.TW_SEED||{products:[],testimonials:[],settings:{}};
const sb=(C.SUPABASE_URL&&C.SUPABASE_ANON_KEY&&window.supabase)?window.supabase.createClient(C.SUPABASE_URL,C.SUPABASE_ANON_KEY):null;
const me=document.currentScript.src,BASE=me.slice(0,me.lastIndexOf('/')+1);
const TW=window.TW={sb,configured:!!sb,user:null,profile:null,base:BASE,_l:[]};
const ls={get(k,d){try{return JSON.parse(localStorage['tw_'+k])}catch(e){return d}},set(k,v){try{localStorage['tw_'+k]=JSON.stringify(v)}catch(e){}}};

/* ---------- helpers ---------- */
TW.esc=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
TW.money=n=>'₹'+Number(n||0).toLocaleString('en-IN');
TW.ytId=u=>{u=String(u||'').trim();const m=u.match(/(?:youtu\.be\/|v=|embed\/|shorts\/|live\/)([\w-]{11})/);return m?m[1]:(/^[\w-]{11}$/.test(u)?u:'')};
TW.mapProduct=r=>({id:r.id,title:r.title,type:r.category||'General',label:r.label||'',desc:r.description||'',pts:r.points||[],img:r.image_url||'',orig:r.original_price>r.price?r.original_price:r.price,price:r.price,pop:r.popularity||0,isNew:!!r.is_new,active:r.is_active!==false,sort:r.sort_order||0});
TW.safeUrl=u=>/^https?:\/\//i.test(String(u||'').trim())?String(u).trim():'';
const within=(p,ms)=>Promise.race([p,new Promise((_,r)=>setTimeout(()=>r(new Error('timeout')),ms))]);
TW.toast=t=>{let e=document.getElementById('toast');if(!e){e=document.createElement('div');e.id='toast';e.className='toast';document.body.appendChild(e)}e.textContent=t;e.classList.add('on');clearTimeout(TW.toast.t);TW.toast.t=setTimeout(()=>e.classList.remove('on'),2200)};

/* ---------- appearance (Light / Dark / Use device setting) — same 3 modes as the Android app's
   Settings tab; persisted in localStorage, applied on every page via the same tiny script each
   page's <head> runs before anything paints, so there is no flash of the wrong theme. ---------- */
const THEME_KEY='tw_theme',mq=window.matchMedia&&matchMedia('(prefers-color-scheme: dark)');
TW.theme={
 get:()=>{try{return localStorage.getItem(THEME_KEY)||'system'}catch(e){return 'system'}},
 effective:m=>(m||TW.theme.get())==='dark'||((m||TW.theme.get())==='system'&&mq&&mq.matches)?'dark':'light',
 apply:()=>{document.documentElement.setAttribute('data-theme',TW.theme.effective());TW._themeIcon&&TW._themeIcon()},
 set:m=>{try{localStorage.setItem(THEME_KEY,m)}catch(e){}TW.theme.apply()}
};
mq&&mq.addEventListener&&mq.addEventListener('change',()=>{if(TW.theme.get()==='system')TW.theme.apply()});
TW.themeMenu=()=>{
 const cur=TW.theme.get();
 const row=(m,icon,label)=>`<button type="button" class="mi theme-row${cur===m?' on':''}" data-m="${m}">${icon}<span>${label}</span>${cur===m?'<b>✓</b>':''}</button>`;
 const sun='<svg viewBox="0 0 24 24" width="20" height="20"><circle cx="12" cy="12" r="4.5" fill="currentColor"/><g stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 2v3M12 19v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M2 12h3M19 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1"/></g></svg>';
 const moon='<svg viewBox="0 0 24 24" width="20" height="20"><path d="M20 14.5A8.5 8.5 0 1 1 9.5 4a7 7 0 0 0 10.5 10.5z" fill="currentColor"/></svg>';
 const dev='<svg viewBox="0 0 24 24" width="20" height="20"><rect x="7" y="2" width="10" height="20" rx="2" fill="none" stroke="currentColor" stroke-width="2"/><path d="M11 19h2" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>';
 const o=modal('<button class="x mdl-x" data-x aria-label="Close">×</button><h3 style="margin-bottom:14px">Appearance</h3>'
  +row('light',sun,'Light mode')+row('dark',moon,'Dark mode')+row('system',dev,'Use device setting'));
 o.querySelectorAll('[data-m]').forEach(b=>b.onclick=()=>{TW.theme.set(b.dataset.m);closeModal()});
};

/* ---------- auth (Google only) ---------- */
function accessBar(){
 const a=TW.profile&&TW.profile.access;let b=document.getElementById('twBan');
 if(!a||a==='active'){if(b)b.remove();return}
 if(!b){b=document.createElement('div');b.id='twBan';b.setAttribute('role','status');document.body.prepend(b)}
 b.className=a;b.innerHTML=(a==='banned'?'⛔ <b>Your account has been suspended.</b> You can\'t place orders or use chat.':'⚠️ <b>Your account is restricted.</b> Purchases are disabled.')+(TW.profile.access_reason?' Reason: '+TW.esc(TW.profile.access_reason):'')+' Contact support if you think this is a mistake.'}
TW.isAdmin=()=>!!TW.profile&&TW.profile.role==='admin';
TW.onChange=f=>TW._l.push(f);
async function loadProfile(){
 if(!sb||!TW.user){TW.profile=null;return}
 try{const {data}=await sb.from('profiles').select('*').eq('id',TW.user.id).maybeSingle();
  TW.profile=data||{id:TW.user.id,email:TW.user.email,role:'user',full_name:(TW.user.user_metadata||{}).full_name}}catch(e){TW.profile={id:TW.user.id,email:TW.user.email,role:'user'}}
}
/* Google's photo CDN (lh3.googleusercontent.com) gets silently blocked by many ad-blockers /
   privacy extensions, which is why avatars sometimes show blank. A client-side fetch can't fix
   this reliably — the same blocker that hides the <img> also blocks that fetch() in the visitor's
   own browser. So this calls a server-side edge function ("mirror-avatar") that downloads the
   Google photo itself and re-uploads it into our own public storage, once per user. */
async function mirrorAvatar(){
 try{
  if(!sb||!TW.user||!TW.profile)return;
  const cur=TW.profile.avatar_url||'';
  if(cur&&!/googleusercontent\.com/i.test(cur))return; // already mirrored, or no photo at all
  const key='avatar_mirrored_'+TW.user.id;
  if(ls.get(key))return;
  const {data:{session}}=await sb.auth.getSession();
  if(!session)return;
  const {data,error}=await sb.functions.invoke('mirror-avatar',{});
  if(error||!data||data.error||!data.avatar)return;
  TW.profile.avatar_url=data.avatar;
  ls.set(key,true);
  TW._l.forEach(f=>f());
 }catch(e){}
}

/* Lesson-video "lockbox": a lightweight, homemade AES-GCM layer — not real DRM, but it means
   the stored file in course-videos/R2 is useless on its own. Downloading the raw bytes (e.g. via
   the signed URL alone) no longer gets you a playable video; you also need the per-lesson key,
   which only ever comes down to someone whose own paid order/teacher-ownership passes RLS. It
   stops link-sharing and "save video" downloaders; it can't stop screen-recording (no browser can). */
TW.encryptVideo=async(arrayBuffer)=>{
 const key=await crypto.subtle.generateKey({name:'AES-GCM',length:256},true,['encrypt','decrypt']);
 const iv=crypto.getRandomValues(new Uint8Array(12));
 const cipher=await crypto.subtle.encrypt({name:'AES-GCM',iv},key,arrayBuffer);
 const raw=await crypto.subtle.exportKey('raw',key);
 const out=new Uint8Array(12+cipher.byteLength);
 out.set(iv,0);out.set(new Uint8Array(cipher),12);
 const keyB64=btoa(String.fromCharCode(...new Uint8Array(raw)));
 return {blob:new Blob([out],{type:'application/octet-stream'}),keyB64};
};
TW.decryptVideo=async(arrayBuffer,keyB64)=>{
 const raw=Uint8Array.from(atob(keyB64),c=>c.charCodeAt(0));
 const key=await crypto.subtle.importKey('raw',raw,{name:'AES-GCM'},false,['decrypt']);
 const bytes=new Uint8Array(arrayBuffer);
 const iv=bytes.slice(0,12),cipher=bytes.slice(12);
 const plain=await crypto.subtle.decrypt({name:'AES-GCM',iv},key,cipher);
 return new Blob([plain],{type:'video/mp4'});
};

TW.ready=(async()=>{
 if(!sb)return;
 try{const {data}=await within(sb.auth.getSession(),4000);TW.user=(data.session&&data.session.user)||null;await loadProfile();accessBar();mirrorAvatar()}catch(e){}
 try{const r=sessionStorage.tw_ret;if(r&&TW.user){sessionStorage.removeItem("tw_ret");const u=new URL(r);if(u.origin===location.origin&&u.href.split('#')[0]!==location.href.split('#')[0])location.replace(r)}}catch(e){}
 sb.auth.onAuthStateChange((ev,s)=>{setTimeout(async()=>{TW.user=(s&&s.user)||null;await loadProfile();accessBar();TW._l.forEach(f=>f());mirrorAvatar()},0)});
})();
TW.signIn=async()=>{
 if(!sb){TW.toast('Supabase connected nahi hai — config.js me URL & key bharo');return}
 // Always send Google back to the site ROOT (one URL to whitelist in Supabase), then return to the page the user was on.
 let root=location.origin+'/';try{const sc=[...document.scripts].find(x=>/(^|\/)tw\.js(\?|$)/.test(x.getAttribute('src')||''));if(sc)root=new URL('./',sc.src).href}catch(e){}
 try{sessionStorage.tw_ret=location.href.split('#')[0]}catch(e){}
 const {error}=await sb.auth.signInWithOAuth({provider:'google',options:{redirectTo:root}});
 if(error)TW.toast(error.message);
};
TW.signOut=async()=>{if(sb)await sb.auth.signOut();TW.user=null;TW.profile=null;TW._l.forEach(f=>f())};
/* permanently deletes the signed-in user's account (Play Store account-deletion requirement) — see supabase/functions/account-delete */
TW.deleteAccount=async()=>{
 if(!sb||!TW.user)throw new Error('Login first');
 const {data,error}=await sb.functions.invoke('account-delete',{});
 if(error){try{const j=await error.context.json();throw new Error(j&&j.error||error.message)}catch(e){throw new Error((e&&e.message)||'Could not delete account')}}
 if(data&&data.error)throw new Error(data.error);
 TW.user=null;TW.profile=null;TW._l.forEach(f=>f());
 return data};
TW.name=()=>{const p=TW.profile||{},m=(TW.user&&TW.user.user_metadata)||{};return p.full_name||m.full_name||m.name||(TW.user&&TW.user.email)||'User'};
TW.avatar=()=>{const p=TW.profile||{},m=(TW.user&&TW.user.user_metadata)||{};return p.avatar_url||m.avatar_url||m.picture||''};

/* ---------- data (DB first, cached copy / seed as fallback) ---------- */
async function load(key,fn,seed){
 if(!sb)return seed;
 try{const v=await within(fn(),6000);ls.set(key,v);return v}catch(e){return ls.get(key,seed)}
}
TW.products=()=>load('products',async()=>{
 const {data,error}=await sb.from('products').select('*').eq('is_active',true).neq('category','Seminar').order('sort_order').order('popularity',{ascending:false});
 if(error)throw error;return data.map(TW.mapProduct)},SEED.products);
/* ---------- Seminar (a single, special "product": category 'Seminar', hidden from the shop; shown as a big banner on the homepage when visible) ---------- */
TW.seminar=()=>load('seminar',async()=>{
 const {data,error}=await sb.from('products').select('*').eq('category','Seminar').eq('is_active',true).order('created_at',{ascending:false}).limit(1).maybeSingle();
 if(error)throw error;return data?TW.mapProduct(data):null},null);
TW.claimFree=async id=>{const {data,error}=await sb.rpc('claim_free',{p_id:id});if(error)throw error;return data};
TW.testimonials=()=>load('testi',async()=>{
 const {data,error}=await sb.from('testimonials').select('*').eq('is_active',true).order('sort_order');
 if(error)throw error;return data.map(r=>({id:r.id,name:r.name,source:r.source,text:r.body}))},SEED.testimonials);
TW.banners=()=>load('banners',async()=>{
 const {data,error}=await sb.from('banners').select('*').eq('is_active',true).order('sort_order').order('created_at');
 if(error)throw error;return data.map(r=>({id:r.id,img:r.image_url,link:r.link_url||'',title:r.title||''}))},[]);
/* ---------- homepage YouTube videos (Admin → Videos: 1 to many, shown as a player + picker strip) ---------- */
TW.videos=()=>load('videos',async()=>{
 const {data,error}=await sb.from('videos').select('*').eq('is_active',true).order('sort_order').order('created_at');
 if(error)throw error;return data.map(r=>({id:r.id,url:r.url,title:r.title||'',master:!!r.is_master})).filter(v=>TW.ytId(v.url))},[]);
/* ---------- partner channels strip (Admin → Partners: avatars that link out, shown/hidden via a single switch) ---------- */
TW.partners=()=>load('partners',async()=>{
 const {data,error}=await sb.from('partner_channels').select('*').eq('is_active',true).order('sort_order').order('created_at');
 if(error)throw error;return data.map(r=>({id:r.id,name:r.name||'',avatar:r.avatar_url||'',link:r.link_url||''}))},[]);
TW.settings=()=>load('settings',async()=>{
 const {data,error}=await sb.from('site_settings').select('*');if(error)throw error;
 const o={};data.forEach(r=>o[r.key]=r.value);return Object.assign({},SEED.settings,o)},SEED.settings);
/* ---------- recommended tools (Admin → Tools: a text + link + auto-fetched site logo, shown as a card on the home page) ---------- */
TW.recTools=()=>load('rectools',async()=>{
 const {data,error}=await sb.from('recommended_tools').select('*').eq('is_active',true).order('sort_order').order('created_at');
 if(error)throw error;return data.map(r=>({id:r.id,text:r.text||'',link:r.link_url||'',icon:r.icon_url||'',paid:!!r.is_paid,group:r.category||''}))},[]);

/* instant (synchronous) copy: last cached DB data, or the built-in demo data — pages paint this first, then refresh from the DB */
TW.cache={products:()=>ls.get('products',SEED.products),testi:()=>ls.get('testi',SEED.testimonials),banners:()=>ls.get('banners',[]),videos:()=>ls.get('videos',SEED.videos||[]),seminar:()=>ls.get('seminar',null),partners:()=>ls.get('partners',[]),recTools:()=>ls.get('rectools',[]),settings:()=>Object.assign({},SEED.settings,ls.get('settings',{}))};


/* ---------- community / social links (managed in Admin → Settings → Join our community) ---------- */
const SVG=b=>`<svg viewBox="0 0 24 24" aria-hidden="true">${b}</svg>`;
TW.SOCIALS=[
 {k:'whatsapp',name:'WhatsApp',cta:'Join group',color:'#25d366',ph:'WhatsApp group / channel invite link, or phone number',svg:SVG('<path d="M20 11.5A8 8 0 0 1 8.2 18.5L4 20l1.5-4A8 8 0 1 1 20 11.5z" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round"/><path d="M9 8.5c0 3 2.5 5.5 5.5 6l1.3-1.3-1.9-.9-.8.8c-1-.4-1.8-1.2-2.2-2.2l.8-.8-.9-1.9z" fill="currentColor"/>')},
 {k:'telegram',name:'Telegram',cta:'Join channel',color:'#229ed9',ph:'https://t.me/yourchannel (or @yourchannel)',svg:SVG('<path d="M21.5 4.5L2.8 11.7c-.8.3-.8 1.3 0 1.6l4.6 1.6 1.8 5.4c.2.6 1 .8 1.4.3l2.5-2.6 4.7 3.5c.5.4 1.2.1 1.4-.5l3.1-14.6c.2-.8-.5-1.5-1.3-1.2zM9 14l9-6-6.4 7z" fill="currentColor"/>')},
 {k:'instagram',name:'Instagram',cta:'Follow us',color:'linear-gradient(45deg,#f9a825,#e1306c 55%,#833ab4)',ph:'https://instagram.com/yourpage (or @yourpage)',svg:SVG('<rect x="3" y="3" width="18" height="18" rx="5" fill="none" stroke="currentColor" stroke-width="2"/><circle cx="12" cy="12" r="4" fill="none" stroke="currentColor" stroke-width="2"/><circle cx="17.2" cy="6.8" r="1.3" fill="currentColor"/>')},
 {k:'facebook',name:'Facebook',cta:'Follow us',color:'#1877f2',ph:'https://facebook.com/yourpage or group link',svg:SVG('<path d="M14 8h3V4.5h-3A4.5 4.5 0 0 0 9.5 9v2H7v3.5h2.5V21H13v-6.5h2.7l.5-3.5H13V9a1 1 0 0 1 1-1z" fill="currentColor"/>')},
 {k:'youtube',name:'YouTube',cta:'Subscribe',color:'#ff0000',ph:'https://youtube.com/@yourchannel',svg:SVG('<rect x="2.5" y="5" width="19" height="14" rx="4.5" fill="none" stroke="currentColor" stroke-width="2"/><path d="M10 9l5 3-5 3z" fill="currentColor"/>')}];
TW.socialUrl=(k,v)=>{v=String(v||'').trim();if(!v)return '';
 if(/^https?:\/\//i.test(v))return v;
 if(k==='whatsapp'&&/^\+?[\d\s\-]{8,18}$/.test(v))return 'https://wa.me/'+v.replace(/\D/g,'');
 if(/^@?[\w.]{2,60}$/.test(v)){const h=v.replace(/^@/,'');return {telegram:'https://t.me/'+h,instagram:'https://instagram.com/'+h,facebook:'https://facebook.com/'+h,youtube:'https://youtube.com/@'+h}[k]||''}
 return ''};
TW.socials=S=>S.community_on==='0'?[]:TW.SOCIALS.filter(x=>S['social_'+x.k+'_on']!=='0').map(x=>Object.assign({url:TW.socialUrl(x.k,S['social_'+x.k])},x));   // ON = shown; link optional (no link -> not clickable)
TW.socialIcons=S=>TW.socials(S).map(x=>x.url?`<a class="si-ic" style="--c:${x.color}" href="${TW.esc(x.url)}" target="_blank" rel="noopener noreferrer" aria-label="${x.name}" title="${x.name}">${x.svg}</a>`:`<span class="si-ic nolink" style="--c:${x.color}" aria-label="${x.name}" title="${x.name}">${x.svg}</span>`).join('');

/* ---------- orders ---------- */
TW.placeOrder=async ids=>{const {data,error}=await sb.rpc('place_order',{p_ids:ids});if(error)throw error;return data};
TW.submitRef=async(id,ref)=>{const {error}=await sb.rpc('submit_payment_ref',{p_order:id,p_ref:ref});if(error)throw error};
/* Razorpay online payment (order + signature check run in Supabase Edge Functions; secrets never reach the browser) */
const fnErr=async(error,data)=>{if(data&&data.error)return data.error;if(error){try{const j=await error.context.json();if(j&&j.error)return j.error}catch(e){}return error.message||'Payment service error'}return ''};
TW.rzpOn=S=>!!(S&&S.razorpay_enabled==='1'&&(S.razorpay_key_id||'').trim());
TW.rzpLoad=()=>window.Razorpay?Promise.resolve():new Promise((res,rej)=>{const s=document.createElement('script');s.src='https://checkout.razorpay.com/v1/checkout.js';s.onload=res;s.onerror=()=>rej(new Error('Could not load Razorpay (check internet / ad-blocker)'));document.head.appendChild(s)});
TW.rzpPay=async orderId=>{
 const c=await sb.functions.invoke('razorpay',{body:{action:'create',order_id:orderId}});
 const m=await fnErr(c.error,c.data);if(m)throw new Error(m);
 await TW.rzpLoad();const d=c.data;
 return new Promise(resolve=>{
  const rz=new window.Razorpay({key:d.key_id,order_id:d.rz_order_id,amount:d.amount,currency:d.currency,name:'Tech Window',description:'Order #'+orderId.slice(0,8).toUpperCase(),
   prefill:{name:d.name||'',email:d.email||''},theme:{color:'#1d4ed8'},
   handler:async r=>{try{const v=await sb.functions.invoke('razorpay',{body:{action:'verify',order_id:orderId,razorpay_order_id:r.razorpay_order_id,razorpay_payment_id:r.razorpay_payment_id,razorpay_signature:r.razorpay_signature}});resolve(!(await fnErr(v.error,v.data))?'paid':'check')}catch(e){resolve('check')}},
   modal:{ondismiss:()=>resolve('dismissed')}});
  rz.on('payment.failed',()=>TW.toast('Payment failed — you can try again'));
  rz.open()})};
TW.myOrders=async()=>{
 if(!sb||!TW.user)return[];
 const {data,error}=await sb.from('orders').select('*,order_items(*),payments(*)').eq('user_id',TW.user.id).order('created_at',{ascending:false});
 if(error)throw error;return data};
TW.ownedIds=async()=>{
 if(!sb||!TW.user)return new Set();
 try{const o=await TW.myOrders(),s=new Set();o.filter(x=>x.status==='paid').forEach(x=>x.order_items.forEach(i=>i.product_id&&s.add(i.product_id)));return s}catch(e){return new Set()}};
TW.downloads=async()=>{
 if(!sb||!TW.user)return{};
 try{const {data}=await sb.from('product_files').select('product_id,url'),m={};(data||[]).forEach(r=>{const u=TW.safeUrl(r.url);if(u)m[r.product_id]=u});return m}catch(e){return{}}};

/* ---------- shared UI: login modal + account sheet ---------- */
const G='<svg width="20" height="20" viewBox="0 0 48 48"><path fill="#EA4335" d="M24 9.5c3.5 0 6.6 1.2 9.1 3.6l6.8-6.8C35.8 2.4 30.3 0 24 0 14.6 0 6.5 5.4 2.6 13.2l7.9 6.1C12.4 13.6 17.7 9.5 24 9.5z"/><path fill="#4285F4" d="M46.1 24.5c0-1.6-.1-3.1-.4-4.5H24v9h12.4c-.5 2.9-2.1 5.3-4.5 7l7.1 5.5c4.2-3.9 6.6-9.6 6.6-17z"/><path fill="#FBBC05" d="M10.5 28.7c-.5-1.4-.8-3-.8-4.7s.3-3.2.8-4.7l-7.9-6.1C.9 16.4 0 20.1 0 24s.9 7.6 2.6 10.8l7.9-6.1z"/><path fill="#34A853" d="M24 48c6.5 0 11.9-2.1 15.9-5.8l-7.1-5.5c-2 1.4-4.9 2.3-8.8 2.3-6.3 0-11.6-4.1-13.5-9.8l-7.9 6.1C6.5 42.6 14.6 48 24 48z"/></svg>';
function modal(html){
 closeModal();const o=document.createElement('div');o.className='mdl';o.innerHTML='<div class="mdl-c">'+html+'</div>';
 document.documentElement.style.overflow='hidden';o.addEventListener('click',e=>{if(e.target===o||e.target.closest('[data-x]'))closeModal()});document.body.appendChild(o);requestAnimationFrame(()=>o.classList.add('on'));return o}
function closeModal(){document.querySelectorAll('.mdl').forEach(m=>m.remove());if(!document.querySelector('.sheet.on'))document.documentElement.style.overflow=''}
TW.closeModal=closeModal;
TW.loginModal=msg=>{
 const o=modal('<button class="x mdl-x" data-x aria-label="Close">×</button><div class="tw" style="margin:0 auto 12px;width:56px;height:56px;font-size:20px">TW</div><h3>Welcome to Tech Window</h3><p>'+TW.esc(msg||'Login to buy products and see your order history.')+'</p><button class="gbtn" id="twG">'+G+'<span>Continue with Google</span></button><small>Only Google login is available.</small>');
 o.querySelector('#twG').onclick=()=>TW.signIn()};
TW.accountMenu=()=>{
 if(!TW.user)return TW.loginModal();
 const a=TW.avatar(),adm=TW.isAdmin();
 const o=modal('<button class="x mdl-x" data-x aria-label="Close">×</button><div class="acc">'+(a?'<img src="'+TW.esc(a)+'" alt="" referrerpolicy="no-referrer">':'<div class="av0">'+TW.esc(TW.name()[0]||'U')+'</div>')+'<h3>'+TW.esc(TW.name())+'</h3><p>'+TW.esc(TW.user.email||'')+'</p></div>'
  +'<a class="mi" href="'+BASE+'index.html?orders=1">📦 My Orders &amp; Downloads</a>'
  +(adm?'<a class="mi" href="'+BASE+'admin/index.html">⚙️ Admin Panel</a>':'')
  +'<a class="mi" href="'+BASE+'privacy.html">🔒 Privacy Policy</a>'
  +'<button class="mi out" id="twOut">Logout</button>'
  +'<a class="mi del" href="'+BASE+'delete-account.html">🗑️ Delete my account</a>');
 o.querySelector('#twOut').onclick=async()=>{await TW.signOut();closeModal();TW.toast('Logged out')};
};
TW.mountAuth=btn=>{
 if(!btn)return;
 const paint=()=>{
  if(!TW.user)btn.innerHTML=G+'<span>Login with Google</span>';
  else{const a=TW.avatar();btn.innerHTML=(a?'<img src="'+TW.esc(a)+'" alt="" referrerpolicy="no-referrer">':'')+'<span>'+TW.esc(TW.name().split(' ')[0])+'</span>'}
  btn.classList.toggle('in',!!TW.user)};
 btn.onclick=()=>TW.accountMenu();paint();TW.ready.then(paint);TW.onChange(paint)};
document.addEventListener('keydown',e=>{if(e.key==='Escape')closeModal()});
document.addEventListener('DOMContentLoaded',()=>{
 const tb=document.getElementById('themeBtn');
 if(tb){
  TW._themeIcon=()=>{document.getElementById('themeIcon').textContent=TW.theme.effective()==='dark'?'🌙':'☀️'};
  TW._themeIcon();tb.onclick=()=>TW.themeMenu();
 }
 TW.mountAuth(document.getElementById('authBtn'));
 document.querySelectorAll('[data-acc]').forEach(b=>b.addEventListener('click',e=>{e.preventDefault();TW.accountMenu()}));
});
})();
