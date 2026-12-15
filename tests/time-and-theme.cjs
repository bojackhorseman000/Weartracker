const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const html=fs.readFileSync('app/src/main/assets/index.html','utf8');
const js=html.match(/<script>([\s\S]*?)<\/script>/)[1];
const prefix=js.slice(0,js.indexOf('function nav(p)'));
let ctx=vm.createContext({localStorage:{getItem:()=>null,setItem:()=>{}},document:{getElementById:()=>({})},alert:()=>{},render:()=>{}});
vm.runInContext(prefix,ctx);
const run=s=>vm.runInContext(s,ctx);
assert.equal(run("cleanPrefs({theme:'light'}).theme"),'light');
assert.equal(run("cleanPrefs({}).theme"),'dark');
assert.equal(run("cleanPrefs({theme:'unknown'}).theme"),'dark');
assert.equal(run("d=defaults(); let n=Date.now(); d.logs=[{id:'plan',cat:'c0',start:n+60000,end:n+120000,note:''}]; validate(d).logs.length"),1);
assert.equal(run("sum(totals(n,n+180000,n))"),0);
assert.equal(run("sum(totals(n,n+180000,n+90000))"),30000);
assert.equal(run("d.active={cat:'c1',start:n}; validate(d).active.cat"),'c1');
assert.equal(run("all(n+90000).find(l=>l.id==='active').end"),run("n+60000"));
assert.equal(run("settleActive(n+90000)"),true);
assert.equal(run("d.active"),null);
assert.equal(run("d.logs.find(l=>l.cat==='c1').end"),run("n+60000"));
assert.equal(run("validate(d).logs.length"),2);
assert.throws(()=>run("validate({...d,logs:[...d.logs,{id:'bad',cat:'c0',start:n+70000,end:n+100000}]})"),/Çakışan/);
assert.ok(html.includes(':root.light')&&html.includes('id="prefTheme"'));
console.log('Future entries, elapsed totals, active timer boundary, backup validation and theme preferences passed.');

run("d=defaults(); d.active={cat:'c0',start:n-120000,note:'original'}");
run("editEntry('active','c6',n-180000,null,'fizyoloji',n)");
assert.equal(run("d.active.cat"),'c6');
assert.equal(run("d.active.start"),run("n-180000"));
assert.equal(run("all(n).find(l=>l.id==='active').note"),'fizyoloji');
assert.equal(run("validate(d).active.note"),'fizyoloji');
assert.equal(run("d.logs.length"),0);
run("editEntry('active','c6',n-180000,n+60000,'fizyoloji',n)");
assert.equal(run("d.active"),null);
assert.equal(run("d.logs[0].end"),run("n+60000"));
assert.equal(run("d.logs[0].note"),'fizyoloji');
assert.throws(()=>run("editEntry(null,'c1',n-1000,null,'',n)"),/çakışıyor/);
run("d=defaults();editEntry(null,'c2',n-60000,null,'meal',n)");
assert.equal(run("d.active.note"),'meal');
assert.throws(()=>run("editEntry(null,'c2',n-30000,null,'',n)"),/çakışıyor/);
run("d.logs=[{id:'past',cat:'c0',start:n-240000,end:n-120000,note:''}]");
assert.throws(()=>run("editEntry('active','c1',n-180000,null,'',n)"),/çakışıyor/);
assert.equal(run("d.active.cat"),'c2');
console.log('Active record edits, open ends, notes, completion and collision tests passed.');

run("d=defaults();d.logs=[{id:'old',cat:'c0',start:n-360000,end:n-300000},{id:'recent',cat:'c1',start:n-120000,end:n-55001}]");
assert.equal(run("previousLogEnd(occupiedForEntry(null,n),n,false)"),run("n-55001"));
assert.equal(run("entryTimeProblem(null,n-55001,n,n)"),'');
assert.match(run("entryTimeProblem(null,n-55002,n,n)"),/çakışıyor/);
run("var mockLogFields={logStart:{value:''},logEnd:{value:''}};var oldGetter=document.getElementById;document.getElementById=id=>mockLogFields[id]||oldGetter(id);setLogTime('logStart',n-55001);setLogTime('logEnd',n)");
assert.equal(run("getLogTime('logStart')"),run("n-55001"));
assert.equal(run("getLogTime('logEnd')"),run("n"));
assert.equal(run("entryTimeProblem(null,getLogTime('logStart'),getLogTime('logEnd'),n)"),'');
run("document.getElementById=oldGetter;d.active={cat:'c6',start:n-30000}");
assert.equal(run("latestLogGap(occupiedForEntry(null,n),n-120000,n,300000).start"),run("n-55001"));
assert.equal(run("latestLogGap(occupiedForEntry(null,n),n-120000,n,300000).end"),run("n-30000"));
assert.equal(run("latestLogGap(occupiedForEntry(null,n),n-30000,n,300000)"),null);
assert.equal(run("previousLogEnd(occupiedForEntry('recent',n),n,false)"),run("n-300000"));
assert.equal(run("previousLogEnd(occupiedForEntry(null,n),n-55001,false)"),null);
run("editLog='active';originalLog={...d.active}");
assert.equal(run("loggedRecordChanged()"),false);
run("d.active={cat:'c1',start:n-20000}");
assert.equal(run("loggedRecordChanged()"),true);
run("editLog=null;originalLog=null");
console.log('Last-record shortcut, exact timestamp preservation and conflict-free gap selection passed.');

