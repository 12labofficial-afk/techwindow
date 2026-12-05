/* Tech Window — live chat / help widget for customers (Supabase realtime + polling fallback). */
(function(){
 if(!window.TW||!TW.configured||window.__twChat)return;window.__twChat=1;
 const sb=TW.sb,E=TW.esc;
 const S={open:false,thread:null,msgs:[],unread:0,ch:null,poll:null,sending:false};
 const $=s=>box.querySelector(s);
 const fab=document.createElement('button');fab.className='chat-fab';fab.setAttribute('aria-label','Live chat — help & support');
 fab.innerHTML='<svg viewBox="0 0 24 24"><path d="M21 12a8 8 0 01-11.6 7.1L4 20l1-4.6A8 8 0 1121 12z"/></svg><span class="chat-lbl">Help</span><b class="chat-dot" hidden></b>';
 const box=document.createElement('div');box.className='chat-box';box.hidden=true;box.setAttribute('role','dialog');box.setAttribute('aria-label','Live chat');
 box.innerHTML='<div class="chat-hd"><div class="tw">TW</div><div><b>Tech Window Support</b><small>Ask us anything — we reply here</small></div><button class="chat-x" aria-label="Close chat">×</button></div>'
  +'<div class="chat-msgs" id="twcMsgs" aria-live="polite"></div>'
  +'<form class="chat-form"><input id="twcIn" maxlength="1000" autocomplete="off" placeholder="Type your message…" aria-label="Message"><button class="chat-send" aria-label="Send"><svg viewBox="0 0 24 24"><path d="M3 11l18-8-8 18-2-8z"/></svg></button></form>';
 document.body.appendChild(fab);document.body.appendChild(box);
 const dot=fab.querySelector('.chat-dot');
 const fmt=t=>{try{return new Date(t).toLocaleTimeString([], {hour:'2-digit',minute:'2-digit'})}catch(e){return ''}};

 function render(){
  const el=$('#twcMsgs'),near=el.scrollHeight-el.scrollTop-el.clientHeight<80||!el.children.length;
  const hi='<div class="cm adm"><p>Hi! 👋 Kaise help kar sakte hain? Apna sawal likhiye, hum yahin reply karenge.</p></div>';
  el.innerHTML=hi+S.msgs.map(m=>`<div class="cm ${m.sender==='admin'?'adm':'me'}${m.tmp?' tmp':''}"><p>${E(m.body)}</p><small>${m.fail?'Failed — tap send to retry':fmt(m.created_at)}</small></div>`).join('');
  if(near)el.scrollTop=el.scrollHeight;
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
  listen();
 }
 TW.ready.then(boot);TW.onChange(boot);
 TW.openChat=open;
})();
