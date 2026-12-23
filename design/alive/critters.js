/* Critters, last part: the canvas and its one loop, the finger, what each button does, and what the creatures say. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp } = K, $ = s => document.querySelector(s);
  const app = $('#app'), cv = $('#c'), ctx = cv.getContext('2d', { alpha: false });
  let ready = false, density = 1;

  /* ---- size ---- */
  function size() {
    const W = app.clientWidth, H = app.clientHeight, d = Math.min(window.devicePixelRatio || 1, 2); if (!W || !H) return;
    C.W = W; C.H = H; density = d; const w = Math.round(W * d), h = Math.round(H * d); if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
    if (ready) S.layout(); S.awake(1);
  }

  /* ---- voices: a few pitch slides each, every lead in its own register ---- */
  const b = K.blip, vary = () => .96 + Math.random() * .08, REG = { dome: 1, tube: 2.1, head: 2.9, frog: .42 };
  const reg = c => c === C.home.dome ? 1 : c === C.home.tube ? 2.1 : c === C.home.frog ? .42 : c === C.home.crawl.head ? 2.9 : clamp(110 / (c?.h || 70), .7, 2.6);
  const V = C.voice = {
    poke(k = 1) { const f = 300 * k * vary(); b({ f, to: f * 1.35, dur: .06, vol: .22, type: 'triangle' }); },
    chirp(k = 1, up = 1.5) { const f = 420 * k * vary(); b({ f, to: f * up, dur: .09, vol: .24, type: 'triangle' }); b({ f: f * up, to: f * up * 1.12, dur: .07, vol: .16, at: .08 }); },
    gulp(k = 1) { const f = 300 * k * vary(); b({ f: f * 1.5, to: f * .6, dur: .09, vol: .42 }); b({ f: f * .55, to: f * 1.15, dur: .08, vol: .3, at: .1 }); K.noise({ f: 700 * k, q: 2, dur: .04, vol: .08 }); },
    happy(i = 0, k = 1) { const n = [0, 4, 7, 12, 16][i % 5], f = 520 * k * Math.pow(2, n / 12); b({ f, to: f * 1.06, dur: .1, vol: .22, type: 'triangle' }); },
    chord(k = 1) { [0, 4, 7, 12].forEach((n, i) => b({ f: 392 * k * Math.pow(2, n / 12), to: 400 * k * Math.pow(2, n / 12), dur: .18, vol: .2, type: 'triangle', at: i * .07 })); },
    yawn(k = 1) { const f = 330 * k * vary(); b({ f, to: f * 1.35, dur: .22, vol: .2, type: 'triangle', attack: .06, cut: 1400 }); b({ f: f * 1.35, to: f * .55, dur: .5, vol: .2, type: 'triangle', attack: .04, at: .24, cut: 1200 }); },
    hum(k = 1) { const f = 220 * k; b({ f, to: f * .97, dur: .3, vol: .1, attack: .08 }); },
    squeak(k = 1) { const f = 700 * k; b({ f, to: f * 1.7, dur: .07, vol: .16, type: 'triangle' }); },
    down(k = 1) { const f = 420 * k * vary(); b({ f, to: f * .5, dur: .2, vol: .22, type: 'triangle' }); },
    up(k = 1) { const f = 300 * k * vary(); b({ f, to: f * 2, dur: .16, vol: .22, type: 'triangle' }); },
    lift(c) { const k = reg(c); b({ f: 260 * k, to: 520 * k, dur: .12, vol: .22, type: 'triangle' }); },
    thud(p = 1, c) { b({ f: 130, to: 44, dur: .14, vol: .55 * p }); K.noise({ f: 260, q: .8, dur: .06, vol: .22 * p, type: 'lowpass' }); b({ f: 380 * reg(c), to: 250 * reg(c), dur: .1, vol: .12, at: .06, type: 'triangle' }); },
    notch(r) { const f = 300 * Math.pow(2, r * 1.9); b({ f, to: f * 1.04, dur: .045, vol: .22, type: 'triangle' }); },
    click(k = 1) { b({ f: 900 * k, to: 640 * k, dur: .02, vol: .13, type: 'triangle' }); K.noise({ f: 2600, q: 1.4, dur: .012, vol: .07 }); },
    whistle(from, to, dur = .4) { b({ f: from, to, dur, vol: .2, attack: .03 }); },
    pop(k = 1) { b({ f: 240 * k, to: 620 * k, dur: .05, vol: .26 }); },
    idle(c, what) { if (!K.sound.ready || Math.random() < .45) return; const k = reg(c); if (what === 'yawn') b({ f: 260 * k, to: 170 * k, dur: .4, vol: .045, attack: .1, type: 'triangle', cut: 900 }); else if (what === 'hop') b({ f: 400 * k, to: 560 * k, dur: .05, vol: .04, type: 'triangle' }); }
  };

  /* ---- the finger ---- */
  let press = null, drag = null;
  const where = e => { const r = app.getBoundingClientRect(); return { x: (e.clientX - r.left) * (C.W / (r.width || 1)), y: (e.clientY - r.top) * (C.H / (r.height || 1)) }; };
  addEventListener('pointerdown', e => {
    if (!ready || !e.isPrimary) return; document.body.classList.remove('keys'); const p = where(e), f = C.finger; f.x = p.x; f.y = p.y; f.down = true; S.awake(1);
    const el = e.target.closest?.('[data-do]'), k = el && !el.disabled ? el.dataset.do : ''; press = k; const on = S.ringing || S.sheet || S.page; if (k) on.press?.(k, p.x, p.y); else on.touch?.(p.x, p.y);
    if (k && !/^(stop|snooze|key:)/.test(k)) V.poke(k === 'spend' || k === 'open:money' ? .5 : k.startsWith('tick') || k === 'open:routine' ? 2 : k.startsWith('timer') || k === 'open:timer' ? 1.7 : 1);
  }, { capture: true, passive: true });
  addEventListener('pointermove', e => { if (!e.isPrimary) return; const p = where(e), f = C.finger; f.x = p.x; f.y = p.y; if (f.down) S.awake(.6); }, { passive: true });
  const lift = e => { if (!e.isPrimary) return; C.finger.down = false; S.awake(1); (S.ringing || S.sheet || S.page)?.release?.(press); if (S.page !== S.ringing) S.page.release?.(press); press = null; };
  addEventListener('pointerup', lift); addEventListener('pointercancel', lift);
  K.drag($('#base'), { move: q => { if (!S.home || S.sheet || S.ringing) return; const p = { x: q.x, y: q.y }; if (!drag) { drag = true; C.home.dragStart(q.x - q.dx, q.y - q.dy); } C.home.dragMove(p.x, p.y); }, up: q => { if (drag) { drag = null; C.home.dragEnd(q.lost); } }, slop: 7 });

  /* ---- what the buttons do ---- */
  const lead = k => C.pages[k];
  const open = k => { const pg = lead(k); if (!pg) return; if (S.stack.length > 2 && S.stack.at(-2).page === pg) { S.back(); V.down(.8); return; } if (S.home) S.open(pg, () => C.home.source(k)); else { const from = C.nav.source(k, S.page), i = S.stack.findIndex(q => q.page === pg); if (i > 0) S.stack.splice(i, 1); S.open(pg, from); } V.up(reg({ h: 0 }) * ({ alarms: .4, routine: 1.1, money: .2, timer: .8 })[k]); };
  const acts = {
    home() { S.shut(true); if (!S.home) { S.back(C.home); V.down(.8); } },
    open, close() { if (S.sheet) { S.shut(); V.down(.7); } else if (!S.home) { S.back(); V.down(.8); } },
    skip() { const n = L.alarms().next; if (n) { L.skip(n.key); V.yawn(1); } }, unskip(k) { L.unskip(k); V.up(1); },
    'tick-next'() { const n = L.routine().next; if (n) L.tick(n.key); }, tick(k) { L.tick(k); },
    'slot-done'(k) { L.slotDone(k); }, bought(id) { L.buy(+id); V.gulp(1.6); },
    spend() { S.show(C.spend, S.home ? 'home' : 'money'); V.whistle(140, 90, .2); }, key(v) { C.spend.key(v); }, cat(c) { C.spend.pay(c); },
    'timer-toggle'() { const t = L.timers().main; if (t) L.toggleTimer(t.id); else L.startTimer(600); }, 'timer-add'() { const t = L.timers().main; if (t) L.addMinute(t.id); }, 'timer-cancel'() { const t = L.timers().main; if (t) L.cancelTimer(t.id); },
    start(s) { L.startTimer(+s); }, pick(id) { L.pickTimer(+id); V.chirp(1.6); },
    group(id) { L.toggleGroup(+id); }, 'open-group'(id) { S.open(C.pages.group, () => C.pages.alarms.source(+id), +id); V.up(.5); }, alarm(id) { L.toggleAlarm(+id); },
    'new-alarm'() { S.show(C.clock2, { g: S.page.name === 'group' ? S.page.gid : 0 }); V.pop(1); }, time(id) { S.show(C.clock2, { id: +id }); V.pop(1); }, 'save-alarm'() { C.clock2.save(); },
    hide() { L.toggleHidden(); }, 'log-due'(id) { L.logDue(+id); }, 'skip-due'(id) { L.skipDue(+id); },
    undo() { C.note.hide(); L.undo(); V.chirp(1.1, .7); }, snooze() { C.ring.snooze(); }, stop() {}
  };
  document.addEventListener('click', e => {
    const el = e.target.closest?.('[data-do]'); if (!ready || !el || el.disabled) return; const k = el.dataset.do, i = k.indexOf(':'), name = i < 0 ? k : k.slice(0, i), v = i < 0 ? '' : k.slice(i + 1); S.awake(1.5);
    const own = S.ringing || S.sheet || S.page; if (own.act?.(name, v)) return; acts[name]?.(v);
  });
  addEventListener('keydown', e => {
    if (e.target.tagName !== 'INPUT') document.body.classList.add('keys'); // the ring round a button is for those who use keys
    if (e.key === 'Escape') { if (S.ringing) return; if (S.sheet) acts.close(); else if (!S.home) S.back(); return; }
    if (S.ringing && e.key === 'Enter' && document.activeElement?.dataset?.do === 'stop') { e.preventDefault(); C.ring.done(); return; }
    if (S.sheet === C.spend && /^[0-9]$/.test(e.key)) C.spend.key(e.key); else if (S.sheet === C.spend && e.key === 'Backspace') C.spend.key('del');
  });
  $('#sheet').addEventListener('click', e => { if (e.target === e.currentTarget && S.sheet?.outside?.(where(e))) acts.close(); });

  /* ---- what the data says ---- */
  const quiet = new Set(['change', 'second', 'minute', 'reset', 'ring', 'stop', 'snooze', 'hidden', 'timerpick', 'undo']);
  L.on('*', (e, type) => {
    if (!ready || quiet.has(type)) return; S.awake(2); C.home.on(type, e); if (S.page !== C.home) S.page.on?.(type, e);
    if (e.label && L.canUndo) C.note.show(e.limit?.over && e.crossed ? `${e.label}, over the limit` : e.label);
    if (type === 'tick') e.done ? (V.gulp(2.2), V.happy(e.progress.done, 1.6), e.allDone && setTimeout(() => V.chord(1.6), 420)) : V.down(1.8); else if (type === 'slotdone') { V.gulp(2.2); e.keys.forEach((_, i) => setTimeout(() => V.happy(i, 1.6), 90 * i)); }
    else if (type === 'spend' || type === 'due') { V.gulp(.5); if (e.limit?.over) setTimeout(() => V.down(.7), 260); } else if (type === 'timerpause') b({ f: 700, to: 620, dur: .08, vol: .2 }); else if (type === 'timerresume') V.whistle(560, 760, .14); else if (type === 'timerstart') V.whistle(1100, 620, .4); else if (type === 'timeradd') V.whistle(600, 900, .12); else if (type === 'timercancel') V.whistle(700, 180, .4);
    else if (type === 'group' || type === 'alarm') e.on ? V.chirp(.8) : V.yawn(.9); else if (type === 'newalarm') V.chirp(.9, 1.8); else if (type === 'delentry') V.pop(.8);
  });
  L.on('change', e => { if (!ready || e.type === 'reset') return; S.awake(1); C.home.data(); if (S.page !== C.home) S.page.update(); S.sync(); });
  L.on('second', () => { if (!ready) return; C.home.clock(); if (S.home) S.sync(); else S.page.tick?.(); });
  L.on('hidden', e => { if (!ready) return; e.hidden ? V.down(.5) : V.up(.5); S.page.on?.('hidden', e); });
  L.on('undo', () => { if (ready) { C.home.on('undo', {}); S.page.on?.('undo', {}); } });
  L.on('ring', e => { if (ready) C.ring.start(e); }); L.on('stop', () => { if (ready) C.ring.end('stop'); }); L.on('snooze', e => { if (!ready) return; C.ring.end('snooze'); C.note.show(`Back in ${e.minutes} min`, false); });
  L.on('reset', () => { if (!ready) return; C.ring.end('reset'); S.reset(); });

  /* ---- the loop: full speed while something happens, half speed at rest ---- */
  let late = 0;
  function frame(dt, now) {
    if (!ready) return; const lively = now < (S.until || 0) || C.finger.down || S.ringing || S.leaving || S.sheetOut || S.top.z.x < .995; late += dt;
    if (!lively && late < .031) return; const step = Math.min(.05, late); late = 0;
    C.drowsy = L.part === 'night' ? .34 : 0; ctx.setTransform(density, 0, 0, density, 0, 0); ctx.textBaseline = 'alphabetic';
    S.step(step); C.note.step(step); C.ring.step(step); if (!C.ring.covers) S.draw(ctx); C.ring.draw(ctx); C.note.draw(ctx);
  }

  S.init(); size(); addEventListener('resize', size); if (window.ResizeObserver) new ResizeObserver(size).observe(app);
  const fonts = Promise.all(['500', '600', '700', '800'].map(w => document.fonts.load(`${w} 40px Gabarito`, '0123456789 Ab').catch(() => 0)));
  Promise.race([fonts, new Promise(ok => setTimeout(ok, 1800))]).then(() => {
    C.clearWidths(); size(); C.home.layout(); C.home.data(true); ready = true; L.start(); S.reset(); if (L.ringing) C.ring.start(L.ringing); K.frames(frame); L.tell({ is: 'ready' });
    fonts.then(() => { C.clearWidths(); S.layout(); });
  });
  C.frame = frame;
})();
