/* node walk.js <outdir> [--size 390x844,360x600] [--time morning,night] [--exe path/to/chrome]
   Walks the app's Jelly page by its data-do hooks with real pointer input and checks the data after each step, against the stand-in for LedgerApp.
   Every size at every time; then, at the first size and time, a reduced-motion pass, a pass without WebGL and a seeded monkey pass. Exit code 1 if anything failed. */
const { chromium } = require('playwright'), path = require('path'), fs = require('fs'), { serve, TIMES, ARGS } = require('./serve.js');
const arg = (k, d) => { const i = process.argv.indexOf('--' + k); return i < 0 ? d : process.argv[i + 1]; };
const out = process.argv[2];
if (!out) { console.error('use: node walk.js <outdir> [--size ..] [--time ..]'); process.exit(2); }
const sizes = arg('size', '390x844,360x600').split(','), times = arg('time', 'morning,night').split(',');
const fails = new Map(), jobTimes = new Map(), perf = []; let total = 0, passed = 0;

/* runs before the page's own scripts and before the fake clock, so job timing uses the real one */
const probe = () => {
  const now = performance.now.bind(performance), wrapped = new WeakMap(); let kit;
  window.__jobs = {}; window.__ev = [];
  Object.defineProperty(window, 'Kit', { configurable: true, get: () => kit, set: v => {
    kit = v; let frames;
    Object.defineProperty(v, 'frames', { configurable: true, enumerable: true, get: () => frames, set: real => {
      frames = fn => {
        if (!wrapped.has(fn)) {
          const name = (fn.name || 'job') + ' ' + ((new Error().stack.split('\n')[2] || '').match(/([^/]+:\d+):\d+\)?$/) || [, ''])[1];
          wrapped.set(fn, function (...a) { const t = now(); try { return fn.apply(this, a); } finally { const d = now() - t; if (d > (window.__jobs[name] || 0)) window.__jobs[name] = d; } });
        }
        return real(wrapped.get(fn));
      };
    } });
  } });
};

