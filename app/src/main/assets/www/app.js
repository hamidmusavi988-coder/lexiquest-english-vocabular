"use strict";
/* LexiQuest — CEFR A1–C2 vocabulary quest. 1,200 words, SRS, quizzes, gamification. */
const LEVELS = ["A1","A2","B1","B2","C1","C2"];
const LEVEL_META = {
  A1:{name:"Beginner",color:"#22c55e",icon:"🌱"},
  A2:{name:"Elementary",color:"#14b8a6",icon:"🌿"},
  B1:{name:"Intermediate",color:"#0ea5e9",icon:"🚀"},
  B2:{name:"Upper-Intermediate",color:"#6366f1",icon:"🔥"},
  C1:{name:"Advanced",color:"#a855f7",icon:"💎"},
  C2:{name:"Proficient",color:"#f43f5e",icon:"👑"}
};
const RANKS = [
  [0,"Word Explorer 🧭"],[150,"Vocabulary Scout 🔎"],[400,"Word Warrior ⚔️"],
  [900,"Lexicon Knight 🛡️"],[1700,"Language Wizard 🧙"],[3000,"Word Master 🏅"],
  [5000,"Lexical Legend 🌟"],[8000,"Grand Leximancer 👑"]
];
const ACHIEVEMENTS = [
  {id:"first",icon:"👣",t:"First Steps",d:"Review 1 word",test:s=>s.totalReviews>=1},
  {id:"r50",icon:"📚",t:"Bookworm",d:"Review 50 words",test:s=>s.totalReviews>=50},
  {id:"r250",icon:"🦉",t:"Night Owl",d:"Review 250 words",test:s=>s.totalReviews>=250},
  {id:"m10",icon:"🌱",t:"Sprouting",d:"Master 10 words",test:(s,c)=>c.mastered>=10},
  {id:"m50",icon:"🌳",t:"Word Tree",d:"Master 50 words",test:(s,c)=>c.mastered>=50},
  {id:"m200",icon:"🏔️",t:"Summit",d:"Master 200 words",test:(s,c)=>c.mastered>=200},
  {id:"streak3",icon:"🔥",t:"On Fire",d:"3-day streak",test:s=>s.streak.count>=3},
  {id:"streak7",icon:"☄️",t:"Unstoppable",d:"7-day streak",test:s=>s.streak.count>=7},
  {id:"quiz10",icon:"⚡",t:"Quiz Whiz",d:"Score 10/10 in a quiz",test:s=>s.bestQuiz>=10},
  {id:"xp1000",icon:"⭐",t:"Star Collector",d:"Earn 1,000 XP",test:s=>s.xp>=1000},
  {id:"fav25",icon:"💖",t:"Collector",d:"Favorite 25 words",test:(s,c)=>c.favorites>=25},
  {id:"all",icon:"🌍",t:"Globetrotter",d:"Study every level",test:s=>LEVELS.every(l=>s.levelsTouched[l])}
];
/* words.js provides WORDS_RAW: {A1:[[word,pos,ipa,def,syn,ex1,ex2,emoji,cat],...],...} */
const WORDS = [];
for (const lv of LEVELS) {
  for (const r of (WORDS_RAW[lv] || [])) {
    WORDS.push({id:lv+"-"+r[0].toLowerCase().replace(/[^a-z0-9]+/g,"-"),level:lv,word:r[0],pos:r[1],ipa:r[2],def:r[3],syn:r[4],ex:[r[5],r[6]],emoji:r[7],cat:r[8]});
  }
}
const byId = Object.fromEntries(WORDS.map(w=>[w.id,w]));

/* ── State ── */
const KEY = "lexiquest_v1";
const todayStr = (d=new Date()) => d.getFullYear()+"-"+String(d.getMonth()+1).padStart(2,"0")+"-"+String(d.getDate()).padStart(2,"0");
function defaultState(){return {
  progress:{}, xp:0, totalReviews:0, quizCorrect:0, quizTotal:0, bestQuiz:0, bestSpeed:0,
  streak:{last:"",count:0}, history:{}, levelsTouched:{}, achievements:[],
  theme:"dark", accent:"indigo", goal:20
};}
let S;
try { S = Object.assign(defaultState(), JSON.parse(localStorage.getItem(KEY) || "{}")); }
catch(e){ S = defaultState(); }
function save(){ try{ localStorage.setItem(KEY, JSON.stringify(S)); }catch(e){} }
function prog(id){ return S.progress[id] || null; }
function statusOf(w){
  const p = prog(w.id);
  if(!p || !p.reps) return "new";
  if(p.interval >= 7 || (p.reps >= 4 && p.interval >= 3)) return "mastered";
  return "learning";
}
function isDue(w){ const p=prog(w.id); return !!(p && p.reps && p.due <= Date.now()); }
function counts(list=WORDS){
  const c={total:list.length,new:0,learning:0,mastered:0,due:0,favorites:0};
  for(const w of list){ c[statusOf(w)]++; if(isDue(w))c.due++; const p=prog(w.id); if(p&&p.fav)c.favorites++; }
  return c;
}
function touchDay(){
  const t=todayStr();
  if(S.streak.last!==t){
    const y=todayStr(new Date(Date.now()-864e5));
    S.streak.count = (S.streak.last===y) ? S.streak.count+1 : 1;
    S.streak.last=t;
  }
  if(!S.history[t]) S.history[t]={reviews:0,correct:0,total:0};
  return S.history[t];
}
function addXP(n,x,y){
  S.xp+=n;
  if(x!==undefined){
    const el=document.createElement("div"); el.className="xp-pop"; el.textContent="+"+n+" XP";
    el.style.left=(x-28)+"px"; el.style.top=(y-14)+"px"; document.body.appendChild(el);
    setTimeout(()=>el.remove(),1100);
  }
}
function checkAchievements(){
  const c=counts();
  for(const a of ACHIEVEMENTS){
    if(!S.achievements.includes(a.id) && a.test(S,c)){
      S.achievements.push(a.id);
      toast("🏆 Achievement unlocked: "+a.t);
      confetti(70);
    }
  }
}