run("d=defaults();d.logs=[{id:'a',cat:'c0',start:n-120000,end:n-60000},{id:'b',cat:'c1',start:n-60000,end:n+60000}];d.active=null");
assert.equal(run("sum(totals(n-180000,n+120000,n))"),120000);
assert.equal(run("totals(n-180000,n+120000,n).find(c=>c.id==='c1').ms"),60000);
assert.equal(run("sum(totals(n+1000,n+120000,n))"),0);
assert.ok(html.includes('class="navglyph"')&&html.includes('prefers-reduced-motion'));
console.log('Optimized totals and interface checks passed.');

run("d=defaults();d.focus.settings.track=true;d.focus.settings.work=1;focusReady('work')");
assert.equal(run("focusStart(n)"),true);
assert.equal(run("d.active.cat"),'c6');
assert.equal(run("focusAdvance(n+120000,false)"),true);
assert.equal(run("d.logs[0].end"),run("n+60000"));
assert.equal(run("d.focus.phase"),'rest');
assert.equal(run("d.focus.completed"),1);
assert.equal(run("d.active"),null);
run("focusStart(n+120000);focusPause(n+150000)");
assert.equal(run("d.focus.status"),'paused');
assert.equal(run("d.active"),null);
assert.equal(run("d.logs[1].cat"),'c12');
assert.equal(run("validate(d).focus.completed"),1);
run("d=defaults();d.focus.settings.every=1;d.focus.settings.work=1;focusReady('work');focusStart(n);focusAdvance(n+60000,false)");
assert.equal(run("d.focus.phase"),'long');
assert.equal(run("validate(d).focus.status"),'ready');
console.log('Focus timing, pause, long break and backup checks passed.');

run("d=defaults();d.active={cat:'c3',start:n-60000,note:'manual'};d.focus.settings.work=1;focusReady('work')");
assert.equal(run("d.focus.settings.track"),false);
assert.equal(run("focusStart(n)"),true);
assert.equal(run("d.active.cat"),'c3');
assert.equal(run("d.focus.link"),null);
assert.equal(run("focusAdvance(n+60000,false)"),true);
assert.equal(run("d.active.cat"),'c3');
assert.equal(run("d.logs.length"),0);
run("focusStart(n+60000);focusPause(n+70000);focusReset(n+80000)");
assert.equal(run("d.active.cat"),'c3');
assert.equal(run("d.logs.length"),0);
assert.equal(run("validate(d).focus.settings.track"),false);
run("d=defaults();d.logs=[{id:'planned',cat:'c0',start:n-1000,end:n+120000,note:''}]");
assert.equal(run("focusStart(n)"),true);
assert.equal(run("d.active"),null);
console.log('Independent focus timer preserves manual tracking and works during planned entries.');

run("d=defaults();var s0=JSON.parse(JSON.stringify(d));var wa=JSON.parse(JSON.stringify(d));wa.logs=[{id:'w',cat:'c6',start:n-240000,end:n-180000,note:''}];d.logs=[{id:'p',cat:'c0',start:n-120000,end:n-60000,note:''}]");
assert.equal(run("mergeWearState(d,wa,null,n).logs.length"),2);
run("var common=mergeWearState(d,wa,null,n);d=JSON.parse(JSON.stringify(common));wa=JSON.parse(JSON.stringify(common));wa.logs=wa.logs.filter(l=>l.id!=='w')");
assert.equal(run("mergeWearState(d,wa,common,n).logs.length"),1);
run("wa=JSON.parse(JSON.stringify(common));wa.logs[0].end+=1000;d.logs[0].end+=2000");
assert.throws(()=>run("mergeWearState(d,wa,common,n)"),/farklı/);
run("d=defaults();wa=JSON.parse(JSON.stringify(d));wa.active={cat:'c6',start:n-30000,note:''}");
assert.equal(run("mergeWearState(d,wa,null,n).active.cat"),'c6');
run("d.active={cat:'c0',start:n-20000,note:''}");
assert.equal(run("mergeWearState(d,wa,null,n).active.cat"),"c0");
assert.equal(run("mergeWearState(d,wa,null,n).logs[0].cat"),"c6");
console.log('Wear synchronization merge, deletions and conflict tests passed.');

