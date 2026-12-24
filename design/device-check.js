const { _android } = require('playwright'), { execSync } = require('child_process'), fs = require('fs');
const [, , api, apk] = process.argv, OUT = '/tmp/dc/out', PKG = 'com.daygroups.app.dev'; fs.mkdirSync(OUT, { recursive: true });
const sh = c => { try { return execSync(`adb ${c}`, { encoding: 'utf8', timeout: 60000 }); } catch (e) { return 'ERR ' + e.message; } };
const wait = ms => new Promise(r => setTimeout(r, ms)); let n = 0; const lines = [], say = s => { console.log(s); lines.push(s); fs.writeFileSync(OUT + '/log.txt', lines.join('\n')); };
const snap = name => { const f = `${OUT}/${String(++n).padStart(2, '0')}-${name}.png`; execSync(`adb exec-out screencap -p > ${f}`, { shell: '/bin/bash' }); };
const step = async (name, fn) => { try { const r = await fn(); say(`ok   ${name} ${r === undefined ? '' : JSON.stringify(r).slice(0, 300)}`); } catch (e) { say(`FAIL ${name}: ${String(e.message).split('\n')[0].slice(0, 300)}`); try { snap('fail-' + name.replace(/\W+/g, '-')); } catch {} } };
(async () => {
  say(sh(`install -r -g ${apk}`).trim()); sh('logcat -c'); sh('shell settings put system screen_off_timeout 1800000');
  const series = async (tag, k, gap = 1000) => { const t0 = Date.now(); for (let i = 0; i < k; i++) { snap(`${tag}-${Math.round((Date.now() - t0) / 100) / 10}s`); await wait(gap); } };
  const start = (extra = '') => sh(`shell am start -W -n ${PKG}/com.daygroups.app.ui.MainActivity ${extra}`);
  say(start().replace(/\n/g, ' | ')); await wait(12000); snap('first');
  say('webview: ' + (sh('shell dumpsys webviewupdate').match(/Current WebView package.*/) || [''])[0]);
  const [d] = await _android.devices(); let page = null;
  const attach = async () => { const w = await d.webView({ pkg: PKG }, { timeout: 25000 }); page = await w.page(); page.on('pageerror', e => say('PAGE ERROR ' + e.message)); page.on('console', m => m.type() === 'error' && say('CONSOLE ' + m.text() + ' ' + (m.location().url || ''))); };
  await step('attach', attach);
  const act = (name, ...a) => page.evaluate(([n, a]) => { const r = JSON.parse(LedgerApp.act(n, JSON.stringify(a))); return { ok: r.ok, label: r.label, error: r.error }; }, [name, a]);
  const state = f => page.evaluate(f => new Function('s', 'return ' + f)(JSON.parse(LedgerApp.state())), f);
  const box = async h => { const l = page.locator(`[data-do="${h}"]:visible`).first(); await l.waitFor({ timeout: 8000 }); await l.scrollIntoViewIfNeeded({ timeout: 4000 }).catch(() => {}); return l.boundingBox(); };
  const dpr = async () => page.evaluate(() => devicePixelRatio);
  const press = async (h, ms = 60) => { const b = await box(h), k = await dpr(), x = Math.round((b.x + b.width / 2) * k), y = Math.round((b.y + b.height / 2) * k); sh(`shell input swipe ${x} ${y} ${x} ${y} ${ms}`); await wait(1300); };
  if (page) {
    await step('empty state', () => state('[s.money.total, s.alarms.groups.length, s.problems]'));
    await step('seed', async () => { const now = new Date(), m = now.getHours() * 60 + now.getMinutes(); const r = []; r.push(await act('addMoney', { amount: 6500, tag: 'Salary', account: 0 }), await act('spend', { amount: 85, category: 'Food', note: 'Lunch', account: 0 }), await act('startTimer', 1500, 'Focus'), await act('addAlarm', { min: (m + 90) % 1440, title: 'Leave the house', g: 0 })); return r; });
    await wait(1500); snap('home'); 
    await step('spend by touch', async () => { const a = await state('s.money.total'); await press('spend'); snap('spend'); await press('key:4'); await press('key:5'); snap('spend-45'); await press('cat:Food'); await wait(1500); const b = await state('s.money.total'); snap('after-spend'); if (a - b !== 45) throw Error(`${a} -> ${b}`); return [a, b]; });
    await step('shortcut', async () => { start('-a com.daygroups.app.ADD_EXPENSE'); await series('shortcut', 8, 400); sh('shell input keyevent 4'); await wait(1200); });
    await step('restart keeps data', async () => { const a = await state('s.money.total'); sh(`shell am force-stop ${PKG}`); say(start().match(/TotalTime.*/)?.[0]); await series('cold', 9, 300); await wait(3000); await attach(); const b = await state('s.money.total'); snap('after-restart'); say('page timing ' + JSON.stringify(await page.evaluate(() => { const n = performance.getEntriesByType('navigation')[0], p = performance.getEntriesByType('paint').map(x => [x.name, Math.round(x.startTime)]); return { dcl: Math.round(n.domContentLoadedEventEnd), load: Math.round(n.loadEventEnd), p }; }))); if (a !== b) throw Error(a + ' ' + b); return b; });
    await step('page crash recovers', async () => { const c = await page.context().newCDPSession(page); c.send('Page.crash').catch(() => {}); await series('crash', 8, 500); await d.close().catch(() => {}); const [d2] = await _android.devices(); const w = await d2.webView({ pkg: PKG }, { timeout: 25000 }); page = await w.page(); return state('s.money.total'); });
    for (const [t, h] of [['day', '13']]) await step('hour ' + t, async () => { sh('root'); await wait(2500); sh(`shell date 1224${h}152026.00`); await wait(2500); sh(`shell am force-stop ${PKG}`); start(); await wait(8000); snap('home-' + t); });
    await step('landscape', async () => { sh('shell settings put system accelerometer_rotation 0'); sh('shell settings put system user_rotation 1'); await series('landscape', 9, 700); sh('shell settings put system user_rotation 0'); await series('portrait', 9, 700); });
    say(sh(`shell dumpsys meminfo ${PKG}`).match(/TOTAL PSS.*/)?.[0] || '');
  }
  await step('release build', async () => {
    const R = 'com.daygroups.app', go = () => sh(`shell am start -W -n ${R}/${R}.ui.MainActivity`), tap = async (x, y, ms = 60) => { sh(`shell input swipe ${x} ${y} ${x} ${y} ${ms}`); await wait(3000); };
    say(sh('install -r -g app/build/outputs/apk/release/app-release.apk').trim()); go(); await series('rel', 6, 900); await tap(540, 2205); snap('rel-spend'); await tap(200, 1650); await tap(540, 1650); snap('rel-12'); await tap(200, 1220); await wait(2500); snap('rel-after');
    sh(`shell am force-stop ${R}`); go(); await wait(7000); snap('rel-again'); sh(`shell am start -W -n ${R}/${R}.ui.MainActivity -a com.daygroups.app.NEW_TIMER --activity-clear-task --activity-new-task`); await series('rel-timer', 6, 700);
  });
  const log = sh('logcat -d -v brief'); fs.writeFileSync(OUT + '/logcat.txt', log.slice(-3000000)); say('crashes: ' + (log.match(/FATAL EXCEPTION[\s\S]{0,600}/g) || []).join('\n---\n')); say('anr: ' + (log.match(/ANR in.*/g) || []).join('; '));
  process.exit(0);
})();