/* ── Helpers ── */
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
const esc=s=>String(s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const shuffle=a=>{a=[...a];for(let i=a.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]];}return a;};
const sample=(a,n)=>shuffle(a).slice(0,n);
function highlight(sentence,word){
  const re=new RegExp("\\b("+word.replace(/[.*+?^${}()|[\]\\]/g,"\\$&")+")\\b","ig");
  return esc(sentence).replace(re,"<b>$1</b>");
}
function speak(text,rate=1){
  try{
    if(window.AndroidTTS && window.AndroidTTS.speak){ window.AndroidTTS.speak(text,rate); return; }
  }catch(e){}
  try{
    speechSynthesis.cancel();
    const u=new SpeechSynthesisUtterance(text); u.lang="en-US"; u.rate=rate;
    const v=speechSynthesis.getVoices().find(v=>v.lang&&v.lang.startsWith("en"));
    if(v)u.voice=v;
    speechSynthesis.speak(u);
  }catch(e){}
}
function buzz(ms=18){ try{ navigator.vibrate && navigator.vibrate(ms); }catch(e){} }
let toastTimer;
function toast(msg){
  const t=$("#toast"); t.textContent=msg; t.classList.remove("hidden");
  clearTimeout(toastTimer); toastTimer=setTimeout(()=>t.classList.add("hidden"),2600);
}
/* Confetti */
const cvs=$("#confetti"),ctx=cvs.getContext("2d");let parts=[],confettiRaf=null;
function confetti(n=130){
  cvs.width=innerWidth;cvs.height=innerHeight;
  const colors=["#6366f1","#14b8a6","#facc15","#f43f5e","#0ea5e9","#a855f7","#22c55e"];
  for(let i=0;i<n;i++)parts.push({x:Math.random()*cvs.width,y:-20-Math.random()*cvs.height*.35,
    w:6+Math.random()*7,h:8+Math.random()*9,vy:2.2+Math.random()*3.4,vx:-1.6+Math.random()*3.2,
    rot:Math.random()*Math.PI,vr:-.12+Math.random()*.24,c:colors[i%colors.length]});
  if(!confettiRaf)confettiLoop();
}
function confettiLoop(){
  ctx.clearRect(0,0,cvs.width,cvs.height);
  parts=parts.filter(p=>p.y<cvs.height+30);
  for(const p of parts){p.x+=p.vx;p.y+=p.vy;p.rot+=p.vr;
    ctx.save();ctx.translate(p.x,p.y);ctx.rotate(p.rot);ctx.fillStyle=p.c;
    ctx.fillRect(-p.w/2,-p.h/2,p.w,p.h);ctx.restore();}
  confettiRaf=parts.length?requestAnimationFrame(confettiLoop):(ctx.clearRect(0,0,cvs.width,cvs.height),null);
}
function rankInfo(){
  let cur=RANKS[0],next=null;
  for(let i=0;i<RANKS.length;i++){ if(S.xp>=RANKS[i][0])cur=RANKS[i]; else {next=RANKS[i];break;} }
  const pct=next?Math.min(100,((S.xp-cur[0])/(next[0]-cur[0]))*100):100;
  return {name:cur[1],next,pct};
}

/* ── Navigation ── */
let currentView="home";
function show(view){
  currentView=view;
  $$(".view").forEach(v=>v.classList.toggle("active",v.id==="view-"+view));
  $$("#bottomnav button").forEach(b=>b.classList.toggle("active",b.dataset.view===view));
  window.scrollTo({top:0,behavior:"smooth"});
  if(view==="home")renderHome();
  if(view==="study"&&!study.queue.length)startStudy(study.filter);
  if(view==="quiz"&&!quiz.active)renderQuizSetup();
  if(view==="bank")renderBank();
  if(view==="stats")renderStats();
  refreshPills();
}
$("#bottomnav").addEventListener("click",e=>{
  const b=e.target.closest("button[data-view]"); if(b){buzz(10);show(b.dataset.view);}
});
document.addEventListener("click",e=>{
  const g=e.target.closest("[data-go]"); if(g)show(g.dataset.go);
});
window.lexiHandleBack=function(){
  if(!$("#sheet-backdrop").classList.contains("hidden")){closeSheet();return true;}
  if(currentView!=="home"){show("home");return true;}
  return false;
};
function refreshPills(){
  $("#pill-streak").innerHTML="🔥 <b>"+S.streak.count+"</b>";
  $("#pill-xp").innerHTML="⭐ <b>"+S.xp.toLocaleString()+"</b>";
  $("#nav-due-dot").classList.toggle("hidden",counts().due===0);
}
function applyTheme(){
  document.documentElement.dataset.theme=S.theme;
  document.documentElement.dataset.accent=S.accent;
  $("#theme-btn").textContent=S.theme==="dark"?"☀️":"🌙";
  $$("#theme-seg button").forEach(b=>b.classList.toggle("active",b.dataset.themeVal===S.theme));
  $$("#accent-row .accent-dot").forEach(b=>b.classList.toggle("active",b.dataset.accentVal===S.accent));
  $$("#goal-seg button").forEach(b=>b.classList.toggle("active",+b.dataset.goalVal===S.goal));
}
$("#theme-btn").addEventListener("click",()=>{S.theme=S.theme==="dark"?"light":"dark";save();applyTheme();buzz(10);});

