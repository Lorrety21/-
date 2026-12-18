'use strict'
const $=id=>document.getElementById(id)
const audio=$('audio')
const icons={
 play:'M7 4L20 12 7 20Z',pause:'M6 4H10V20H6ZM14 4H18V20H14Z',
 next:'M4 5L15 12 4 19ZM18 5H20V19H18Z',prev:'M20 5L9 12 20 19ZM4 5H6V19H4Z',
 shuffle:'M3 6H5Q8 6 11 12T18 18H21M18 15L21 18 18 21M3 18H5Q7 18 9 15M14 8Q16 6 18 6H21M18 3L21 6 18 9',
 repeat:'M4 12V9Q4 6 7 6H20L17 3M20 6L17 9M20 12V15Q20 18 17 18H4L7 21M4 18L7 15',
 left:'M15 5L8 12 15 19',right:'M9 5L16 12 9 19',plus:'M5 12H19M12 5V19',
 sound:'M3 10V14M7 6V18M12 2V22M17 7V17M21 10V14',close:'M5 5L19 19M5 19L19 5',
 search:'M18 10A8 8 0 1 1 2 10A8 8 0 1 1 18 10M16 16L22 22',
 sort:'M4 6H20M4 12H15M4 18H10',queue:'M3 5H21M3 12H13M3 19H13M17 12L22 16 17 20Z',
 volume:'M3 9H7L12 5V19L7 15H3ZM16 9Q19 12 16 15M19 6Q24 12 19 18',
 mute:'M3 9H7L12 5V19L7 15H3ZM16 9L22 15M16 15L22 9',
 heart:'M12 21L3 12C-2 5 7 0 12 6C17 0 26 5 21 12Z',
 more:'M4 12h.2M12 12h.2M20 12h.2'
}
const icon=(k,fill=false)=>`<svg viewBox="0 0 24 24" aria-hidden="true" fill="${fill||['play','pause','next','prev'].includes(k)?'currentColor':'none'}" stroke="currentColor" stroke-width="${k==='more'?3.3:1.75}" stroke-linecap="round" stroke-linejoin="round"><path d="${icons[k]}"/></svg>`
document.querySelectorAll('[data-icon]').forEach(n=>n.innerHTML=icon(n.dataset.icon))
const esc=s=>String(s).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;')
const time=n=>Math.floor(n/60)+':'+String(Math.floor(n%60)).padStart(2,'0')
const saved=k=>JSON.parse(localStorage.getItem('spektr.'+k)||'[]')
const save=(k,v)=>localStorage.setItem('spektr.'+k,JSON.stringify(v))
const titles={all:'Медиатека',fav:'Избранное',recent:'История',own:'Мои MP3',queue:'Очередь'}
const mixes=[
 ['Ночной драйв','Рэп и мощные биты','Хип-хоп и R&B','Биты'],
 ['Вне суеты','Спокойный лоу-фай','Лоу-фай'],
 ['До рассвета','Электроника и поп','Электроника','Поп']]
