// Optional end-to-end test. Requires Playwright with Chromium, no connected device.
const {chromium}=require('playwright');
const {pathToFileURL}=require('node:url');
const assert=require('node:assert/strict');

(async()=>{
  const browser=await chromium.launch({executablePath:process.env.CHROMIUM_PATH||undefined});
  try{
    const p=await browser.newPage({viewport:{width:360,height:690},hasTouch:true,isMobile:true,timezoneId:'Europe/Istanbul',locale:'tr-TR'});
    const errors=[];
    p.on('pageerror',e=>errors.push(e.message));
    p.setDefaultTimeout(3500);
    await p.clock.setFixedTime(new Date('2026-01-07T12:30:05.150+03:00'));
    const url=pathToFileURL('app/src/main/assets/index.html').href;
    await p.goto(url);
    const tap=selector=>p.locator(selector).tap();
    const visible=selector=>p.locator(selector).isVisible();
    const stored=()=>p.evaluate(()=>JSON.parse(localStorage.getItem('weartracker.v1')));
    const jump=page=>tap('[data-page="'+page+'"]');

    await tap('[data-cat="c6"]');
    await p.clock.setFixedTime(new Date('2026-01-07T12:30:07.150+03:00'));
    await jump('calendar');
    const line=await p.locator('.event.running').boundingBox();
    assert.ok(line.y>200&&line.y<610);
    await p.touchscreen.tap(line.x+40,line.y+9); // short entry, within reach below the line
    assert.equal(await p.locator('#logTitle').innerText(),'Aktif görev');
    assert.ok((await p.locator('#logDelete').boundingBox()).y<65);
    await tap('#logDelete');
    assert.ok(await visible('#deleteDialog'));
    await tap('#cancelDelete');
    assert.ok(await visible('#logDialog'));
    assert.equal((await stored()).active.cat,'c6');
    await p.locator('#logNote').fill('Anatomi');
    await tap('#logSave');
    assert.equal((await stored()).active.note,'Anatomi');
    await tap('[data-cal="7"]');
    await tap('.event.running');
    await tap('#logDelete');
    await tap('#confirmDelete');
    assert.equal((await stored()).active,null);
    assert.equal((await stored()).logs.length,0);
    assert.ok(!await visible('#calendarActive'));
    await p.reload();
    assert.ok(!await visible('#editActive'));
    console.log('Short entry, week view, cancel, edit, discard and reload passed.');

    await jump('calendar');
    await tap('#zoomFit');
    assert.ok(await p.locator('#calTimeline').evaluate(e=>e.scrollHeight<=e.clientHeight+1));
    const box=await p.locator('.daycol').boundingBox();
    await p.touchscreen.tap(box.x+40,box.y+box.height*0.35);
    assert.ok(!await visible('#logDelete'));
    assert.equal(await p.locator('#logDuration').innerText(),'00:15:00');
    await tap('#logSave');
    assert.equal((await stored()).logs.length,1);
    await jump('history');
    await tap('#entries .entry strong');
    await tap('#logDelete');
    await p.keyboard.press('Escape');
    assert.ok(await visible('#logDialog'));
    assert.equal((await stored()).logs.length,1);
    await tap('#logDelete');
    await tap('#confirmDelete');
    assert.equal((await stored()).logs.length,0);
    console.log('Fit to screen, empty slot, history row, back and delete passed.');

    await jump('today');
    await tap('[data-cat="c1"]');
    await tap('#editActive');
    await tap('#logDelete');
    await p.evaluate(()=>{Storage.prototype.setItem=()=>{throw Error('No space')}});
    await tap('#confirmDelete');
    assert.ok(await visible('#logError'));
    assert.ok(await visible('#logDialog'));
    assert.equal((await stored()).active.cat,'c1');
    await p.reload();
    await jump('calendar');
    await tap('#calendarActive');
    await tap('#logDelete');
    await p.evaluate(()=>{
      const remote={...d,active:{cat:'c2',start:Date.now()-3000,note:'Saat'}};
      window.AndroidBridge={readTracking:()=>JSON.stringify(remote),saveTracking:()=>{throw Error('stale')}};
    });
    await tap('#confirmDelete');
    assert.match(await p.locator('#logError').innerText(),/değişti/);
    assert.equal((await stored()).active.note,'Saat');
    assert.ok(await p.locator('#logDelete').isDisabled());
    console.log('Failed storage and stale watch edits preserve the record.');

    await p.reload();
    await jump('settings');
    await p.locator('#prefTheme').selectOption('light');
    await p.locator('#prefDay').fill('06:00');
    await jump('calendar');
    await tap('#prev');
    assert.equal(await p.locator('#calDate').inputValue(),'2026-01-06');
    assert.ok(!await visible('#calendarActive'));
    await tap('#calToday');
    assert.ok(await visible('#calendarActive'));
    await p.clock.setFixedTime(new Date('2026-01-08T05:59:00+03:00'));
    await p.evaluate(()=>tick());
    assert.equal(await p.locator('#calDate').inputValue(),'2026-01-07');
    await p.clock.setFixedTime(new Date('2026-01-08T06:02:00+03:00'));
    await p.evaluate(()=>tick());
    assert.equal(await p.locator('#calDate').inputValue(),'2026-01-08');
    await tap('[data-cal="7"]');
    assert.equal(await p.locator('.event.running').count(),2);
    await p.locator('.event.running').first().tap();
    await tap('#logDelete');
    await tap('#confirmDelete');
    assert.equal(await p.locator('.event.running').count(),0);
    assert.equal((await stored()).logs.length,0);
    console.log('Custom day boundary, navigation and cross-midnight deletion passed.');

    await jump('today');
    await tap('[data-cat="c6"]');
    await p.clock.setFixedTime(new Date('2026-01-08T06:07:00+03:00'));
    await tap('#stop');
    assert.equal((await stored()).logs.length,1);
    await jump('history');
    await tap('#histToday');
    await tap('#entries .entry');
    await tap('#endClear');
    await tap('#logSave');
    assert.equal((await stored()).active.cat,'c6');
    assert.equal((await stored()).logs.length,0);
    await tap('#entries .running strong');
    await tap('#endNow');
    await tap('#logSave');
    const completed=await stored();
    assert.equal(completed.active,null);
    assert.equal(completed.logs[0].end-completed.logs[0].start,300000);
    console.log('Stop, reopen and finish keep exactly one five-minute entry.');

    const totals=await p.evaluate(()=>{
      // Friday to Saturday, split at the configured 06:00 day boundary.
      const a=fromDate('2026-01-02'),b=shift(a,3),boundary=shift(a,1);
      const old=d.logs,mode=average;
      d.logs=[{id:'split',cat:'c1',start:boundary-HOUR,end:boundary+4*HOUR}];
      const result=['total','daily','weekday','weekend'].map(value=>{
        average=value;
        return sum(reportAverage(a,b,'c1').ts)/HOUR;
      });
      d.logs=old;average=mode;
      return result;
    });
    assert.deepEqual(totals,[5,5/3,1,2]);
    console.log('Daily averages and workday/weekend split passed.');

    for(const [width,height] of [[320,568],[390,844],[768,1024]]){
      await p.setViewportSize({width,height});
      for(const page of ['today','focus','calendar','history','report','settings']){
        await jump(page);
        if(page==='report')await tap('[data-p="range"]');
        assert.ok(await p.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),page+' overflow at '+width);
      }
    }
    assert.deepEqual(errors,[]);
    console.log('All six screens fit 320, 390 and 768 px viewports.');
  }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