/* ── Home ── */
function wordOfDay(){
  const d=new Date();const seed=d.getFullYear()*372+(d.getMonth()+1)*31+d.getDate();
  return WORDS[seed%WORDS.length];
}
function renderHome(){
  const c=counts(),r=rankInfo(),h=new Date().getHours();
  $("#hero-hi").textContent=(h<12?"☀️ Good morning!":h<18?"🌤️ Good afternoon!":"🌙 Good evening!")+
    (c.due?(" You have "+c.due+" word"+(c.due>1?"s":"")+" to review."):" All reviews done — learn something new!");
  $("#hero-rank").textContent=r.name;
  $("#xp-fill").style.width=r.pct+"%";
  $("#xp-label").textContent=S.xp.toLocaleString()+" XP"+(r.next?(" · "+(r.next[0]-S.xp).toLocaleString()+" XP to "+r.next[1]):" · Max rank!");
  $("#due-badge").textContent=c.due+" due";
  const done=(S.history[todayStr()]||{reviews:0}).reviews;
  $("#goal-count").textContent=done+"/"+S.goal;
  $("#ring-fg").style.strokeDashoffset=326.7*(1-Math.min(1,done/S.goal));
  const acc=S.quizTotal?Math.round(S.quizCorrect/S.quizTotal*100):0;
  $("#stat-strip").innerHTML=[
    [WORDS.length.toLocaleString(),"words"],[c.mastered,"mastered"],
    [c.learning,"learning"],[acc+"%","quiz accuracy"]
  ].map(([n,l])=>`<div class="stat-mini"><span class="n">${n}</span><span class="l">${l}</span></div>`).join("");
  const w=wordOfDay();
  $("#wotd").innerHTML=`
    <div class="wotd-emoji">${w.emoji}</div>
    <div class="wotd-main">
      <div class="wotd-word">${esc(w.word)} <span class="badge ${w.level}">${w.level}</span></div>
      <div><span class="pos">${esc(w.pos)}</span> <span class="ipa">${esc(w.ipa)}</span></div>
      <p class="wotd-def">${esc(w.def)}</p>
    </div>
    <button class="audio-btn main" data-speak="${esc(w.word)}" aria-label="Listen">🔊</button>`;
  $("#wotd").onclick=e=>{ if(!e.target.closest("[data-speak]")) openSheet(w.id); };
  $("#levels").innerHTML=LEVELS.map(lv=>{
    const list=WORDS.filter(w=>w.level===lv),lc=counts(list),pct=Math.round(lc.mastered/lc.total*100);
    return `<div class="card level-card" data-level="${lv}" style="--lv:${LEVEL_META[lv].color}">
      <div class="level-top"><span class="level-code">${LEVEL_META[lv].icon} ${lv}</span><span class="level-pct">${pct}%</span></div>
      <div class="level-name">${LEVEL_META[lv].name}</div>
      <div class="level-sub">${lc.mastered}/${lc.total} mastered · ${lc.learning} learning</div>
      <div class="bar"><i style="width:${pct}%"></i></div>
      <div class="level-due ${lc.due?"":"none"}">${lc.due?("⏰ "+lc.due+" due for review"):"✨ Nothing due"}</div>
    </div>`;
  }).join("");
  $$("#levels .level-card").forEach(card=>card.addEventListener("click",()=>{
    study.filter=card.dataset.level; study.queue=[]; show("study"); startStudy(study.filter);
  }));
  $("#ach-row").innerHTML=ACHIEVEMENTS.map(a=>{
    const un=S.achievements.includes(a.id);
    return `<div class="ach ${un?"unlocked":""}"><span class="ic">${a.icon}</span><span class="t">${a.t}</span><span class="d">${a.d}</span></div>`;
  }).join("");
  refreshPills();
}
document.addEventListener("click",e=>{
  const b=e.target.closest("[data-speak]");
  if(b){e.stopPropagation();speak(b.dataset.speak,parseFloat(b.dataset.rate||"1"));buzz(10);}
});

