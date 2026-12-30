{
const D=window.PLAN;
const $=id=>document.getElementById(id);
const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const safe=u=>/^(https:\/\/|#[a-z])/.test(u||'')?u:'';
const tab=u=>u[0]==='#'?'':' target="_blank" rel="noopener"';
const ic=n=>'<span class="ic" aria-hidden="true">'+esc(n)+'</span>';
const link=(u,t)=>safe(u)?'<a href="'+esc(u)+'"'+tab(u)+'>'+esc(t)+'</a>':esc(t);
const S={steps:{},exits:{},panel:{},decisions:{},milestones:{},features:{},diary:{},library:{}};
const STEPS=D.stages.flatMap(s=>s.steps);
const PARTS=[...D.milestones,D.look];
const day=(t,o={day:'numeric',month:'short'})=>{const d=new Date(/^\d{4}-\d\d-\d\d$/.test(t)?t+'T12:00':t);return isNaN(d)?'':d.toLocaleDateString('en-GB',o)};
const when=t=>{const d=new Date(t);return isNaN(d)?'':d.toLocaleString('en-GB',{weekday:'short',day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'})};
let db=null,budget=null;

/* Pages */
const PAGES={home:'Overview',demo:'Try the demo',what:'What it is',built:'Works today',roadmap:'Roadmap',proof:'Proof',factory:'Factory',diary:'Diary',library:'Library',steps:'Working plan'};
const OLD={now:'home',you:'home',switches:'factory',north:'proof',road:'steps',history:'diary',method:'home'};
function route(){
  let h=location.hash.slice(1)||'home',open=null;
  if(/^s\d+$/.test(h)){open=h;h='steps'}else if(/^(m\d+|look)$/.test(h)){open='x-'+h.toUpperCase();h='roadmap'}
  h=OLD[h]||h;if(!PAGES[h])h='home';
  for(const p in PAGES)$('p-'+p).hidden=p!==h;
  for(const a of document.querySelectorAll('nav a')){const on=a.hash==='#'+h||(h==='steps'&&a.hash==='#roadmap');if(on){a.setAttribute('aria-current','page');a.scrollIntoView({block:'nearest',inline:'nearest'})}else a.removeAttribute('aria-current')}
  const e=open&&$(open);if(e){e.open=true;e.scrollIntoView()}else scrollTo(0,0);
}
addEventListener('hashchange',route);

/* Forecast */
const pace=()=>S.panel.pace||{};
const facts=id=>S.milestones[id]||{};
function forecast(){
  const p=pace(),b=budget||p.budget;if(!b||!p.costLow)return null;
  const fast=Math.min(p.capPerDay||16,b/p.costLow),slow=Math.min(p.capPerDay||16,b/p.costHigh),now=Date.now(),D1=864e5,out={};let left=0;
  for(const id of p.order||PARTS.map(m=>m.id)){const f=facts(id);left+=Math.max(0,(f.total||0)-(f.done||0));out[id]=[now+left/fast*D1,now+left/slow*D1]}
  out.end=[now+left/fast*D1,now+left/slow*D1];out.left=left;out.now=now;return out;
}
const rough=t=>{const d=new Date(t),n=d.getDate();return(n<=10?'early ':n<=20?'mid ':'late ')+d.toLocaleDateString('en-GB',{month:'short'})};
const span=([a,b])=>rough(a)===rough(b)?rough(a):rough(a)+' to '+rough(b);

/* Overview */
const li=i=>'<li class="li"><div><b>'+link(i.url,i.title)+'</b>'+(i.detail?'<small>'+esc(i.detail)+'</small>':'')+'</div></li>';
const none=t=>'<li class="li q">'+t+'</li>';
function drawHome(){
  const p=S.panel.now;if(!p)return;
  if(p.headline)$('headline').textContent=p.headline;
  const old=p.updatedAt&&Date.now()-new Date(p.updatedAt)>3*864e5;
  $('asof').textContent=p.updatedAt?'Updated '+when(p.updatedAt)+(old?'. That is a few days ago, so ask Claude to bring it up to date.':''):'';
  $('busy').innerHTML=(p.busy||[]).map(li).join('')||none('Nothing is running.');
  $('next').innerHTML=(p.next||[]).map(li).join('')||none('Nothing planned yet.');
  $('landed').innerHTML=(p.landed||[]).map(li).join('')||none('Nothing yet.');
  const w=p.waiting||[];$('n-wait').textContent=w.length;
  $('waiting').innerHTML=w.map(i=>'<li class="li"><div><b>'+esc(i.title)+'</b><small>'+esc(i.detail)+'</small></div>'+(safe(i.url)?'<a class="btn" href="'+esc(i.url)+'"'+tab(i.url)+'>'+esc(i.action||'Open')+'</a>':'')+(i.command?'<pre>'+esc(i.command)+'</pre>':'')+'</li>').join('')||none('Nothing right now.');
}
function drawRoad(){
  const ph=S.panel.road?.phases||[];if(!ph.length)return;
  const n=ph.length,x=i=>76+i*(808/(n-1)),y=i=>196+(i%2?14:-14),cur=Math.max(0,ph.findIndex(p=>p.state==='now'));
  const seg=(a,b)=>{let d='M'+(a?x(a):-20)+' '+y(a);for(let i=a;i<b;i++){const m=(x(i)+x(i+1))/2;d+=' C'+m+' '+y(i)+' '+m+' '+y(i+1)+' '+x(i+1)+' '+y(i+1)}return d+(b===n-1?' L980 '+y(b):'')};
  let o='<path d="'+seg(0,n-1)+'" style="fill:none;stroke:var(--ln);stroke-width:42"/><path d="'+seg(0,n-1)+'" style="fill:none;stroke:var(--bg);stroke-width:3;stroke-dasharray:16 14"/>'
   +'<path d="'+seg(0,cur)+'" style="fill:none;stroke:var(--road);stroke-width:42"/><path d="'+seg(0,cur)+'" style="fill:none;stroke:#f1edda;stroke-width:3;stroke-dasharray:16 14"/>';
  ph.forEach((p,i)=>{const X=x(i),now=p.state==='now',done=p.state==='done',c=now?'var(--act)':done?'var(--rail)':'var(--cream)',t=now?'var(--ona)':done?'#fff':'var(--p)';
    o+='<rect x="'+(X-3)+'" y="80" width="6" height="'+(y(i)-98)+'" style="fill:var(--mu)"/><rect x="'+(X-62)+'" y="22" width="124" height="64" rx="8" style="fill:'+c+'"/><text x="'+X+'" y="50" text-anchor="middle" style="fill:'+t+';font:800 17px var(--head)">'+esc(p.name)+'</text><text x="'+X+'" y="72" text-anchor="middle" style="fill:'+t+';font:14px var(--body)">'+esc(p.when)+'</text>';
    if(now)o+='<g class="now-pin"><image href="mark.png" x="'+(X-20)+'" y="'+(y(i)-24)+'" width="40" height="40"/></g><text x="'+X+'" y="246" text-anchor="middle" style="fill:var(--ad);font:700 15px var(--head)">You are here</text>'});
  $('road-svg').innerHTML=o;
  $('road-list').innerHTML=ph.map(p=>'<li class="stop '+esc(p.state)+'"><span class="dot">'+(p.state==='done'?ic('check'):p.state==='now'?ic('construction'):'')+'</span><div><h3>'+esc(p.name)+'</h3><small>'+esc(p.when)+'. '+esc(p.line)+'</small></div></li>').join('');
}

/* What it is */
const J=[['photo_camera','Spotted','A member sees it and takes a photo.','works','Phone app'],['send','Reported','The app adds the exact place and sends it.','works','Phone app'],['verified','Confirmed','A ground admin walks past and says: yes, it is real.','works','Phone app'],['construction','In progress','The sector admin sends it for repair.','works','Portal'],['task_alt','Fixed','A ground admin checks the repair. Bad job? It opens again.','works','Phone app'],['notifications','Everyone hears','Each person who reported it gets a message.','next','Coming with Messages']];
const L=[['edit_note','Story','One small, clear wish, tied to a promise of version 1.','You approve new ideas'],['architecture','Plan','What to build, where, and how to test it.','Opus 5.6'],['palette','Drawing','Only when a screen changes. Checked against your chosen look.','Opus 5.6'],['construction','Build','Writes the test first, then the code.','Sonnet 5.6'],['fact_check','Checks','Every test runs again on a clean machine.','GitHub'],['gavel','Review','A second agent looks for mistakes and may refuse.','Opus 5.6'],['merge','In','It joins the real code by itself.','GitHub'],['lightbulb','Proof','A test shows the promise holds, and its lamp goes green.','Opus 5.6']];
const way=a=>a.map(([i,t,l,s,w])=>'<li><span class="sg">'+ic(i)+'</span><b>'+t+'</b><small>'+l+'</small>'+(w?'<span class="tag '+s+'" style="justify-self:start">'+w+'</span>':'<small><strong>'+s+'</strong></small>')+'</li>').join('');
function drawParts(){
  const box=(x,y,w,h,t,l,dash)=>'<rect x="'+x+'" y="'+y+'" width="'+w+'" height="'+h+'" rx="10" style="fill:'+(dash?'none':'var(--sage)')+';stroke:'+(dash?'var(--mu)':'var(--g)')+';stroke-width:2.5'+(dash?';stroke-dasharray:8 6':'')+'"/><text x="'+(x+w/2)+'" y="'+(y+h/2-4)+'" text-anchor="middle" style="fill:var(--p);font:800 20px var(--head)">'+t+'</text><text x="'+(x+w/2)+'" y="'+(y+h/2+20)+'" text-anchor="middle" style="fill:var(--mu);font:15px var(--body)">'+l+'</text>';
  const line=(a,b,c,d,dash)=>'<path d="M'+a+' '+b+'L'+c+' '+d+'" style="stroke:var(--g);stroke-width:4;fill:none'+(dash?';stroke-dasharray:8 7;opacity:.7':'')+'"/>';
  $('parts').innerHTML=line(232,85,372,145)+line(232,245,372,185)+line(588,145,718,65)+line(588,165,718,165)+line(588,185,718,265,1)+line(400,215,380,262)+line(560,215,580,262,1)
   +box(12,45,220,80,'Phone app','Members and ground admins')+box(12,205,220,80,'Portal','Administrators, in a browser')
   +'<rect x="372" y="115" width="216" height="100" rx="10" style="fill:var(--rail);stroke:var(--g);stroke-width:2.5"/><text x="480" y="160" text-anchor="middle" style="fill:#fff;font:800 24px var(--head)">Server</text><text x="480" y="186" text-anchor="middle" style="fill:#d0e0da;font:15px var(--body)">Holds the rules</text>'
   +box(718,25,230,80,'Database','Issues, people and places')+box(718,125,230,80,'Photo store','Every picture')+box(718,225,230,80,'Claude, the AI','Looks at photos and advises',1)
   +box(290,262,180,62,'Email','For accounts only')+box(490,262,180,62,'Push messages','To the phone',1);
}

/* Works today, library, diary: rows from the store */
function groups(rows,by,order){const g={};rows.forEach(r=>(g[r[by]||'Other']??=[]).push(r));return Object.keys(g).sort((a,b)=>(order.indexOf(a)+99)%99-(order.indexOf(b)+99)%99).map(k=>[k,g[k]])}
function drawFeatures(){
  const r=Object.values(S.features).sort((a,b)=>(a.order||0)-(b.order||0));if(!r.length)return;
  $('features').innerHTML=groups(r,'where',['Phone app','Portal','Behind the scenes','The way we build']).map(([k,v])=>'<div class="card" style="margin-bottom:20px"><h2>'+esc(k)+'</h2><div class="tiles">'+v.map(f=>'<div class="tile"><span class="sg">'+ic(f.icon||'check')+'</span><b>'+esc(f.title)+'</b><small>'+esc(f.line)+'</small><small><strong>'+esc(f.since)+'</strong></small></div>').join('')+'</div></div>').join('');
}
function drawLibrary(){
  const r=Object.values(S.library).sort((a,b)=>String(b.date||'').localeCompare(String(a.date||'')));if(!r.length)return;
  $('shelf').innerHTML=groups(r,'kind',['Start here','Designs','Reports and decisions','Guides','Live tools']).map(([k,v])=>'<div class="card" style="margin-bottom:20px"><h2>'+esc(k)+'</h2><div class="tiles">'+v.filter(f=>safe(f.url)).map(f=>'<a class="tile" href="'+esc(f.url)+'" target="_blank" rel="noopener"><span class="sg">'+ic(f.icon||'description')+'</span><b>'+esc(f.title)+'</b><small>'+esc(f.line)+'</small><small>'+(f.date?esc(day(f.date,{day:'numeric',month:'long',year:'numeric'})):'')+'</small></a>').join('')+'</div></div>').join('');
}
function drawDiary(){
  const r=Object.entries(S.diary).sort((a,b)=>b[0].localeCompare(a[0]));if(!r.length)return;
  $('days').innerHTML=r.map(([id,d])=>'<div class="day"><time>'+esc(d.label||day(id,{day:'numeric',month:'short',year:'numeric'}))+'</time><div><h3>'+esc(d.title)+'</h3><ul>'+(d.items||[]).map(i=>'<li>'+link(i.url,i.text)+'</li>').join('')+'</ul></div></div>').join('');
}

/* Roadmap */
const lamp=id=>['proven','built'].includes(S.exits[id]?.state)?S.exits[id].state:'';
const exitId=(m,i)=>m.id+'-'+(i+1);
const ST={building:'Being built',ready:'In the queue',waiting:'Waits its turn',done:'Done'};
function drawMiles(){
  const f=forecast(),order=pace().order||PARTS.map(m=>m.id),opened=new Set([...document.querySelectorAll('.ms[open]')].map(e=>e.id));
  const parts=order.map(id=>PARTS.find(m=>m.id===id)).filter(Boolean),end=f?f.end[1]+4*864e5:0,pct=t=>Math.max(0,Math.min(100,(t-f.now)/(end-f.now)*100));
  $('miles').innerHTML=parts.map(m=>{const x=facts(m.id),done=x.total&&x.done>=x.total,w=f?.[m.id];
    const bar=w&&!done?'<span class="track'+(x.guess?' guess':'')+'" title="Likely done '+esc(span(w))+'"><i style="left:'+pct(w[0])+'%;width:'+Math.max(1.5,pct(w[1])-pct(w[0]))+'%"></i></span>':'<span class="track"></span>';
    const st=(x.stories||[]);
    return'<details class="ms" id="x-'+m.id+'"'+(opened.has('x-'+m.id)?' open':'')+'><summary><span class="sg">'+ic(m.icon)+'</span><span><b>'+esc(m.name)+'</b><small>'+(done?'Finished':w?'Likely done '+esc(span(w)):'')+'</small></span>'+bar+'<span class="cnt">'+(x.total?(x.guess?'about '+x.total:x.done+' of '+x.total):'')+'</span></summary><div class="in"><dl><dt>Why</dt><dd>'+esc(m.why)+'</dd><dt>You will notice</dt><dd>'+esc(m.notice)+'</dd>'+(x.note?'<dt>Right now</dt><dd>'+esc(x.note)+'</dd>':'')+'</dl>'
     +(x.total&&!x.guess?'<div class="bar" role="img" aria-label="'+x.done+' of '+x.total+' pieces done"><i style="width:'+x.done/x.total*100+'%"></i></div>':'')
     +(m.exits.length?'<div><h3>What it promises</h3>'+m.exits.map((t,i)=>{const id=exitId(m,i);return'<div class="ex"><i class="lamp '+lamp(id)+'"></i><div>'+esc(t)+(S.exits[id]?.proof?'<br><small>'+esc(S.exits[id].proof)+'</small>':'')+'</div></div>'}).join('')+'</div>':'')
     +(st.length?'<details><summary>The '+st.length+' pieces of work</summary>'+st.map(s=>'<div class="st"><a href="https://github.com/ossewawiel/munserv/issues/'+Number(s.n)+'" target="_blank" rel="noopener">'+esc(s.t)+'</a><span class="tag '+(s.s in ST?s.s:'')+'">'+(ST[s.s]||'')+'</span></div>').join('')+'</details>':'')+'</div></details>'}).join('');
  const p=pace();
  if(f){
    $('demo-line').textContent='The demo is likely '+span(f.end);$('n-demo').textContent=span(f.end).replace(/^./,c=>c.toUpperCase());
    let o='',d=new Date(f.now);const step=(end-f.now)/864e5>100?1:0;o+='<span style="left:0">Today</span>';
    if(step){d=new Date(d.getFullYear(),d.getMonth()+1,1);while(+d<end){if(pct(+d)>8&&pct(+d)<95)o+='<span style="left:'+pct(+d)+'%">'+d.toLocaleDateString('en-GB',{month:'short'})+'</span>';d.setMonth(d.getMonth()+1)}}
    else{const g=(end-f.now)/864e5>40?14:7;for(let t=f.now+g*864e5;t<end;t+=g*864e5)if(pct(t)<93)o+='<span style="left:'+pct(t)+'%">'+day(new Date(t))+'</span>'}
    $('months').innerHTML=o;
    $('basis').textContent=(p.basis||'')+' '+f.left+' pieces are left, counting the striped parts, which are guesses until they are planned in detail.';
    $('budget').innerHTML=[...new Set([p.budget,...(p.choices||[])])].sort((a,b)=>a-b).map(b=>'<button class="btn b" type="button" data-b="'+Number(b)+'" aria-pressed="'+(b===(budget||p.budget))+'">$'+Number(b)+'</button>').join('');
  }
  const known=PARTS.map(m=>facts(m.id)).filter(x=>x.total&&!x.guess),a=known.reduce((n,x)=>n+x.done,0),t=known.reduce((n,x)=>n+x.total,0);
  if(t){$('n-stories').textContent=a+' of '+t;$('l-stories').textContent='planned pieces of version 1 built'}
}
function drawProof(){
  const ids=D.milestones.flatMap(m=>m.exits.map((_,i)=>exitId(m,i))),n=ids.filter(i=>lamp(i)==='proven').length;
  $('n-proven').textContent=n+' of '+ids.length;$('proof-line').textContent=n===ids.length?'Every lamp is green':n+' of '+ids.length+' lamps '+(n===1?'is':'are')+' green';
  $('sky').innerHTML=D.milestones.map(m=>'<a href="#'+m.id.toLowerCase()+'"><span class="stack">'+m.exits.map((t,i)=>'<i class="lamp '+lamp(exitId(m,i))+'" title="'+esc(t)+'"></i>').join('')+'</span><b>'+esc(m.name)+'</b></a>').join('');
  $('roles').innerHTML=D.roles.map(r=>'<li><i class="lamp '+lamp('R-'+r.toLowerCase().replace(' ','-'))+'"></i>'+r+'</li>').join('');
  $('proof-note').textContent=S.panel.proof?.text||'';
}

/* Factory */
const form=t=>'https://github.com/ossewawiel/munserv/issues/new?title='+encodeURIComponent(t)+'&body='+encodeURIComponent('Sent from the Operation V1 panel. The next factory tick applies this and closes it.');
$('sw-pause').href=form('Switch: pause');$('sw-resume').href=form('Switch: resume');
function drawStory(){const n=$('story').value.replace(/\D/g,'');for(const[id,verb]of[['sw-approve','approve'],['sw-first','first']]){const a=$(id);if(n){a.href=form('Switch: '+verb+' #'+n);a.removeAttribute('aria-disabled')}else{a.removeAttribute('href');a.setAttribute('aria-disabled','true')}}}
$('story').addEventListener('input',drawStory);
function drawFactory(){
  const on=S.panel.demo||{};$('demo-state').textContent=on.text?on.text+(on.updatedAt?' Checked '+when(on.updatedAt)+'.':''):'Nobody wrote down yet whether it is on.';
  const f=S.panel.factory||{};$('factory-state').textContent=f.text?f.text+(f.updatedAt?' Checked '+when(f.updatedAt)+'.':''):'No news recorded yet.';
  const d=S.panel.design,pick=S.decisions.D7?.choice,o=d?.options?.find(x=>x.key===pick);
  $('design').innerHTML='<h2>The look</h2>'+(o?'<p>You picked <strong>'+esc(o.name)+'</strong>. '+esc(o.line)+'</p>':'<p>No look has been picked yet.</p>')+(d?.options?'<div class="row">'+d.options.map(x=>'<button class="btn b" type="button" data-pick="'+esc(x.key)+'" aria-pressed="'+(x.key===pick)+'">'+esc(x.name)+'</button>').join('')+(safe(d.options[0]?.url)?'<a href="'+esc(d.options[0].url.split('#')[0])+'" target="_blank" rel="noopener">See all three</a>':'')+'</div>':'');
}

/* Working plan */
const LABEL={done:'Done',running:'Busy',blocked:'Stuck',changed:'Changed',ready:'Next up',none:'Later'};
const raw=id=>S.steps[id]?.status||null;
const status=s=>raw(s.id)||(s.after.every(a=>raw(a)==='done')?'ready':'none');
const pending={};
function buildSteps(){
  $('stages').innerHTML=D.stages.map(g=>'<div class="card" style="margin-bottom:20px"><h2>'+esc(g.name)+'</h2><p>'+esc(g.blurb)+' <span id="g-'+g.id+'"></span></p><div>'+g.steps.map(s=>'<details class="step" id="'+s.id.toLowerCase()+'"><summary><small>'+s.id+'</small><b>'+esc(s.title)+'</b><span class="tag" id="c-'+s.id+'"></span></summary><div class="in"><p>'+esc(s.goal)+'</p><dl><dt>Finished when</dt><dd>'+esc(s.done)+'</dd><dt>Done by</dt><dd>'+esc(s.run)+'</dd>'+(s.after.length?'<dt>Comes after</dt><dd>'+s.after.map(a=>STEPS.some(x=>x.id===a)?'<a href="#'+a.toLowerCase()+'">'+a+'</a>':a).join(', ')+'</dd>':'')+'<dt>Where it stands</dt><dd id="n-'+s.id+'"></dd></dl><details><summary>The instruction behind it</summary><pre>'+esc(s.prompt)+'</pre></details><div><label for="note-'+s.id+'">Your note to Claude</label><textarea id="note-'+s.id+'" data-step="'+s.id+'" rows="2"></textarea><small id="v-'+s.id+'" aria-live="polite"></small></div></div></details>').join('')+'</div></div>').join('');
  $('later').innerHTML=D.later.map(l=>'<li class="li"><div><b>'+esc(l[1])+'</b><small>'+esc(l[2])+'</small></div></li>').join('');
  $('journey').innerHTML=way(J);$('line').innerHTML=way(L);
}
function paintSteps(){
  for(const g of D.stages)$('g-'+g.id).textContent=g.steps.filter(s=>raw(s.id)==='done').length+' of '+g.steps.length+' done.';
  for(const s of STEPS){const k=status(s),c=$('c-'+s.id);c.className='tag '+k;c.textContent=LABEL[k]||k;$('n-'+s.id).textContent=S.steps[s.id]?.note||'Not started.';
    const t=$('note-'+s.id);if(document.activeElement!==t&&!pending[s.id])t.value=S.steps[s.id]?.ownerNote||''}
}
function drawPast(){
  $('past').innerHTML=D.past.map(p=>'<div class="ex" style="grid-template-columns:44px minmax(0,1fr)"><small>'+p[0]+'</small><div><b>'+esc(p[1])+'</b><br><small>'+esc(S.steps[p[0]]?.note||'Done, no note.')+'</small></div></div>').join('');
  $('decided').innerHTML=D.decisions.map(d=>{const c=S.decisions[d[0]]||{};return'<div class="li"><div><b>'+esc(d[1])+'</b><small>'+esc(d[2][c.choice]||c.choice||'Open')+(c.note?'. '+esc(c.note):'')+'</small></div></div>'}).join('');
}
async function saveNote(id){
  const t=$('note-'+id),v=$('v-'+id),text=t.value;
  if(!db){v.textContent='This view cannot save. Open the page on claude.ai, signed in.';return}
  v.textContent='Saving.';
  try{await db.doc('steps/'+id).set({...(S.steps[id]||{}),ownerNote:text,ownerNoteAt:new Date().toISOString()});v.textContent='Saved.'}
  catch(e){v.textContent='Not saved. Type again to retry.'}
  finally{if(t.value===text)delete pending[id]}
}
document.addEventListener('input',e=>{const id=e.target.dataset?.step;if(!id)return;clearTimeout(pending[id]);pending[id]=setTimeout(()=>saveNote(id),900)});
document.addEventListener('click',async e=>{
  const c=e.target.closest('[data-b]');if(c){budget=Number(c.dataset.b);drawMiles();document.querySelector('[data-b="'+budget+'"]')?.focus();return}
  if(e.target.closest('#f-need')){e.preventDefault();$('need').scrollIntoView({block:'start'});return}
  const b=e.target.closest('[data-pick]');if(!b||!db||b.getAttribute('aria-pressed')==='true')return;b.textContent='Saving.';
  try{await db.doc('decisions/D7').set({choice:b.dataset.pick,updatedAt:new Date().toISOString()})}catch(_){b.textContent='Not saved. Press again.'}});

const paint={steps(){paintSteps();drawPast()},exits(){drawMiles();drawProof()},panel(){drawHome();drawRoad();drawMiles();drawProof();drawFactory()},decisions(){drawFactory();drawPast()},milestones:drawMiles,features:drawFeatures,diary:drawDiary,library:drawLibrary};
buildSteps();drawParts();drawStory();Object.values(paint).forEach(f=>f());route();
(async()=>{
  const say=t=>{$('store').hidden=false;$('store').textContent=t};
  const slow=setTimeout(()=>say('The saved progress is slow to answer. Reload the page if nothing appears.'),10000);
  try{db=await window.claude?.use?.('db')??null}catch(_){db=null}
  if(!db){clearTimeout(slow);say('The saved progress is not available in this view. Open the page on claude.ai, signed in.');return}
  for(const c of Object.keys(S))db.collection(c).limit(200).onSnapshot(q=>{clearTimeout(slow);$('store').hidden=true;const next={};q.docs.forEach(x=>next[x.id]=x.data());S[c]=next;paint[c]()},()=>say('The saved progress stopped answering. Reload the page.'));
})();
}