/* ---- in-page helpers ---- */
const helpers = () => {
  const shown = e => e.checkVisibility({ opacityProperty: true, visibilityProperty: true }) && e.getBoundingClientRect().width > 0 && e.getBoundingClientRect().height > 0;
  const onScreen = r => { const x = r.x + r.width / 2, y = r.y + r.height / 2; return x >= 0 && y >= 0 && x < innerWidth && y < innerHeight; };
  const describe = e => !e ? 'nothing' : e.tagName.toLowerCase() + (e.id ? '#' + e.id : '') + (typeof e.className === 'string' && e.className ? '.' + e.className.trim().split(/\s+/).join('.') : '') + (e.dataset?.do ? `[${e.dataset.do}]` : '');
  const all = hook => [...document.querySelectorAll(`[data-do="${CSS.escape(hook)}"]`)].filter(shown);
  const pick = hook => { const l = all(hook); return l.find(e => onScreen(e.getBoundingClientRect())) || l[0]; };
  const scrollTo = e => {
    for (let p = e.parentElement; p; p = p.parentElement) {
      const s = getComputedStyle(p), r = e.getBoundingClientRect(), q = p.getBoundingClientRect();
      if (/auto|scroll/.test(s.overflowY) && p.scrollHeight > p.clientHeight && (r.top < Math.max(0, q.top) || r.bottom > Math.min(innerHeight, q.bottom))) p.scrollTop += r.top + r.height / 2 - (q.top + q.height / 2);
      if (/auto|scroll/.test(s.overflowX) && p.scrollWidth > p.clientWidth && (r.left < Math.max(0, q.left) || r.right > Math.min(innerWidth, q.right))) p.scrollLeft += r.left + r.width / 2 - (q.left + q.width / 2);
    }
  };
  const hit = (e, hook) => {
    const r = e.getBoundingClientRect(), x = r.x + r.width / 2, y = r.y + r.height / 2, h = document.elementFromPoint(x, y);
    const ok = !!h && (e === h || e.contains(h) || h.closest('[data-do]')?.dataset.do === hook || h.closest('label')?.control === e);
    return { x, y, ok, by: describe(h), box: [r.x, r.y, r.width, r.height], disabled: !!e.disabled };
  };
  /* text a person could read: visible characters, joined back into lines, so digits in separate elements still count */
  const readable = () => {
    const chars = [], walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), range = document.createRange();
    for (let n; (n = walker.nextNode());) {
      const e = n.parentElement; if (!n.data.trim() || /SCRIPT|STYLE/.test(e.tagName) || !e.checkVisibility({ opacityProperty: true, visibilityProperty: true })) continue;
      for (let i = 0; i < n.data.length; i++) {
        range.setStart(n, i); range.setEnd(n, i + 1); const r = range.getBoundingClientRect(), x = r.x + r.width / 2, y = r.y + r.height / 2;
        if (!r.width || x < 0 || x > innerWidth) continue;
        let clipped = false, scrolls = false;
        for (let p = e; p && p !== document.body; p = p.parentElement) {
          const s = getComputedStyle(p), q = p.getBoundingClientRect();
          if (/auto|scroll/.test(s.overflowY)) { scrolls = true; break; }
          if (/hidden|clip/.test(s.overflowY + s.overflowX) && (x < q.left || x > q.right || y < q.top || y > q.bottom)) clipped = true;
        }
        if (!clipped && (scrolls || (y >= 0 && y <= innerHeight))) chars.push({ c: n.data[i], x: r.x, r: r.right, y, h: r.height });
      }
    }
    let text = '', last;
    for (const c of chars) { text += last && Math.abs(c.y - last.y) < c.h * 0.4 && c.x - last.r < c.h * 0.25 && c.x > last.x - 1 ? c.c : ' ' + c.c; last = c; }
    return text;
  };
  const measure = () => {
    const found = [], W = innerWidth;
    for (const e of document.querySelectorAll('[data-do]')) {
      if (!shown(e) || e.closest('[inert],[aria-hidden=true]')) continue;
      const r = e.getBoundingClientRect(), hook = e.dataset.do;
      if (r.width < 43.5 || r.height < 43.5) found.push(`hook [${hook}] is ${Math.round(r.width)}x${Math.round(r.height)}, under 44x44`);
      if (!onScreen(r)) {
        let ok = false;
        for (let p = e.parentElement; p; p = p.parentElement) {
          const s = getComputedStyle(p), q = p.getBoundingClientRect();
          if ((/auto|scroll/.test(s.overflowY) && p.scrollHeight > p.clientHeight) || (/auto|scroll/.test(s.overflowX) && p.scrollWidth > p.clientWidth)) ok = true;
          if (s.transform !== 'none' && (q.right <= 0 || q.left >= W || q.bottom <= 0 || q.top >= innerHeight)) ok = true; // a parked sheet or screen
        }
        if (!ok) found.push(`hook [${hook}] is off screen and cannot be scrolled to`);
      }
    }
    for (const e of document.body.querySelectorAll('*')) {
      const own = [...e.childNodes].filter(n => n.nodeType === 3 && n.data.trim()); if (!own.length || /SCRIPT|STYLE/.test(e.tagName) || !shown(e)) continue;
      const r = e.getBoundingClientRect(), s = getComputedStyle(e), word = own.map(n => n.data.trim()).join(' ').slice(0, 30);
      if (r.width <= 2 || r.height <= 2) continue;
      const scale = e.ownerSVGElement ? Math.hypot(e.getScreenCTM().a, e.getScreenCTM().b) : e.offsetHeight ? r.height / e.offsetHeight : 1, px = parseFloat(s.fontSize) * scale;
      if (px < 12.7) found.push(`text under 13 px: "${word.replace(/\d+/g, '#')}" at ${px.toFixed(1)} px in ${describe(e)}`);
      for (let p = e; p && p !== document.body; p = p.parentElement) if (/hidden|clip/.test(getComputedStyle(p).overflowX) && p.clientWidth && p.scrollWidth > p.clientWidth + 1) { found.push(`text cut off: "${word.replace(/\d+/g, '#')}" in ${describe(p)} (${p.scrollWidth} in ${p.clientWidth})`); break; }
      let sideways = false; for (let p = e.parentElement; p && p !== document.body; p = p.parentElement) if (/auto|scroll/.test(getComputedStyle(p).overflowX) && p.scrollWidth > p.clientWidth) sideways = true;
      if (!sideways && r.right > 0 && r.left < W && (r.left < -1 || r.right > W + 1)) found.push(`text runs outside the page: "${word.replace(/\d+/g, '#')}" in ${describe(e)}`);
    }
    for (const e of [document.scrollingElement, ...document.body.querySelectorAll('*')]) {
      const root = e === document.scrollingElement;
      if (e.scrollWidth > e.clientWidth + 1 && (root || (/auto|scroll/.test(getComputedStyle(e).overflowX) && e.clientHeight > innerHeight / 2))) found.push(`sideways scrolling: ${describe(e)} is ${e.scrollWidth} wide in ${e.clientWidth}`);
    }
    return found;
  };
  window.__w = { all, pick, scrollTo, hit, readable, measure, describe };
};