/* ── Study / SRS ── */
const study={filter:"ALL",queue:[],idx:0,done:0,total:0,flipped:false,sessionXP:0,again:0};
const SRS=[
  {key:"again",label:"Again",sub:"<10 min",days:0,xp:2},
  {key:"hard",label:"Hard",sub:"1 day",days:1,xp:5},
  {key:"good",label:"Good",sub:"3 days",days:3,xp:10},
  {key:"easy",label:"Easy",sub:"7 days",days:7,xp:12}
];
function studyPool(filter){
  if(filter==="ALL")return WORDS;
  if(filter==="DUE")return WORDS.filter(isDue);
  if(filter==="FAV")return WORDS.filter(w=>{const p=prog(w.id);return p&&p.fav;});
  return WORDS.filter(w=>w.level===filter);
}
function renderStudyChips(){
  const c=counts();
  const chips=[["ALL","🌍 All"],["DUE","⏰ Due ("+c.due+")"],["FAV","⭐ Favorites"],
    ...LEVELS.map(l=>[l,LEVEL_META[l].icon+" "+l])];
  $("#study-chips").innerHTML=chips.map(([v,l])=>
    `<button class="chip ${study.filter===v?"active":""}" data-filter="${v}">${l}</button>`).join("");
  $$("#study-chips .chip").forEach(ch=>ch.addEventListener("click",()=>{
    study.filter=ch.dataset.filter;startStudy(study.filter);
  }));
}
function startStudy(filter){
  renderStudyChips();
  const pool=studyPool(filter);
  const due=shuffle(pool.filter(isDue));
  const fresh=shuffle(pool.filter(w=>statusOf(w)==="new"));
  const learning=shuffle(pool.filter(w=>statusOf(w)==="learning"&&!isDue(w)));
  study.queue=[...due,...fresh,...learning].slice(0,20);
  study.idx=0;study.done=0;study.total=study.queue.length;study.sessionXP=0;study.again=0;
  renderCard();
}
function currentWord(){return study.queue[study.idx];}
function cardFront(w){
  const p=prog(w.id);
  return `<div class="flash-top"><span class="badge ${w.level}">${w.level} · ${LEVEL_META[w.level].name}</span>
    <span class="flash-cat">${esc(w.cat)}</span>
    <button class="fav-btn ${p&&p.fav?"on":""}" data-fav="${w.id}" aria-label="Favorite">${p&&p.fav?"★":"☆"}</button></div>
    <div class="flash-emoji">${w.emoji}</div>
    <div class="flash-word">${esc(w.word)}</div>
    <div class="flash-meta"><span class="pos">${esc(w.pos)}</span><span class="ipa">${esc(w.ipa)}</span></div>
    <div class="audio-row">
      <button class="audio-btn main" data-speak="${esc(w.word)}">🔊 Listen</button>
      <button class="audio-btn" data-speak="${esc(w.word)}" data-rate="0.55">🐢 Slow</button>
    </div>
    <div class="flip-hint">Tap card to reveal meaning 👆</div>`;
}
function cardBack(w){
  const p=prog(w.id);
  return `<div class="flash-top"><span class="badge ${w.level}">${w.level}</span>
    <span class="flash-cat">${esc(w.word)} · ${esc(w.pos)}</span>
    <button class="fav-btn ${p&&p.fav?"on":""}" data-fav="${w.id}" aria-label="Favorite">${p&&p.fav?"★":"☆"}</button></div>
    <p class="flash-def">${esc(w.def)}</p>
    <div class="syn-row">${w.syn.split(",").map(s=>`<span class="syn">≈ ${esc(s.trim())}</span>`).join("")}</div>
    <div class="examples"><h4>💬 Examples</h4>
      ${w.ex.map(ex=>`<div class="example"><button class="ex-audio" data-speak="${esc(ex)}" aria-label="Listen to example">🔊</button><span>${highlight(ex,w.word)}</span></div>`).join("")}
    </div>`;
}
function renderCard(){
  renderStudyChips();
  const area=$("#study-area");
  $("#session-fill").style.width=(study.total?study.done/study.total*100:0)+"%";
  $("#session-label").textContent=study.done+" / "+study.total;
  const w=currentWord();
  if(!w){
    if(study.total>0){
      area.innerHTML=`<div class="card empty-state"><span class="big-ic">🎉</span>
        <h3>Session complete!</h3>
        <p>You reviewed ${study.done} card${study.done!==1?"s":""} and earned <b>+${study.sessionXP} XP</b>.${study.again?(" "+study.again+" word"+(study.again>1?"s":"")+" will come back soon."):" Perfect recall!"}</p>
        <button class="btn primary big" id="study-again">🔁 Study 20 more</button>
        <button class="btn ghost big" data-go="quiz">⚡ Take a quiz</button></div>`;
      confetti(160);buzz([30,50,30]);
      $("#study-again").addEventListener("click",()=>startStudy(study.filter));
    }else{
      const msg=study.filter==="DUE"?"No words are due right now. 🎉 Come back later, or learn new words below.":
        study.filter==="FAV"?"No favorites yet. Tap ☆ on any card to save it here.":
        "No words here yet.";
      area.innerHTML=`<div class="card empty-state"><span class="big-ic">🌈</span>
        <h3>All caught up!</h3><p>${msg}</p>
        <button class="btn primary big" id="study-all">🌍 Study all levels</button></div>`;
      $("#study-all").addEventListener("click",()=>{study.filter="ALL";startStudy("ALL");});
    }
    refreshPills();return;
  }
  study.flipped=false;
  area.innerHTML=`
    <div class="flash-wrap"><div class="flash" id="flash">
      <div class="flash-face">${cardFront(w)}</div>
      <div class="flash-face flash-back">${cardBack(w)}</div>
    </div></div>
    <div id="srs-zone">
      <div class="study-tools">
        <button class="btn ghost" id="skip-btn">⏭️ Skip</button>
        <button class="btn primary" id="reveal-btn">👀 Show meaning</button>
      </div>
    </div>`;
  const flip=()=>{ if(!study.flipped){study.flipped=true;$("#flash").classList.add("flipped");buzz(12);showSRS(w);} };
  $("#flash").addEventListener("click",e=>{
    if(e.target.closest("[data-speak],[data-fav]"))return;
    flip();
  });
  $("#reveal-btn").addEventListener("click",flip);
  $("#skip-btn").addEventListener("click",()=>{study.idx++;study.done++;renderCard();});
}
function showSRS(w){
  $("#srs-zone").innerHTML=`<div class="srs">${SRS.map((s,i)=>
    `<button class="${s.key}" data-srs="${i}">${s.label}<small>${s.sub} · +${s.xp} XP</small></button>`).join("")}</div>
    <p class="fineprint" style="text-align:center">How well did you remember <b>${esc(w.word)}</b>?</p>`;
  $$("#srs-zone [data-srs]").forEach(b=>b.addEventListener("click",ev=>rate(w,SRS[+b.dataset.srs],ev)));
}
function rate(w,srs,ev){
  const p=prog(w.id)||{reps:0,lapses:0,interval:0,due:0,fav:false};
  p.reps++;
  if(srs.key==="again"){p.lapses++;p.interval=0;p.due=Date.now()+10*60*1000;study.again++;}
  else{p.interval=srs.days;p.due=Date.now()+srs.days*864e5;}
  S.progress[w.id]=p;
  S.levelsTouched[w.level]=true;
  S.totalReviews++;
  const day=touchDay();day.reviews++;
  study.sessionXP+=srs.xp;
  addXP(srs.xp,ev?ev.clientX:innerWidth/2,ev?ev.clientY:innerHeight/2);
  buzz(srs.key==="again"?[25,40,25]:20);
  if(srs.key==="again"&&study.queue.length-study.idx>1){
    /* Re-queue near the end of this session so it is seen again soon. */
    study.queue.splice(Math.min(study.queue.length,study.idx+4),0,w);
    study.total++;
  }
  checkAchievements();save();
  study.idx++;study.done++;
  renderCard();
}
document.addEventListener("click",e=>{
  const f=e.target.closest("[data-fav]");
  if(!f)return;
  e.stopPropagation();
  const id=f.dataset.fav,p=prog(id)||{reps:0,lapses:0,interval:0,due:0,fav:false};
  p.fav=!p.fav;S.progress[id]=p;save();buzz(14);
  toast(p.fav?"⭐ Saved to favorites":"Removed from favorites");
  checkAchievements();save();
  if(currentView==="study"&&currentWord()&&currentWord().id===id){
    const flipped=study.flipped;renderCard();
    if(flipped){study.flipped=true;$("#flash").classList.add("flipped");showSRS(currentWord());}
  }
  if(currentView==="bank")renderBank(false);
});

