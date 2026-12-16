// UX regression tests: reachable actions, guarded undo, drafts, favorites and reduced motion.
const {chromium}=require('playwright');
const {pathToFileURL}=require('node:url');
const assert=require('node:assert/strict');
(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||undefined});
  try{
    const p=await browser.newPage({viewport:{width:390,height:760},hasTouch:true,isMobile:true,timezoneId:'Europe/Istanbul',locale:'tr-TR',reducedMotion:'reduce'});
    const errors=[];p.on('pageerror',e=>errors.push(e.message));
    await p.clock.setFixedTime(new Date('2026-12-16T12:30:05.150+03:00'));
    await p.goto(pathToFileURL('app/src/main/assets/index.html').href);
    const tap=s=>p.locator(s).tap(),visible=s=>p.locator(s).isVisible();
    const stored=()=>p.evaluate(()=>JSON.parse(localStorage.getItem('weartracker.v1')));
    const jump=id=>tap('[data-page="'+id+'"]');
    await tap('[data-cat="c6"]');
    await p.clock.setFixedTime(new Date('2026-12-16T12:35:05.150+03:00'));
    await tap('[data-cat="c6"]');
    assert.ok(await visible('#logDialog'));
    assert.equal((await stored()).active.cat,'c6');
    await p.locator('#logNote').fill('Taslak');
    await p.keyboard.press('Escape');
    assert.ok(await visible('#discardDialog'));
    await tap('#keepDraft');
    assert.equal(await p.locator('#logNote').inputValue(),'Taslak');
    await p.evaluate(()=>window.handleBack());
    await tap('#discardDraft');
    assert.equal((await stored()).active.note,'');
    assert.ok(!await visible('#logDialog'));

    // All pages with active tracking show either a fixed dock or the active calendar card.
    for(const name of ['focus','history','report','settings','calendar']){
      await jump(name);
      assert.ok(await visible('#activeDock')||await visible('#calendarActive'),name);
    }
    await jump('settings');await p.locator('#prefHero').selectOption('hidden');
    await jump('today');assert.ok(await visible('#activeDock'));
    await tap('#dockEdit');assert.ok(await visible('#logDialog'));
    await tap('#logCancel');
    await tap('#dockStop');assert.equal((await stored()).active,null);
    assert.equal((await stored()).logs.length,1);
    await tap('#undoFeedback');assert.equal((await stored()).active.cat,'c6');
    assert.equal((await stored()).logs.length,0);
    await tap('#dockEdit');await tap('#logDelete');await tap('#confirmDelete');
    assert.equal((await stored()).active,null);
    await tap('#undoFeedback');assert.equal((await stored()).active.cat,'c6');
    assert.equal((await stored()).logs.length,0);

    // Another device's newer tracking changes must never be overwritten by undo.
    await tap('#dockStop');
    await p.evaluate(()=>{const remote={...d,active:{cat:'c2',start:Date.now(),note:'Saat'}};window.AndroidBridge={readTracking:()=>JSON.stringify(remote),saveTracking:()=>{throw Error('stale')}}});
    await tap('#undoFeedback');
    assert.equal((await stored()).active.cat,'c2');
    assert.match(await p.locator('#feedbackMessage').innerText(),/değişti/);
    await p.reload();

    await jump('settings');await tap('[data-pin="c14"]');
    assert.deepEqual((await stored()).prefs.pinned,['c14']);
    await jump('today');
    assert.equal(await p.locator('#tiles button').first().getAttribute('data-cat'),'c14');
    await p.locator('#search').fill('Ders');assert.equal(await p.locator('#tiles button').count(),1);
    await tap('#clearSearch');assert.equal(await p.locator('#tiles button').count(),15);
    assert.equal(await p.locator('#today').evaluate(e=>getComputedStyle(e).animationName),'none');
    await p.reload();assert.equal(await p.locator('#tiles button').first().getAttribute('data-cat'),'c14');
    await jump('settings');await p.locator('#prefHero').selectOption('full');
    await jump('today');
    await p.evaluate(()=>window.scrollTo(0,document.body.scrollHeight));
    await p.waitForFunction(()=>!document.querySelector('#activeDock').hidden);
    const prior=await p.evaluate(()=>scrollY);
    await jump('history');await jump('today');
    assert.ok(Math.abs(await p.evaluate(()=>scrollY)-prior)<5);
    assert.deepEqual(errors,[]);
    console.log('Active-tile edit, draft protection, reachable dock, undo, stale-device guard, favorites, reduced motion and scroll restoration passed.');

    if(process.env.UX_SCREENSHOTS){
      await p.evaluate(()=>{window.scrollTo(0,0);$('feedback').hidden=true});
      await p.screenshot({path:'../polished-home.png'});
      await jump('report');await p.screenshot({path:'../polished-report.png'});
      await jump('settings');await p.locator('#prefTheme').selectOption('light');
      await jump('today');await p.evaluate(()=>window.scrollTo(0,0));
      await p.screenshot({path:'../polished-light.png'});
    }
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