run("d=defaults();wa=JSON.parse(JSON.stringify(d));d.logs=[{id:'p',cat:'c0',start:n-120000,end:n-30000,note:''}];wa.logs=[{id:'w',cat:'c1',start:n-90000,end:n-10000,note:''}]");
assert.throws(()=>run("mergeWearState(d,wa,null,n)"),/Çakışan/);
run("d=defaults();d.active={cat:'c6',start:n-120000,note:'ders'};common=JSON.parse(JSON.stringify(d));wa=JSON.parse(JSON.stringify(d));wa.active=null;wa.logs=[{id:'done',cat:'c6',start:n-120000,end:n-1000,note:'ders'}]");
assert.equal(run("mergeWearState(d,wa,common,n).active"),null);
assert.equal(run("mergeWearState(d,wa,common,n).logs[0].note"),'ders');

run("d=defaults();wa=JSON.parse(JSON.stringify(d));d.active={cat:'c0',start:n-30000,note:''};wa.active={cat:'c6',start:n-30000,note:''}");
assert.throws(()=>run("mergeWearState(d,wa,null,n)"),/Aktif kayıt/);
run("d=defaults();wa=JSON.parse(JSON.stringify(d));d.logs=[{id:'phone',cat:'c0',start:n-90000,end:n-60000,note:''}];wa.logs=[{id:'watch',cat:'c0',start:n-90000,end:n-60000,note:''}]");
assert.equal(run("mergeWearState(d,wa,null,n).logs.length"),1);
run("d=defaults();wa=JSON.parse(JSON.stringify(d));d.active={cat:'c6',start:n-90000,note:''};wa.active={cat:'c6',start:n-60000,note:''}");
assert.equal(run("mergeWearState(d,wa,null,n).active.start"),run("n-90000"));
run("document.querySelector=()=>null; d=defaults();wa=JSON.parse(JSON.stringify(d));wa.logs=[{id:'first',cat:'c0',start:n-90000,end:n-60000,note:''}];var req={token:'retry-token',state:wa,base:null};var ack=wearSync(req)");
assert.equal(run("ack.ok"),true);
run("d.logs.push({id:'later',cat:'c1',start:n-30000,end:n-10000,note:''})");
assert.equal(run("wearSync(req).state.logs.length"),1);
assert.equal(run("d.logs.length"),2);
console.log('Concurrent active transition, duplicate record and retry receipt checks passed.');

assert.ok(html.includes('ar.push(reportColor(c.color)')&&html.includes('bar.style.background=reportColor(c.color)'));

// Deleting is different from stopping. Never turn the discarded time into a log.
run(`
  d=defaults(); d.focus.settings.track=true; focusStart(n-12000);
  d.logs=[{id:'past',cat:'c0',start:n-120000,end:n-60000,note:'keep'}];
  editLog='active';originalLog={...d.active};
  var beforeDelete=JSON.stringify(d);
  localStorage.setItem=()=>{throw Error('full')};
`);
assert.throws(()=>run("commitEntry(true)"),/kaydedilemedi/);
assert.equal(run("JSON.stringify(d)"),run("beforeDelete"));
assert.equal(run("focusOwn()"),true);
run("localStorage.setItem=()=>{};commitEntry(true)");
assert.equal(run("d.active"),null);
assert.equal(run("d.focus.link"),null);
assert.equal(run("d.focus.status"),'running');
run("focusAdvance(n+30*MIN,false)");
assert.equal(run("d.logs.length"),1);
assert.equal(run("d.logs[0].note"),'keep');
assert.throws(()=>run("commitEntry(true)"),/değişti/);
run("editLog='past';originalLog={...d.logs[0]};d.logs[0].note='changed'");
assert.throws(()=>run("commitEntry(true)"),/değişti/);
run("originalLog={...d.logs[0]};d.active={cat:'c2',start:n-3000};commitEntry(true)");
assert.equal(run("d.logs.length"),0);
assert.equal(run("d.active.cat"),'c2');
assert.throws(()=>run("validate({...d,logs:[{id:'active',cat:'c1',start:n-60000,end:n-50000}]})"),/Geçersiz/);
console.log('Deletion, focus unlinking, failed persistence and stale editor checks passed.');

run(`
  d=defaults();d.active={cat:'c6',start:n-50000,note:''};
  editLog='active';originalLog={...d.active};nativeBase=JSON.stringify(d);
  var disk=nativeBase;
  globalThis.AndroidBridge={
    readTracking:()=>disk,
    saveTracking:()=>{throw Error('unexpected unguarded write')},
    saveEntry:()=> 'stale'
  };
`);
assert.throws(()=>run("commitEntry(true)"),/kaydedilemedi/);
assert.equal(run("d.active.cat"),'c6');
run("disk=JSON.stringify({...d,active:{cat:'c0',start:n-3000,note:'remote'}})");
assert.throws(()=>run("commitEntry(true)"),/değişti/);
assert.equal(run("d.active.note"),'remote');
assert.equal(run("d.logs.length"),0);
run("delete globalThis.AndroidBridge;nativeBase='';editLog=null;originalLog=null");
console.log('Concurrent watch replacement and compare-before-save checks passed.');