/* ── Word detail sheet ── */
function openSheet(id){
  const w=byId[id];if(!w)return;
  const p=prog(id),st=statusOf(w);
  $("#sheet").innerHTML=`<div class="sheet-grab"></div>
    <div class="flash-top"><span class="badge ${w.level}">${w.level} · ${LEVEL_META[w.level].name}</span>
      <span class="flash-cat">${esc(w.cat)} · ${st}</span>
      <button class="fav-btn ${p&&p.fav?"on":""}" data-fav="${w.id}">${p&&p.fav?"★":"☆"}</button></div>
    <div class="flash-emoji">${w.emoji}</div>
    <div class="sheet-word">${esc(w.word)}</div>
    <div class="flash-meta"><span class="pos">${esc(w.pos)}</span><span class="ipa">${esc(w.ipa)}</span></div>
    <div class="audio-row">
      <button class="audio-btn main" data-speak="${esc(w.word)}">🔊 Listen</button>
      <button class="audio-btn" data-speak="${esc(w.word)}" data-rate="0.55">🐢 Slow</button>
    </div>
    <p class="flash-def" style="text-align:center">${esc(w.def)}</p>
    <div class="syn-row" style="justify-content:center">${w.syn.split(",").map(s=>`<span class="syn">≈ ${esc(s.trim())}</span>`).join("")}</div>
    <div class="examples"><h4>💬 Examples</h4>
      ${w.ex.map(ex=>`<div class="example"><button class="ex-audio" data-speak="${esc(ex)}">🔊</button><span>${highlight(ex,w.word)}</span></div>`).join("")}
    </div>
    ${p&&p.reps?`<p class="fineprint" style="text-align:center">Reviewed ${p.reps}× · ${isDue(w)?"due now ⏰":"next review "+new Date(p.due).toLocaleDateString()}</p>`:""}
    <div class="sheet-actions">
      <button class="btn ghost" id="sheet-close">Close</button>
      <button class="btn primary" id="sheet-study">🃏 Study ${w.level}</button>
    </div>`;
  $("#sheet-backdrop").classList.remove("hidden");
  $("#sheet-close").addEventListener("click",closeSheet);
  $("#sheet-study").addEventListener("click",()=>{
    closeSheet();study.filter=w.level;show("study");
    study.queue=[w,...study.queue.filter(x=>x.id!==w.id)];study.idx=0;
    study.total=Math.max(study.queue.length,1);study.done=0;renderCard();
  });
}
function closeSheet(){$("#sheet-backdrop").classList.add("hidden");}
$("#sheet-backdrop").addEventListener("click",e=>{if(e.target.id==="sheet-backdrop")closeSheet();});

/* ── Quiz ── */
const quiz={active:false,mode:"mix",level:"ALL",qs:[],idx:0,score:0,combo:0,bestCombo:0,
  mistakes:[],answered:false,speed:false,timeLeft:0,timer:null,xp:0};