let tab='all', genre='', mix=0, library=[], personal=[], shown=[], queue=[], pos=-1, current=null
let favorites=saved('fav'),recent=saved('recent'),failed=false,random=false,noticeTimer
function toast(text){
 clearTimeout(noticeTimer)
 $('toast').textContent=text
 $('toast').hidden=false
 noticeTimer=setTimeout(()=>$('toast').hidden=true,3200)
}
function heart(id){
 const liked=favorites.includes(id)
 return `<button data-like="${id}" title="${liked?'Убрать из избранного':'В избранное'}" class="${liked?'on':''}">${icon('heart',liked)}</button>`
}
function cover(t){
 return `<img alt="" loading="lazy" src="/img/${t.cover||t.id}.webp">`
}
function meta(t){
 return `<span class="meta"><span class="text title">${esc(t.title)}</span><small class="text">${esc(t.artist)}</small></span>`
}
function playing(){return !audio.paused&&!audio.ended}
function highlight(){
 $('play').innerHTML=icon(playing()?'pause':'play')
 $('play').title=playing()?'Пауза':'Играть'
 for(const r of $('rows').children){
  if(!r.dataset.id)continue
  const on=r.dataset.id===String(current?.id)&&(tab!=='queue'||+r.dataset.index===pos)
  r.classList.toggle('current',on)
  r.querySelector('.num').innerHTML=on&&playing()?icon('sound'):String(+r.dataset.index+1)
 }
}
function drawPlayer(){
 const t=current||library[0]||personal[0]
 if(!t)return
 $('track').innerHTML=cover(t)+meta(t)+heart(t.id)
 $('duration').textContent=time(t.seconds)
 highlight()
}
function draw(){
 const all=[...library,...personal]
 const byId=new Map(all.map(t=>[t.id,t]))
 const base={all,own:personal,fav:favorites.map(id=>byId.get(id)).filter(Boolean),
 recent:recent.map(id=>byId.get(id)).filter(Boolean),queue}[tab]
 const q=$('query').value.toLowerCase().trim()
 const genres=[...new Set(base.map(t=>t.genre))]
 if(!genres.includes(genre))genre=''
 shown=base.filter(t=>(!genre||t.genre===genre)&&(t.artist+' '+t.title).toLowerCase().includes(q))
 const sort=$('sort').value
 if(sort)shown.sort((a,b)=>sort==='seconds'?a.seconds-b.seconds:a[sort].localeCompare(b[sort],'ru'))
 $('hero').hidden=tab!=='all'||!!q
 $('heading').textContent=titles[tab]
 $('count').textContent=shown.length
 $('genres').hidden=tab==='queue'||genres.length<2
 $('genres').innerHTML=['',...genres].map(g=>`<button class="${g===genre?'on':''}" data-genre="${esc(g)}">${esc(g||'Все')}</button>`).join('')
 $('rows').innerHTML=shown.map((t,i)=>`<div class="row" data-id="${t.id}" data-index="${i}">
 <button class="num" title="Воспроизвести">${i+1}</button><button class="name">${cover(t)}${meta(t)}</button>
 <span class="text artist">${esc(t.artist)}</span><span class="text genre">${esc(t.genre)}</span>
 ${heart(t.id)}<time>${time(t.seconds)}</time><button data-more="${i}" title="Действия">${icon('more')}</button></div>`).join('')
 if(!shown.length){
  const [msg,key,label]=failed&&tab==='all'?['Каталог MySQL недоступен','retry','Повторить']:
   q||genre?['Ничего не найдено','reset','Сбросить фильтры']:
   tab==='own'?['Здесь появятся ваши записи','upload','Добавить MP3']:
   ['Здесь пока нет треков','home','Перейти в медиатеку']
  $('rows').innerHTML=`<div class="empty">${msg}<button id="${key}">${label}</button></div>`
  $(key).onclick=()=>key==='retry'?load():key==='upload'?$('importer').showModal():switchTab(key==='reset'?tab:'all')
 }
 document.querySelectorAll('nav button').forEach(n=>n.classList.toggle('active',n.dataset.tab===tab))
 $('queue').classList.toggle('on',tab==='queue')
 drawPlayer()
}
function switchTab(name){
 tab=name;genre='';$('query').value='';$('sort').value=''
 $('query').disabled=$('sort').disabled=tab==='queue'
 draw();window.scrollTo(0,0)
}
function changeMix(n){
 mix=(n+mixes.length)%mixes.length
 const [title,subtitle]=mixes[mix]
 $('mix').textContent=title
 $('subtitle').textContent=subtitle+'  ·  '+(mix===1?20:40)+' треков'
 $('hero').style.backgroundImage='url(/img/mix'+mix+'.webp)'
 $('dots').innerHTML=mixes.map((m,i)=>`<button data-mix="${i}" class="${i===mix?'on':''}" title="${m[0]}"></button>`).join('')
}
function shuffle(a){
 for(let i=a.length-1;i>0;i--){
  const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]]
 }
 return a
}
function start(list,index=0){
 if(!list.length)return toast('Нет треков для воспроизведения')
 queue=list.slice()
 original=[];if(random){const [first]=queue.splice(index,1);original=queue.slice();queue=[first,...shuffle(queue)];index=0}
 go(index)
}
function go(i){
 if(!queue.length)return
 pos=(i+queue.length)%queue.length
 current=queue[pos]
 audio.src=current.url||'/audio/'+String(current.id).padStart(3,'0')+'.mp3'
 resume()
 drawPlayer()
 if(tab==='queue')draw()
}
function resume(){
 audio.play().catch(e=>{if(e.name!=='AbortError')toast('Не удалось воспроизвести запись')})
}
function toggle(){
 if(!current)return queue.length?go(0):start(shown)
 if(playing())audio.pause();else resume()
}
function playMix(mixed){
 const tracks=library.filter(t=>mixes[mix].slice(2).includes(t.genre))
 random=mixed;$('shuffle').classList.toggle('on',random)
 start(tracks,mixed?Math.floor(Math.random()*tracks.length):0)
}
function bar(n){n.style.setProperty('--pct',n.value/n.max*100+'%')}
audio.onplaying=()=>{
 recent=[current.id,...recent.filter(id=>id!==current.id)].slice(0,150)
 save('recent',recent)
 if(tab==='recent')draw()
 highlight()
}
audio.onpause=highlight
audio.onended=()=>{if(pos+1<queue.length)go(pos+1);else highlight()}
audio.ontimeupdate=()=>{
 $('elapsed').textContent=time(audio.currentTime)
 $('seek').value=audio.duration?1000*audio.currentTime/audio.duration:0
 bar($('seek'))
}
$('seek').oninput=()=>{if(Number.isFinite(audio.duration))audio.currentTime=audio.duration*$('seek').value/1000;bar($('seek'))}
$('level').oninput=()=>{
 audio.volume=$('level').value/100;audio.muted=false
 $('mute').innerHTML=icon(audio.volume?'volume':'mute');bar($('level'))
}
$('level').oninput()
$('mute').onclick=()=>{audio.muted=!audio.muted;$('mute').innerHTML=icon(audio.muted?'mute':'volume')}
$('play').onclick=toggle
$('prev').onclick=()=>go(pos-1)
$('next').onclick=()=>go(pos+1)
$('repeat').onclick=()=>{audio.loop=!audio.loop;$('repeat').classList.toggle('on',audio.loop)}
let original=[]
$('shuffle').onclick=()=>{
 random=!random;$('shuffle').classList.toggle('on',random)
 if(random){
  original=queue.slice(pos+1)
  queue.splice(pos+1,original.length,...shuffle(original.slice()))
 }else if(original.length){
  const tail=queue.slice(pos+1)
  tail.sort((a,b)=>original.indexOf(a)-original.indexOf(b))
  queue.splice(pos+1,tail.length,...tail);original=[]
 }
 if(tab==='queue')draw()
}
$('queue').onclick=()=>switchTab(tab==='queue'?'all':'queue')
$('listen').onclick=()=>playMix(false)
$('random').onclick=()=>playMix(true)
$('left').onclick=()=>changeMix(mix-1)
$('right').onclick=()=>changeMix(mix+1)
$('query').oninput=draw
$('sort').onchange=draw
function menu(button,t){
 const box=$('popup')
 box.innerHTML=''
 function action(label,fn){
  const item=document.createElement('button');item.textContent=label;item.onclick=fn;box.append(item)
 }
 action('Слушать следующим',()=>{queue.splice(pos+1,0,t);toast('Трек будет следующим');if(tab==='queue')draw()})
 action('В конец очереди',()=>{queue.push(t);toast('Добавлено в очередь');if(tab==='queue')draw()})
 if(t.url)action('Удалить из моих MP3',async()=>{
  if(!confirm('Убрать запись из этого браузера?'))return
  await store('delete',t.id)
  if(current===t){audio.pause();audio.removeAttribute('src');audio.load();current=null;pos=-1;queue=[]}
  else {if(pos>=0)pos-=queue.slice(0,pos).filter(v=>v===t).length;queue=queue.filter(v=>v!==t)}
  personal=personal.filter(v=>v!==t);URL.revokeObjectURL(t.url);draw()
 })
 box.hidden=false
 const r=button.getBoundingClientRect()
 box.style.right=Math.max(8,innerWidth-r.right)+'px'
 box.style.top=Math.max(8,Math.min(innerHeight-box.offsetHeight-8,r.top-box.offsetHeight))+'px'
}
document.addEventListener('click',e=>{
 const button=e.target.closest('button')
 $('popup').hidden=true
 if(!button)return
 const d=button.dataset
 if(d.tab)switchTab(d.tab)
 if(d.mix!==undefined)changeMix(+d.mix)
 if(d.genre!==undefined){genre=d.genre;draw()}
 if(d.like){
  const id=Number(d.like)||d.like
  favorites=favorites.includes(id)?favorites.filter(x=>x!==id):[id,...favorites]
  save('fav',favorites);draw()
 }else if(d.more!==undefined)menu(button,shown[+d.more])
 else if(button.closest('.row')){
  const i=+button.closest('.row').dataset.index
  if(current===shown[i]&&(tab!=='queue'||pos===i))toggle()
  else if(tab==='queue')go(i)
  else start(shown,i)
 }
})
document.onkeydown=e=>{
 if(e.key==='Escape')$('popup').hidden=true
 if(e.code==='Space'&&e.target===document.body){e.preventDefault();toggle()}
}
async function load(){
 try{
  const result=await fetch('/api/tracks')
  if(!result.ok)throw Error()
  library=await result.json();failed=false
 }catch{failed=true}
 draw()
}
// Keep user-selected files in this browser only.
const database=new Promise((resolve,reject)=>{
 const request=indexedDB.open('spektr',1)
 request.onupgradeneeded=()=>request.result.createObjectStore('songs',{keyPath:'id'})
 request.onsuccess=()=>resolve(request.result)
 request.onerror=()=>reject(request.error)
})
async function store(method,value){
 const db=await database
 return new Promise((resolve,reject)=>{
  const tx=db.transaction('songs',method==='getAll'?'readonly':'readwrite')
  const req=tx.objectStore('songs')[method](value)
  tx.oncomplete=()=>resolve(req.result)
  tx.onabort=()=>reject(tx.error)
 })
}
function addLocal(t){personal.push({...t,url:URL.createObjectURL(t.file)})}
function readFile(file){
 return new Promise((resolve,reject)=>{
  const probe=new Audio(), url=URL.createObjectURL(file)
  probe.preload='metadata'
  probe.onerror=()=>{URL.revokeObjectURL(url);reject(probe.error.message)}
  probe.onloadedmetadata=()=>{
   URL.revokeObjectURL(url)
   if(!Number.isFinite(probe.duration)||!probe.duration)return reject("Invalid duration")
   const parts=file.name.slice(0,-4).split(/\s+[-–—]\s+/)
   const artist=parts.length>1?parts.shift():'Мои MP3'
   resolve({file,id:'local-'+crypto.randomUUID(),title:parts.join(' - '),artist,genre:'Мои MP3',
    seconds:Math.round(probe.duration),cover:1+personal.length%100})
  }
  probe.src=url
 })
}
$('add').onclick=()=>$('importer').showModal()
document.querySelector('.close').onclick=()=>$('importer').close()
for(const key of ['files','folder']){
 $(key+'Btn').onclick=()=>$(key).click()
 $(key).onchange=async e=>{
  let added=0,skipped=0
  for(const file of e.target.files){
   if(!/\.mp3$/i.test(file.name)||personal.some(t=>t.file.name===file.name&&t.file.size===file.size)){skipped++;continue}
   try{
    const track=await readFile(file)
    await store('put',track);addLocal(track);added++
   }catch(error){console.warn(error);skipped++}
   $('report').textContent='Добавлено: '+added
  }
  e.target.value='';$('report').textContent='';$('importer').close()
  switchTab('own');toast('Добавлено: '+added+' · Пропущено: '+skipped)
 }
}
changeMix(0)
load()
store('getAll').then(list=>{list.forEach(addLocal);draw()}).catch(()=>toast('Хранилище браузера недоступно'))