/* ---- one walk ---- */
async function walk(browser, base, size, time, mode) {
  const [w, h] = size.split('x').map(Number), tag = `${size} ${time}${mode ? ' ' + mode : ''}`, pics = [];
  const ctx = await browser.newContext({ viewport: { width: w, height: h }, hasTouch: true, isMobile: w < 700, reducedMotion: mode === 'reduced' ? 'reduce' : 'no-preference' });
  const page = await ctx.newPage(); let step = 'load', errors = [], nn = 0;
  const check = (ok, what) => { total++; if (ok) passed++; else { const k = `${step}: ${what}`; if (!fails.has(k)) fails.set(k, []); fails.get(k).push(tag); } return ok; };
  page.on('console', m => { if (m.type() === 'error') errors.push('console error: ' + m.text()); });
  page.on('pageerror', e => errors.push('page error: ' + e.message));
  await page.addInitScript(probe); if (mode === 'flat') await page.addInitScript(() => { const g = HTMLCanvasElement.prototype.getContext; HTMLCanvasElement.prototype.getContext = function (k, ...a) { return /webgl/.test(k) ? null : g.call(this, k, ...a); }; }); await page.clock.install({ time: new Date(`2026-12-23T${TIMES[time]}:00`) });
  const run = async ms => { await page.clock.runFor(ms); await page.waitForTimeout(Math.min(ms, 120)); };
  const ev = (f, a) => page.evaluate(f, a);
  const L = (name, ...a) => ev(([n, a]) => { const o = n.split('.').reduce((x, k) => x[k], window.Ledger); return JSON.parse(JSON.stringify((typeof o === 'function' ? o(...a) : o) ?? null)); }, [name, a]);
  const settle = () => { for (const e of new Set(errors)) check(false, e.replace(/:\d{4,5}\//, ':PORT/').slice(0, 200)); if (!errors.length) check(true); errors = []; };

  /* waits for the hook to be there and still; returns where to press, or null */
  async function find(hook, quiet) {
    let prev, q;
    for (let t = 0; t <= 3000; t += 100) {
      q = await ev(k => { const e = __w.pick(k); if (!e) return null; __w.scrollTo(e); return __w.hit(e, k); }, hook);
      if (q && prev && q.box.every((v, i) => Math.abs(v - prev.box[i]) < 2) && q.ok) return q;
      prev = q; await run(100);
    }
    if (quiet) return null;
    if (!q) { check(false, `[${hook}] not found or not visible`); return null; }
    if (!check(q.ok, `[${hook}] covered by ${q.by}`)) return null;
    check(false, `[${hook}] never stops moving`); return q;
  }
  async function press(hook, wait = 500) {
    const q = await find(hook); if (!q) return false;
    if (q.disabled) return check(false, `[${hook}] is disabled`);
    await page.touchscreen.tap(q.x, q.y); await run(wait); return true;
  }
  async function hold(q, ms) { await page.mouse.move(q.x, q.y); await page.mouse.down(); await run(ms); await page.mouse.up(); await run(700); }
  const reach = hook => ev(k => { const e = __w.pick(k); return !!e && __w.hit(e, k).ok; }, hook);
  const atHome = async () => (await Promise.all(['skip', 'tick-next', 'spend', 'timer-toggle'].map(reach))).filter(Boolean).length >= 3;
  async function home() { if (await atHome()) return; if (await press('home', 700)) check(await atHome(), '[home] did not bring back the start screen'); if (!(await atHome())) await reset(); }
  async function reset(query = '') { await page.goto(base + query, { waitUntil: 'load' }); await ev(() => document.fonts.ready); await ev(helpers); await run(1500); }
  const sent = () => ev(() => { const o = __sent.open.slice(); __sent.open.length = 0; return o; });
  /* a press that should ask the app for one of its own pages */
  async function link(hook, route = hook.slice(5)) { await sent(); if (await press(hook, 300)) { const o = await sent(); check(o.length === 1 && o[0] === route, `[${hook}] asked for ${o.join() || 'nothing'}`); } }
  async function snap(name) {
    if (mode) return;
    for (const f of await ev(() => __w.measure())) check(false, f);
    const f = path.join(out, `${size}-${time}-${String(++nn).padStart(2, '0')}-${name}.png`); await page.screenshot({ path: f }); pics.push(f);
  }
  async function figures() {
    const m = await L('money');
    const list = [m.total, m.free, m.coming, m.perDay, m.spent, m.limit, m.today, ...m.accounts.flatMap(a => [a.balance, a.invested]), ...m.limits.flatMap(l => [l.spent, l.limit, l.left]), ...m.log.flatMap(d => [d.spent, ...d.items.map(i => i.amount)]), ...m.due.map(d => d.amount), ...m.bills.map(b => b.amount)];
    const text = await ev(() => __w.readable());
    return [...new Set(list.map(n => Math.abs(Math.round(n))).filter(n => n >= 100))].filter(n => new RegExp(`(?<![\\d:.]|\\d,)(${n.toLocaleString('en-US')}|${n})(?![\\d:]|[.,]\\d)`).test(text));
  }

  /* ---- the flows ---- */
  async function start() {
    step = 'start'; check(await atHome(), 'start screen is not up'); await snap('start');
    step = 'skip'; const key = async () => (await L('alarms')).next?.key; const k = await key();
    if (await press('skip')) { check(await key() !== k, 'next alarm did not change'); settle(); step = 'undo'; if (await press('undo')) check(await key() === k, 'undo did not bring the alarm back'); }
    settle();
    step = 'tick-next'; const d = (await L('routine')).done; if (await press('tick-next')) check((await L('routine')).done === d + 1, 'routine done did not go up by one'); settle();
    step = 'spend'; const before = (await L('money')).total;
    if (await press('spend', 700)) {
      await snap('spend');
      if (await press('key:4', 150) && await press('key:5', 150) && await press('cat:Food', 900)) {
        const m = await L('money');
        check(m.total === before - 45, `total went ${before} to ${m.total}, expected ${before - 45}`);
        check(m.log[0]?.items.some(e => e.amount === 45 && e.category === 'Food'), 'no 45 Food entry in the log');
        check(await atHome(), 'did not return to the start screen');
      }
    }
    settle(); await home();
    step = 'spend escape'; if (await press('spend', 700)) { await page.keyboard.press('Escape'); await run(900); check(!(await reach('key:4')), 'Escape did not close the sheet'); }
    settle(); await home();
    step = 'links'; await link('page:settings'); check(await ev(() => __sent.ready === 1), 'ready() was not called once'); settle();
    step = 'timer-toggle'; const paused = async () => (await L('timers')).main?.paused; const p = await paused();
    if (await press('timer-toggle')) { check(await paused() === !p, 'did not pause or resume'); if (await press('timer-toggle')) check(await paused() === p, 'second press did not turn it back'); }
    settle();
  }
  async function area(name, body) {
    step = 'open:' + name; await home();
    if (!(await press('open:' + name, 900))) return settle();
    check(!(await atHome()), 'still on the start screen'); await snap(name); settle();
    await body();
    step = name + ' home'; await home(); settle();
  }
  const alarms = () => area('alarms', async () => {
    const g = (await L('alarms')).groups[0], on = async () => (await L('alarms')).groups.find(x => x.id === g.id).on;
    step = `group:${g.id}`; if (await press(step)) { check(await on() === !g.on, 'group did not switch'); if (await press(step)) check(await on() === g.on, 'group did not switch back'); } settle();
    step = `open-group:${g.id}`;
    if (await press(step, 900)) {
      await snap('group'); await link(`page:groupEdit/${g.id}`); await link(`page:group/${g.id}`); settle();
      const a = g.alarms[0], min = async () => (await L('alarms')).groups.find(x => x.id === g.id).alarms.find(x => x.id === a.id);
      step = 'alarm switch'; if (await press(`alarm:${a.id}`)) { check((await min()).on === !a.on, 'the alarm did not switch'); await press(`alarm:${a.id}`); } settle();
      step = 'edit alarm'; if (await press(`edit:${a.id}`, 900)) { await snap('edit'); await link(`page:alarmEdit/${g.id}/${a.id}`); if (await press('at:480', 300) && await press('save-alarm', 900)) check((await min()).min === 480, 'the time did not move'); if (await press('undo')) check((await min()).min === a.min, 'undo did not move it back'); } settle();
      step = 'leave group';
      if (await reach('close')) { await press('close', 900); check(await reach(`open-group:${g.id}`), '[close] did not go back to the groups'); }
      if (!(await reach(`open-group:${g.id}`))) { await home(); await press('open:alarms', 900); }
    }
    settle();
    const count = () => ev(() => Engine.state.alarms.length);
    step = 'alarms links'; await link('page:groupEdit/0'); await link('page:full/alarms'); settle();
    step = 'new-alarm'; let n = await count();
    if (await press('new-alarm', 900)) { await snap('new-alarm'); if (await press('save-alarm', 900)) check(await count() === n + 1, 'no alarm was added'); }
    settle();
    step = 'new-alarm escape'; if (!(await reach('new-alarm'))) { await home(); await press('open:alarms', 900); }
    if (await press('new-alarm', 900)) { await page.keyboard.press('Escape'); await run(900); check(!(await reach('save-alarm')), 'Escape did not close the sheet'); }
    settle();
    step = 'unskip'; if (!(await reach('new-alarm'))) { await home(); await press('open:alarms', 900); }
    if (await press('skip', 900)) {
      const s = (await L('alarms')).skipped[0];
      if (check(!!s, '[skip] skipped nothing')) { await snap('skipped'); if (await press('unskip:' + s.key)) check(!(await L('alarms')).skipped.some(x => x.key === s.key), 'alarm is still skipped'); }
    }
    settle();
  });
  const routine = () => area('routine', async () => {
    const state = async k => (await L('routine')).steps.find(x => x.key === k).state;
    for (const slot of (await L('routine')).slots) {
      const x = slot.steps.find(y => y.state === 'todo' && !y.optional) || slot.steps[0]; step = `tick:${x.key}`;
      if (await press(step)) { check(await state(x.key) !== x.state, 'tick did not change'); if (await press(step)) check(await state(x.key) === x.state, 'second press did not change it back'); }
      settle();
    }
    step = 'step'; const st = (await L('routine')).steps[0], q = await find(`tick:${st.key}`); if (q) { await hold({ x: q.x, y: q.y - 12 }, 600); check(await reach('step-tick'), 'holding a step did not open it'); check(await state(st.key) === st.state, 'holding a step ticked it'); await snap('step'); await link(`page:product/${st.pid}`); if (await press('step-skip')) check(await state(st.key) === 'skip', 'the step was not skipped'); await press('step-skip'); if (await state(st.key) !== st.state) await press('step-tick'); check(await ev(() => LedgerBack()), 'LedgerBack did not close the step'); await run(700); check(await reach('home'), 'the routine did not come back'); } settle();
    step = 'routine links'; await link('page:history'); await link('page:shopping'); await link('page:full/routine'); settle();
    const open = (await L('routine')).slots.filter(s => s.done < s.due).pop();
    if (open) { step = `slot-done:${open.id}`; if (await press(step, 900)) { const s = (await L('routine')).slots.find(x => x.id === open.id); check(s.done === s.due, `${s.done} of ${s.due} done`); await snap('slot-done'); } settle(); }
    const low = (await L('routine')).buy[0];
    if (low) { step = `bought:${low.id}`; const left = async () => (await L('routine')).stock.find(x => x.id === low.id).left; if (await press(step)) check(await left() > low.left, 'stock did not go up'); settle(); }
  });
  const money = () => area('money', async () => {
    step = 'hide';
    if (await press('hide', 900)) {
      check((await L('money')).hidden, 'money().hidden is not true'); await snap('hidden');
      let seen = await figures(); check(!seen.length, `amounts still readable when hidden: ${seen.slice(0, 6).join(', ')}`);
      await home(); seen = await figures(); check(!seen.length, `amounts still readable on the start screen when hidden: ${seen.slice(0, 6).join(', ')}`);
      await press('open:money', 900);
      if (await press('hide', 900)) { check(!(await L('money')).hidden, 'money().hidden is still true'); check((await figures()).length > 0, 'amounts did not come back as text (drawn on a canvas, or still hidden)'); }
    }
    settle();
    step = 'money links'; for (const x of ['categories', 'accounts', 'reminders', 'full/money']) await link('page:' + x); settle();
    step = 'entry'; { const e = (await L('money')).log[0].items[0], has = async () => (await L('money')).log.some(d => d.items.some(x => x.id === e.id)); if (await press(`entry:${e.id}`)) { await snap('entry'); await link(`page:entry/${e.id}`); if (await press(`delete-entry:${e.id}`)) { check(!(await has()), 'the entry is still there'); if (await press('undo')) check(await has(), 'undo did not bring the entry back'); } } } settle();
    step = 'income'; { const t = (await L('money')).total; if (await press('income', 800) && await press('key:9', 150) && await press('key:00', 150) && await press('tag:Gift', 1000)) check((await L('money')).total === t + 900, 'the money did not arrive'); check(await reach('hide'), 'did not return to money'); } settle();
    step = 'log-due:1'; if (await press(step)) check(!(await L('money')).due.some(d => d.id === 1), 'the bill is still due'); settle();
  });
  const timer = () => area('timer', async () => {
    const list = async () => (await L('timers')).list;
    step = 'timer-add'; let m = (await L('timers')).main; if (await press(step)) check((await list()).find(t => t.id === m.id)?.total === m.total + 60, 'no minute was added'); settle();
    step = 'timer links'; await link('page:full/timer'); settle();
    step = 'start:300'; let n = (await list()).length; if (await press(step, 900)) { check((await list()).length === n + 1, 'no timer was started'); await snap('started'); } settle();
    step = 'timer-cancel'; for (let i = 0; i < 2; i++) { n = (await list()).length; if (await press(step, 900)) check((await list()).length === n - 1, `cancel ${i + 1} removed no timer`); } settle();
  });
  async function appside() {
    step = 'length'; await home(); if (await press('open:timer', 900) && await press('new-timer', 900)) { const n = (await L('timers')).list.length; await press('more', 200); if (await press('start-length', 900)) { const t = (await L('timers')); check(t.list.length === n + 1 && t.main.total === 660, `the timer is ${t.main?.total} s`); } } settle();
    step = 'LedgerBack'; check(await ev(() => LedgerBack()), 'said false inside an area'); await run(800); check(await atHome(), 'did not go to the start'); check(!(await ev(() => LedgerBack())), 'said true on the start screen');
    step = 'LedgerGo';
    for (const [to, hook] of [['alarms', 'new-alarm'], ['spend', 'key:4'], ['routine', 'page:full/routine'], ['newtimer', 'start-length'], ['money', 'hide'], ['timer', 'new-timer']]) { await ev(k => LedgerGo(k), to); await run(900); check(!!(await find(hook, true)), `${to}: [${hook}] is not there`); }
    await home(); settle();
    step = 'refusal'; await ev(() => { __opt.refuse = 'This alarm is ringing now. Stop it first.'; }); const k = (await L('alarms')).next?.key;
    if (await press('open:alarms', 900) && await press('skip')) { check((await ev(() => __w.readable())).includes('Stop it first'), 'the reason is not shown'); check(!(await reach('undo')), 'an undo is offered'); check((await L('alarms')).next?.key === k, 'it was skipped'); }
    await ev(() => LedgerGo('spend')); await run(900); const total = (await L('money')).total; if (await press('key:5', 150) && await press('cat:Food', 900)) { check((await L('money')).total === total, 'an expense was logged'); check(await reach('key:5'), 'the amount was thrown away'); check((await ev(() => __w.readable())).includes('Stop it first'), 'the reason is not shown while spending'); }
    await ev(() => { __opt.refuse = ''; }); await run(7000); await press('close', 900); check(await atHome(), 'closing did not go to the start'); settle();
    step = 'push'; await ev(() => { const e = Engine.state.entries; e.push({ ...e[e.length - 1], id: 9999, type: 'add', amt: 1000, cat: 'Gift' }); __push(); }); await run(600); check((await L('money')).total === total + 1000, 'a change from outside did not arrive'); settle();
    step = 'timer runs out'; await ev(() => { Engine.state.timers.length = 0; Engine.state.timers.push({ id: 77, name: 'Eggs', total: 60, end: Engine.T() + 2 / 60, paused: null }); __push(); }); await run(500); check((await L('timers')).main?.id === 77, 'the timer is not there'); await run(4000); check(!(await L('timers')).main, 'the timer is still there'); settle();
    step = 'hidden page'; await ev(() => { window.__draws = 0; const d = Jelly.app.draw; Jelly.app.draw = () => { window.__draws++; d(); }; Object.defineProperty(document, 'hidden', { configurable: true, get: () => true }); document.dispatchEvent(new Event('visibilitychange')); }); await run(200); await ev(() => { __draws = 0; }); await run(3000); check(await ev(() => __draws) === 0, 'it draws while nobody can see it');
    await ev(() => { delete document.hidden; document.dispatchEvent(new Event('visibilitychange')); }); await run(1000); check(await ev(() => __draws) > 0, 'it does not draw again afterwards'); settle();
  }
  async function empty() {
    step = 'empty'; await reset('?case=empty'); await snap('empty'); await link('page:product/0'); settle();
    for (const a of ['alarms', 'routine', 'money', 'timer']) { step = 'empty ' + a; if (await press('open:' + a, 900)) { await snap('empty-' + a); await press('home', 700); } settle(); }
    step = 'empty first expense'; if (await press('spend', 800) && await press('key:7', 150) && await press('cat:', 1000)) check((await L('money')).log[0]?.items.length === 1, 'nothing was logged'); settle();
    step = 'empty first alarm'; if (await press('new-alarm', 900) && await press('save-alarm', 900)) check(!!(await L('alarms')).next, 'no alarm was set'); settle();
  }
  async function monkey() {
    step = 'monkey'; let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
    for (let i = 0; i < 300; i++) {
      const x = rnd() * w, y = rnd() * h;
      if (rnd() < 0.8) await page.touchscreen.tap(x, y);
      else { await page.mouse.move(x, y); await page.mouse.down(); await page.mouse.move(x + (rnd() - 0.5) * 160, y + (rnd() - 0.5) * 160, { steps: 4 }); await page.mouse.up(); }
      await page.clock.runFor(60);
    }
    await run(1500); settle();
    step = 'after monkey';
    for (let i = 0; i < 3 && !(await atHome()); i++) { if (await reach('home')) await press('home', 700); else if (await reach('close')) await press('close', 700); else { await page.keyboard.press('Escape'); await run(700); } }
    check(await atHome(), 'the start screen cannot be reached'); await snap('after-monkey'); settle();
  }

  let timeout;
  const all = async () => {
    await reset();
    if (!check(await ev(() => !!(window.Ledger && window.Kit)), 'Ledger or Kit is missing')) return settle();
    settle();
    const flows = mode === 'monkey' ? [monkey] : [start, alarms, routine, money, timer, appside, empty];
    for (const flow of flows) {
      try { await flow(); } catch (e) { check(false, 'walk stopped: ' + e.message.split('\n')[0]); }
    }
    for (const [k, v] of Object.entries(await ev(() => __jobs))) if (v > (jobTimes.get(k)?.ms || 0)) jobTimes.set(k, { ms: v, tag });
  };
  try { await Promise.race([all(), new Promise((_, no) => timeout = setTimeout(() => no(new Error('hung')), 420000))]); }
  catch (e) { check(false, `walk stopped: ${e.message.split('\n')[0]}`); }
  clearTimeout(timeout); await ctx.close();
  if (pics.length) await sheet(browser, pics, path.join(out, `sheet-${size}-${time}.png`));
  console.error(`done ${tag}`);
}

async function sheet(browser, pics, to) {
  const page = await browser.newPage({ viewport: { width: 1800, height: 400 } });
  await page.setContent(`<body style="margin:0;padding:8px;display:grid;grid-template-columns:repeat(6,1fr);gap:8px;background:#777;font:14px sans-serif;align-items:start">${pics.map(f => `<figure style="margin:0;background:#fff"><figcaption style="padding:4px">${path.basename(f, '.png')}</figcaption><img style="width:100%;display:block" src="data:image/png;base64,${fs.readFileSync(f).toString('base64')}"></figure>`).join('')}</body>`);
  await page.screenshot({ path: to, fullPage: true }); await page.close();
}

/* Kit.stats.ms needs the real clock: a plain visit, three seconds on the start screen */
async function speed(browser, base, size, time) {
  const [width, height] = size.split('x').map(Number), ctx = await browser.newContext({ viewport: { width, height }, hasTouch: true, isMobile: width < 700 }), page = await ctx.newPage();
  await page.goto(base, { waitUntil: 'load' }); await page.waitForTimeout(3000);
  const ms = await page.evaluate(() => window.Kit?.stats.ms); await ctx.close();
  total++; if (ms <= 4) passed++; else fails.set(`speed: Kit.stats.ms is ${ms?.toFixed(2)} on the start screen, over 4`, [`${size} ${time}`]);
  perf.push(`${size} ${time} ${ms?.toFixed(2)}`);
}

(async () => {
  const began = Date.now(); fs.mkdirSync(out, { recursive: true });
  const { srv, base } = await serve(), exe = arg('exe', ''), browser = await chromium.launch({ args: ARGS, ...(exe ? { executablePath: exe } : {}) });
  const walks = sizes.flatMap(s => times.map(t => [s, t]));
  for (const [s, t] of walks) await speed(browser, base, s, t);
  const queue = [...walks.map(x => [...x, '']), [sizes[0], times[0], 'reduced'], [sizes[0], times[0], 'flat'], [sizes[0], times[0], 'monkey']];
  await Promise.all([0, 1, 2].map(async () => { for (let j; (j = queue.shift());) await walk(browser, base, ...j); }));
  await browser.close(); srv.close();
  for (const [what, where] of fails) console.log(`FAIL [${where[0]}${where.length > 1 ? ` and ${where.length - 1} more: ${[...new Set(where.slice(1))].join(', ')}` : ''}] ${what}`);
  console.log(`Kit.stats.ms on the start screen: ${perf.join('; ')}`);
  console.log('Slowest frame jobs (ms, one run): ' + [...jobTimes].sort((a, b) => b[1].ms - a[1].ms).slice(0, 5).map(([k, v]) => `${k} ${v.ms.toFixed(2)} (${v.tag})`).join('; '));
  console.log(`${passed} of ${total} checks passed (${Math.round((Date.now() - began) / 1000)} s). Pictures in ${path.resolve(out)}`);
  process.exit(passed === total ? 0 : 1);
})();