const QUIZ_MODES=[
  ["mix","🎲","Mixed Quest","Meaning, listening, blanks & spelling"],
  ["meaning","🧠","Meaning Match","Word → correct definition"],
  ["listening","👂","Listening","Hear it, pick the word"],
  ["blank","✏️","Fill the Blank","Complete the sentence"],
  ["spelling","⌨️","Spelling Bee","Type the word you hear"],
  ["speed","⏱️","Speed Round","60 seconds — as many as you can!"]
];
function quizPool(){
  if(quiz.level==="LEARNING"){
    const l=WORDS.filter(w=>statusOf(w)!=="new");
    return l.length>=8?l:WORDS;
  }
  return quiz.level==="ALL"?WORDS:WORDS.filter(w=>w.level===quiz.level);
}
function renderQuizSetup(){
  quiz.active=false;clearInterval(quiz.timer);
  const levels=[["ALL","🌍 All levels"],["LEARNING","📖 My words"],...LEVELS.map(l=>[l,LEVEL_META[l].icon+" "+l])];
  $("#quiz-area").innerHTML=`<div class="card quiz-setup">
    <h2>⚡ Quiz Quest</h2>
    <p>10 questions, instant feedback, combo bonuses. Best score: <b>${S.bestQuiz}/10</b>${S.bestSpeed?(" · Speed best: <b>"+S.bestSpeed+"</b>"):""}</p>
    <div class="chips" id="quiz-levels">${levels.map(([v,l])=>
      `<button class="chip ${quiz.level===v?"active":""}" data-qlevel="${v}">${l}</button>`).join("")}</div>
    <div class="mode-grid">${QUIZ_MODES.map(([v,ic,t,d])=>
      `<button class="mode-card ${quiz.mode===v?"active":""}" data-qmode="${v}">
        <span class="ic">${ic}</span><b>${t}</b><small>${d}</small></button>`).join("")}</div>
    <button class="btn primary big wide" id="quiz-start" style="margin-top:0">🚀 Start quiz</button>
  </div>`;
  $$("#quiz-levels .chip").forEach(c=>c.addEventListener("click",()=>{quiz.level=c.dataset.qlevel;renderQuizSetup();}));
  $$(".mode-card").forEach(c=>c.addEventListener("click",()=>{quiz.mode=c.dataset.qmode;renderQuizSetup();buzz(10);}));
  $("#quiz-start").addEventListener("click",startQuiz);
}
function makeQuestion(pool,used){
  const kinds=quiz.mode==="mix"?["meaning","listening","blank","spelling"]:
    quiz.mode==="speed"?["meaning","listening","blank"]:[quiz.mode];
  const kind=kinds[Math.floor(Math.random()*kinds.length)];
  let w;do{w=pool[Math.floor(Math.random()*pool.length)];}while(used.has(w.id)&&used.size<pool.length);
  used.add(w.id);
  const distractors=sample(WORDS.filter(x=>x.level===w.level&&x.id!==w.id),3);
  const opts=shuffle([w,...distractors]);
  return {kind,w,opts};
}
function startQuiz(){
  const pool=quizPool();
  quiz.speed=quiz.mode==="speed";
  quiz.qs=[];const used=new Set();
  const n=quiz.speed?60:10;
  for(let i=0;i<n;i++)quiz.qs.push(makeQuestion(pool,used));
  quiz.idx=0;quiz.score=0;quiz.combo=0;quiz.bestCombo=0;quiz.mistakes=[];quiz.xp=0;
  quiz.active=true;
  if(quiz.speed){
    quiz.timeLeft=60;
    clearInterval(quiz.timer);
    quiz.timer=setInterval(()=>{
      quiz.timeLeft--;
      const t=$("#quiz-timer");
      if(t){t.textContent="⏱️ "+quiz.timeLeft+"s";t.classList.toggle("low",quiz.timeLeft<=10);}
      if(quiz.timeLeft<=0)finishQuiz();
    },1000);
  }
  renderQuestion();
}
function questionBody(q){
  const w=q.w;
  if(q.kind==="meaning")return `<div class="q-kind">🧠 What does it mean?</div>
    <span class="q-emoji">${w.emoji}</span><div class="q-word">${esc(w.word)}</div>
    <div><span class="badge ${w.level}">${w.level}</span> <span class="pos">${esc(w.pos)}</span> <span class="ipa">${esc(w.ipa)}</span></div>
    <button class="audio-btn" data-speak="${esc(w.word)}" style="margin-top:12px">🔊 Listen</button>
    <div class="options">${q.opts.map(o=>`<button class="opt" data-opt="${o.id}">${esc(o.def)}</button>`).join("")}</div>`;
  if(q.kind==="listening")return `<div class="q-kind">👂 Listen — which word is it?</div>
    <button class="q-audio" id="q-play">🔊</button>
    <div><button class="audio-btn" data-speak="${esc(w.word)}" data-rate="0.55">🐢 Slow replay</button></div>
    <div class="options">${q.opts.map(o=>`<button class="opt" data-opt="${o.id}">${o.emoji} ${esc(o.word)} <span class="pos">${esc(o.pos)}</span></button>`).join("")}</div>`;
  if(q.kind==="blank"){
    const ex=w.ex[Math.floor(Math.random()*w.ex.length)];
    const blanked=esc(ex).replace(new RegExp("\\b"+w.word.replace(/[.*+?^${}()|[\]\\]/g,"\\$&")+"\\b","i"),
      `<span class="blank">?</span>`);
    return `<div class="q-kind">✏️ Fill in the blank</div>
      <div class="q-sentence">${blanked}</div>
      <div><span class="badge ${w.level}">${w.level}</span> <span class="pos">${esc(w.pos)}</span></div>
      <div class="options">${q.opts.map(o=>`<button class="opt" data-opt="${o.id}">${o.emoji} ${esc(o.word)}</button>`).join("")}</div>`;
  }
  /* spelling */
  return `<div class="q-kind">⌨️ Type the word you hear</div>
    <button class="q-audio" id="q-play">🔊</button>
    <div><span class="badge ${w.level}">${w.level}</span> <span class="pos">${esc(w.pos)}</span> <span class="ipa">${esc(w.ipa)}</span></div>
    <p style="color:var(--muted)">${esc(w.def)}</p>
    <div class="type-row"><input id="spell-input" type="text" autocomplete="off" autocapitalize="none"
      placeholder="Type the word…" enterkeyhint="done"><button class="btn primary" id="spell-check">Check</button></div>`;
}
function renderQuestion(){
  const q=quiz.qs[quiz.idx];
  if(!q){finishQuiz();return;}
  quiz.answered=false;
  const total=quiz.speed?Math.max(quiz.idx+1,10):quiz.qs.length;
  $("#quiz-area").innerHTML=`
    <div class="quiz-head">
      <span>${quiz.speed?("⚡ "+quiz.score+" correct"):("Q "+(quiz.idx+1)+"/"+quiz.qs.length)}</span>
      <div class="session-track"><div class="session-fill" style="width:${quiz.speed?(60-quiz.timeLeft)/60*100:quiz.idx/quiz.qs.length*100}%"></div></div>
      ${quiz.combo>=2?`<span class="combo">🔥 ×${quiz.combo}</span>`:""}
      ${quiz.speed?`<span class="timer" id="quiz-timer">⏱️ ${quiz.timeLeft}s</span>`:`<span>⭐ ${quiz.score}</span>`}
    </div>
    <div class="card q-card" id="q-card">${questionBody(q)}<div id="q-feedback"></div></div>`;
  const play=$("#q-play");
  if(play){play.addEventListener("click",()=>speak(q.w.word));setTimeout(()=>speak(q.w.word),350);}
  $$("#q-card .opt").forEach(o=>o.addEventListener("click",ev=>answer(q,o.dataset.opt===q.w.id,o,ev)));
  const check=$("#spell-check");
  if(check){
    const input=$("#spell-input");
    const submit=ev=>answer(q,input.value.trim().toLowerCase()===q.w.word.toLowerCase(),null,ev);
    check.addEventListener("click",submit);
    input.addEventListener("keydown",e=>{if(e.key==="Enter")submit(e);});
    setTimeout(()=>input.focus(),450);
  }
}
function answer(q,correct,el,ev){
  if(quiz.answered)return;
  quiz.answered=true;
  const w=q.w,day=touchDay();
  S.quizTotal++;day.total++;
  S.levelsTouched[w.level]=true;
  if(correct){
    quiz.score++;quiz.combo++;quiz.bestCombo=Math.max(quiz.bestCombo,quiz.combo);
    S.quizCorrect++;day.correct++;
    const gained=10+Math.min(10,(quiz.combo-1)*2);
    quiz.xp+=gained;addXP(gained,ev?ev.clientX:innerWidth/2,ev?ev.clientY:300);
    buzz(22);
  }else{
    quiz.combo=0;quiz.mistakes.push(w);buzz([30,50,30]);
    /* A missed quiz word becomes due soon — spaced repetition at work. */
    const p=prog(w.id)||{reps:0,lapses:0,interval:0,due:0,fav:false};
    if(!p.reps){p.reps=1;p.interval=0;}
    p.due=Math.min(p.due||Infinity,Date.now()+10*60*1000);
    S.progress[w.id]=p;
  }
  $$("#q-card .opt").forEach(o=>{
    o.classList.toggle("correct",o.dataset.opt===w.id);
    if(el&&o===el&&!correct)o.classList.add("wrong");
    else if(o.dataset.opt!==w.id)o.classList.add("dim");
  });
  const last=!quiz.speed&&quiz.idx>=quiz.qs.length-1;
  $("#q-feedback").innerHTML=`<div class="feedback ${correct?"ok":"no"}">
    <b>${correct?("✅ Correct!"+(quiz.combo>=3?" 🔥 Combo ×"+quiz.combo:"")):"❌ Not quite."}</b><br>
    ${w.emoji} <b>${esc(w.word)}</b> <span class="ipa">${esc(w.ipa)}</span> — ${esc(w.def)}<br>
    <i>${highlight(w.ex[0],w.word)}</i>
    <button class="btn primary wide" id="q-next">${quiz.speed?"Next ➡️":last?"See results 🏁":"Next question ➡️"}</button></div>`;
  checkAchievements();save();refreshPills();
  $("#q-next").addEventListener("click",()=>{quiz.idx++;renderQuestion();});
  if(quiz.speed)setTimeout(()=>{if(quiz.active&&quiz.answered){quiz.idx++;renderQuestion();}},correct?650:1500);
}
function finishQuiz(){
  clearInterval(quiz.timer);
  if(!quiz.active)return;
  quiz.active=false;
  const answered=quiz.speed?Math.max(quiz.idx,1):quiz.qs.length;
  if(!quiz.speed)S.bestQuiz=Math.max(S.bestQuiz,quiz.score);
  else S.bestSpeed=Math.max(S.bestSpeed,quiz.score);
  save();checkAchievements();save();
  const pct=quiz.speed?100:Math.round(quiz.score/quiz.qs.length*100);
  const trophy=pct>=90?"🏆":pct>=70?"🥇":pct>=50?"🥈":"💪";
  const msg=pct>=90?"Outstanding — near perfect!":pct>=70?"Great job, keep climbing!":
    pct>=50?"Good effort — review the misses below.":"Every master was once a beginner. Study the misses and retry!";
  $("#quiz-area").innerHTML=`<div class="card result">
    <span class="trophy">${trophy}</span><h2>${quiz.speed?"Time's up!":"Quiz complete!"}</h2>
    <div class="score">${quiz.speed?quiz.score:quiz.score+" / "+quiz.qs.length}</div>
    <p>${msg}<br>⭐ +${quiz.xp} XP earned${quiz.bestCombo>=3?(" · 🔥 best combo ×"+quiz.bestCombo):""}</p>
    ${quiz.mistakes.length?`<div class="mistakes"><h4>📖 Words to review (added to your due list)</h4>
      ${[...new Map(quiz.mistakes.map(w=>[w.id,w])).values()].map(w=>
        `<div class="mistake"><b>${w.emoji} ${esc(w.word)} <span class="badge ${w.level}">${w.level}</span></b><span>${esc(w.def)}</span></div>`).join("")}
      </div>`:`<p>🎯 Flawless — no mistakes!</p>`}
    <button class="btn primary big wide" id="quiz-again">🔁 Play again</button>
    <button class="btn ghost big wide" id="quiz-change">Change mode / level</button>
  </div>`;
  if(pct>=70)confetti(180);
  $("#quiz-again").addEventListener("click",startQuiz);
  $("#quiz-change").addEventListener("click",renderQuizSetup);
  refreshPills();
}

/* ── Word bank ── */
const bank={level:"ALL",status:"ALL",favOnly:false,query:"",shown:80};
function renderBank(reset=true){
  if(reset)bank.shown=80;
  $("#bank-levels").innerHTML=[["ALL","🌍 All"],...LEVELS.map(l=>[l,LEVEL_META[l].icon+" "+l])]
    .map(([v,l])=>`<button class="chip ${bank.level===v?"active":""}" data-blevel="${v}">${l}</button>`).join("");
  $("#bank-status").innerHTML=[["ALL","All"],["new","⚪ New"],["learning","🟡 Learning"],["mastered","🟢 Mastered"],["due","⏰ Due"]]
    .map(([v,l])=>`<button class="chip ${bank.status===v?"active":""}" data-bstatus="${v}">${l}</button>`).join("");
  $$("#bank-levels .chip").forEach(c=>c.addEventListener("click",()=>{bank.level=c.dataset.blevel;renderBank();}));
  $$("#bank-status .chip").forEach(c=>c.addEventListener("click",()=>{bank.status=c.dataset.bstatus;renderBank();}));
  $("#bank-fav").classList.toggle("on",bank.favOnly);
  $("#bank-fav").textContent=bank.favOnly?"★":"☆";
  const q=bank.query.trim().toLowerCase();
  let list=WORDS.filter(w=>
    (bank.level==="ALL"||w.level===bank.level)&&
    (bank.status==="ALL"||(bank.status==="due"?isDue(w):statusOf(w)===bank.status))&&
    (!bank.favOnly||(prog(w.id)&&prog(w.id).fav))&&
    (!q||w.word.toLowerCase().includes(q)||w.def.toLowerCase().includes(q)||
      w.syn.toLowerCase().includes(q)||w.cat.toLowerCase().includes(q)));
  list.sort((a,b)=>a.word.localeCompare(b.word));
  $("#bank-count").textContent=list.length.toLocaleString()+" word"+(list.length!==1?"s":"")+
    (bank.level!=="ALL"?(" · "+bank.level):"")+(q?(' · matching "'+bank.query.trim()+'"'):"");
  $("#bank-list").innerHTML=list.slice(0,bank.shown).map(w=>{
    const p=prog(w.id);
    return `<button class="word-row" data-word="${w.id}">
      <span class="word-emoji">${w.emoji}</span>
      <span class="word-main">
        <span class="word-line">${esc(w.word)} <span class="badge ${w.level}">${w.level}</span>
        ${p&&p.fav?'<span style="color:var(--gold)">★</span>':""}</span>
        <span class="word-def">${esc(w.pos)} · ${esc(w.ipa)} — ${esc(w.def)}</span>
      </span>
      <span class="status-dot ${statusOf(w)}" title="${statusOf(w)}"></span>
    </button>`;
  }).join("")||`<div class="card empty-state"><span class="big-ic">🔭</span><h3>No words found</h3>
    <p>Try a different search or clear the filters.</p></div>`;
  $$("#bank-list .word-row").forEach(r=>r.addEventListener("click",()=>openSheet(r.dataset.word)));
  const more=$("#bank-more");
  more.classList.toggle("hidden",list.length<=bank.shown);
  more.textContent="Show more words ("+(list.length-bank.shown)+" left)";
}
$("#bank-search").addEventListener("input",e=>{bank.query=e.target.value;renderBank();});
$("#bank-fav").addEventListener("click",()=>{bank.favOnly=!bank.favOnly;renderBank();buzz(10);});
$("#bank-more").addEventListener("click",()=>{bank.shown+=120;renderBank(false);});

/* ── Stats ── */
function renderStats(){
  const c=counts(),r=rankInfo();
  const acc=S.quizTotal?Math.round(S.quizCorrect/S.quizTotal*100):0;
  const days=[...Array(7)].map((_,i)=>{
    const d=new Date(Date.now()-(6-i)*864e5);
    return {label:"SMTWTFS"[d.getDay()],n:(S.history[todayStr(d)]||{reviews:0}).reviews};
  });
  const maxDay=Math.max(1,...days.map(d=>d.n));
  $("#stats-area").innerHTML=`
    <div class="stats-grid">
      <div class="card stat-card"><span class="n">⭐ ${S.xp.toLocaleString()}</span><span class="l">XP · ${esc(r.name)}</span></div>
      <div class="card stat-card"><span class="n">🔥 ${S.streak.count}</span><span class="l">Day streak</span></div>
      <div class="card stat-card"><span class="n">🟢 ${c.mastered}</span><span class="l">Mastered of ${WORDS.length.toLocaleString()}</span></div>
      <div class="card stat-card"><span class="n">🟡 ${c.learning}</span><span class="l">Learning · ${c.due} due</span></div>
      <div class="card stat-card"><span class="n">🃏 ${S.totalReviews.toLocaleString()}</span><span class="l">Total reviews</span></div>
      <div class="card stat-card"><span class="n">⚡ ${acc}%</span><span class="l">Quiz accuracy (${S.quizCorrect}/${S.quizTotal})</span></div>
    </div>
    <div class="card level-bars">
      ${LEVELS.map(lv=>{
        const list=WORDS.filter(w=>w.level===lv),lc=counts(list),pct=Math.round(lc.mastered/lc.total*100);
        return `<div class="level-bar-row"><span style="color:${LEVEL_META[lv].color}">${lv}</span>
          <div class="bar" style="margin:0;--lv:${LEVEL_META[lv].color}"><i style="width:${pct}%"></i></div>
          <small>${lc.mastered}/${lc.total} · ${pct}%</small></div>`;
      }).join("")}
    </div>
    <div class="card week"><b>📅 Reviews — last 7 days</b>
      <div class="week-bars">${days.map(d=>`<div class="week-col"><b>${d.n||""}</b>
        <div class="week-bar" style="height:${Math.max(5,d.n/maxDay*72)}px"></div><small>${d.label}</small></div>`).join("")}
      </div>
    </div>
    <h2 class="section-title">🏆 Achievements (${S.achievements.length}/${ACHIEVEMENTS.length})</h2>
    <div class="ach-row">${ACHIEVEMENTS.map(a=>{
      const un=S.achievements.includes(a.id);
      return `<div class="ach ${un?"unlocked":""}"><span class="ic">${a.icon}</span><span class="t">${a.t}</span><span class="d">${a.d}</span></div>`;
    }).join("")}</div>`;
}
$$("#theme-seg button").forEach(b=>b.addEventListener("click",()=>{S.theme=b.dataset.themeVal;save();applyTheme();}));
$$("#accent-row .accent-dot").forEach(b=>b.addEventListener("click",()=>{S.accent=b.dataset.accentVal;save();applyTheme();buzz(10);}));
$$("#goal-seg button").forEach(b=>b.addEventListener("click",()=>{S.goal=+b.dataset.goalVal;save();applyTheme();toast("🎯 Daily goal: "+S.goal+" reviews");}));
let resetArmed=false;
$("#reset-btn").addEventListener("click",()=>{
  if(!resetArmed){resetArmed=true;$("#reset-btn").textContent="⚠️ Tap again to erase EVERYTHING";
    setTimeout(()=>{resetArmed=false;$("#reset-btn").textContent="Reset all progress";},3500);return;}
  const theme=S.theme,accent=S.accent;
  S=defaultState();S.theme=theme;S.accent=accent;save();
  study.queue=[];resetArmed=false;$("#reset-btn").textContent="Reset all progress";
  applyTheme();renderStats();refreshPills();toast("Progress reset. Fresh quest! 🌱");
});

/* ── Init ── */
applyTheme();
renderHome();
renderStudyChips();
renderQuizSetup();
refreshPills();
