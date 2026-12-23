/* Critters: the alarms. The next one by the eyes, the rest of today as a queue, and every group as a long loaf
   that sits up or sleeps. Behind each loaf: the alarms that live in it. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2;
  const FORMS = ['egg', 'pear', 'drop', 'bean', 'block', 'ball', 'egg', 'pear'];
  /** A little orange one, different for every alarm. */
  C.alarmling = (id, u) => { const r = K.random(id * 131 + 9), form = FORMS[(id * 5) % FORMS.length], big = r() < .3; return new C.Critter({ seed: id * 17 + 3, form, w: u * (.82 + r() * .3), h: u * (.86 + r() * .3), fold: u * .075, breath: .022, eyes: { r: u * (big ? .19 : .14 + r() * .04), gap: .17 + r() * .05, y: .6 + r() * .1, pupil: .46 + r() * .12, uneven: r() * .24 - .06, tilt: r() * .3 - .1, slope: r() * .5 - .2, lid: .16 }, mouthAt: { y: .3, w: .26, h: .4, tongue: '#FF7C97' }, feet: { gap: .19, r: u * .12 } }); };
  /** How far the lids hang for so many minutes to go. */
  const lids = m => m > 240 ? .7 : m > 60 ? .5 : m > 10 ? .3 : 0;
  /** A sleeper under its blanket. */
  C.blanket = (ctx, c, color, fold) => { const x = c.x + c.hx.x, y = c.y - c.air, w = c.w * .74, h = c.h * .56 * c.sy; ctx.fillStyle = fold; ctx.beginPath(); ctx.moveTo(x - w, y + 3); ctx.bezierCurveTo(x - w * 1.02, y - h * .9, x - w * .7, y - h, x - w * .3, y - h); ctx.lineTo(x + w * .4, y - h); ctx.bezierCurveTo(x + w * .8, y - h, x + w * 1.05, y - h * .8, x + w, y + 3); ctx.closePath(); ctx.fill(); ctx.fillStyle = color; ctx.beginPath(); ctx.moveTo(x - w, y + 3); ctx.bezierCurveTo(x - w * 1.02, y - h * .5, x - w * .8, y - h * .74, x - w * .4, y - h * .72); ctx.lineTo(x + w * .46, y - h * .72); ctx.bezierCurveTo(x + w * .86, y - h * .72, x + w * 1.05, y - h * .5, x + w, y + 3); ctx.closePath(); ctx.fill(); };
  /** The egg a new alarm hatches from: two eyes in the crack. */
  C.egg = (ctx, c, shell, fold) => { c.color = shell; c.shade = fold; c.draw(ctx, () => { c.at(-c.w * .5, c.h * .6); const x0 = c.ox, y0 = c.oy; c.at(c.w * .5, c.h * .6); const x1 = c.ox, w = x1 - x0, g = c.h * (.13 + .05 * clamp(c.mo.x)); ctx.save(); ctx.beginPath(); c.path(ctx); ctx.clip(); ctx.fillStyle = C.INK; ctx.beginPath(); const n = 6; for (let i = 0; i <= n; i++) { const x = x0 + w * i / n, y = y0 - g + (i % 2 ? -c.h * .05 : c.h * .05); i ? ctx.lineTo(x, y) : ctx.moveTo(x, y); } for (let i = n; i >= 0; i--) ctx.lineTo(x0 + w * i / n, y0 + g + (i % 2 ? -c.h * .05 : c.h * .05)); ctx.closePath(); ctx.fill(); ctx.clip(); ctx.fill(); ctx.restore(); }); };

  const page = new C.Page('alarms', {
    title: 'Alarms', lead: 'alarms', lings: new Map(), loaves: new Map(), eyes: { lid: .2, pupil: .48 },
    update() {
      const a = this.a = L.alarms(), W = C.W, today = L.today(); this.near = a.next ? a.next.mins : 1e4; this.face.eyes.lid = a.next ? (a.next.mins > 180 ? .55 : lids(a.next.mins)) : .6;
      const skipped = a.skipped, list = [...a.later, ...skipped]; for (const o of a.oneDay) if (!list.some(q => q.key === o.key) && o.key !== a.next?.key) list.push(o); list.sort((x, y) => x.min - y.min);
      this.queue = list.map(r => { let c = this.lings.get(r.key); if (!c) { c = C.alarmling(r.id, 50); this.lings.set(r.key, c); } if (r.skipped !== c.skipped) { if (c.skipped !== undefined && r.skipped) c.yawn(); if (c.skipped && !r.skipped) c.wake().hop(.8); c.skipped = r.skipped; } c.sleep = r.skipped ? 1 : 0; c.eyes.lid = lids(r.mins); c.r = r; return c; });
      this.egg ||= new C.Critter({ seed: 77, form: 'egg', w: 50, h: 58, fold: 4, breath: .02, eyes: { r: 7.5, gap: .15, y: .6, pupil: .55, lid: 0 } });
      let y = 232; this.queueY = y; const cw = (W - 20) / 4, cells = this.queue.length + 1; [...this.queue, this.egg].forEach((c, i) => { c.cx = 10 + cw * (i % 4 + .5); c.cy = y + 74 + (i / 4 | 0) * 128; }); this.cw = cw; y += 10 + Math.ceil(cells / 4) * 128 + 26; this.groupY = y; y += 14;
      this.rows = a.groups.map((g, i) => { let c = this.loaves.get(g.id); if (!c) { const r = K.random(g.id * 57); c = new C.Critter({ seed: g.id * 57 + 1, form: 'loaf', w: 100, h: 84, fold: 8, breath: .014, eyes: { r: [15, 12, 17, 13, 14, 16][i % 6], gap: .062, off: -.395, y: .62, pupil: .44 + r() * .14, uneven: [.1, .25, 0, -.18, .05, .14][i % 6], tilt: [.1, -.2, .05, .2, 0, -.1][i % 6], slope: [0, .25, -.2, .1, -.3, 0][i % 6], lid: .14 }, mouthAt: { x: -.395, y: .24, w: .05, h: .1, thick: 3 } }); this.loaves.set(g.id, c); c.full01 = new Spring(g.on ? 1 : 0, 190, 13); }
        c.w = W - 28; c.eyes.gap = 23 / c.w; c.eyes.off = -.5 + 50 / c.w; c.mouthAt.x = c.eyes.off; c.mouthAt.w = 22 / c.w; if (c.g && c.g.on !== g.on) { if (g.on) { c.sleep = 0; c.hop(.7); } else c.yawn(); } c.g = g; c.full01.to = g.on ? 1 : 0; c.sleep = g.on ? 0 : 1; c.eyes.lid = g.quiet || !g.runsToday ? .5 : .12; c.x = W / 2; y += 92; c.cy = y; return c; });
      this.height = y + 26;
    },
    live(dt) {
      const s = this.scroll; [...this.queue, this.egg].forEach((c, i) => { const q = this.rise(i); c.x = c.cx; c.y = c.cy - s + (1 - q) * 46; c.alpha = clamp(q * 1.6); if (this.seen(c.cy, 90)) c.step(dt, C.focus); });
      this.rows.forEach((c, i) => { const q = this.rise(i + 4); c.full01.step(dt); c.h = lerp(58, 84, c.full01.x); c.y = c.cy - s + (1 - q) * 60; c.alpha = clamp(q * 1.6); if (this.seen(c.cy, 100)) c.step(dt, C.focus); });
    },
    head(ctx, s) {
      const n = this.a.next, W = C.W, ink = this.ink; const x = lerp(20 + this.eyeSize() + 18, 104, s), max = W - x - 16; if (!n) { C.text(ctx, 'No alarms', x, lerp(112, 41, s), C.fit('No alarms', lerp(40, 26, s), 800, max), 800, ink); return; }
      const z = Math.min(lerp(74, 30, s), (max - lerp(32, 18, s)) / C.width(n.time.h, 1, 800)), y = lerp(118, 42, s), w = C.width(n.time.h, z, 800); C.text(ctx, n.time.h, x, y, z, 800, ink); C.text(ctx, n.time.ap, x + w + 5, y - z * lerp(.47, 0, s), Math.max(15, z * .28), 700, ink);
      if (s < 1) { ctx.globalAlpha = 1 - s; const k = C.fit(n.title, 18.5, 600, max); C.text(ctx, n.title, x + 2, 144, k, 600, ink); C.text(ctx, n.until, x + 2, 168, 18.5, 800, ink); ctx.globalAlpha = 1; }
    },
    eyeSize() { const e = this.eyesAt(); return e[1].x + e[1].r - e[0].x + e[0].r; },
    body(ctx) {
      const th = this.th, s = this.scroll, W = C.W, ink = this.ink; if (this.a.next && this.squeeze < 1) C.lip(ctx, 20 + this.eyeSize() / 2, 158 - s, 118, 40, 'Skip once', this.lip?.x);
      C.text(ctx, this.queue.length ? 'Coming up' : 'Nothing else today', 20, this.queueY - s, 17, 700, ink);
      for (const c of this.queue) { if (!this.seen(c.cy, 90)) continue; const r = c.r, y = c.cy - s; c.color = r.skipped ? th.off : th.on; c.shade = r.skipped ? th.offFold : th.onFold; c.shadow(ctx, th.deep); c.draw(ctx); if (r.skipped) C.blanket(ctx, c, '#FFFFFF', '#E9DDF5'); ctx.globalAlpha = c.alpha; const t = r.time.text; C.text(ctx, t, c.cx, y + 21, C.fit(t, 16, 800, this.cw - 4), 800, ink, 'center'); C.lines(ctx, r.skipped ? 'Bring back' : r.day !== 'Today' ? `${r.day}, ${r.title}` : r.title, c.cx, y + 38, 14, r.skipped ? 700 : 600, this.cw - 6, 2, ink); ctx.globalAlpha = 1; }
      const e = this.egg; e.shadow(ctx, th.deep); C.egg(ctx, e, '#FFF4E6', '#F0CDB0'); ctx.globalAlpha = e.alpha; C.lines(ctx, 'New alarm', e.cx, e.cy - s + 21, 16, 700, this.cw - 6, 2, ink); ctx.globalAlpha = 1;
      C.text(ctx, 'Groups', 20, this.groupY - s, 17, 700, ink);
      for (const c of this.rows) { if (!this.seen(c.cy, 100)) continue; const g = c.g, k = clamp(c.full01.x); c.color = mix(th.off, th.on, k); c.shade = mix(th.offFold, th.onFold, k); c.shadow(ctx, th.deep); c.draw(ctx, (x, b) => this.loafSkin(x, b, g, k, th)); }
    },
    loafSkin(ctx, b, g, k, th) {
      const ink = k > .5 ? th.onInk : th.offInk, x = 92 - b.w / 2, max = b.w - 92 - 88; ctx.save(); b.pen(ctx, .5); const up = lerp(0, -8, k); C.text(ctx, g.name, x, -4 + up, C.fit(g.name, 20, 700, max), 700, ink); const when = g.first ? `${g.first.time.h} to ${g.last.time.text}` : 'No alarms'; const line = k > .5 ? g.daysText : g.daysText; C.text(ctx, line, x, 15 + up, C.fit(line, 14.5, 600, max), 600, ink); ctx.globalAlpha *= clamp((k - .4) * 2); if (k > .4) C.text(ctx, when, x, 33 + up, 14.5, 600, ink); ctx.restore();
      /* the pocket: the little ones look out */
      b.at(b.w / 2 - 46, b.h * .5); const px = b.ox, py = b.oy, pw = 62, ph = lerp(38, 52, k); C.blob(ctx, px, py, pw, ph, ph * .48); ctx.fillStyle = C.INK; ctx.fill(); const n = Math.min(3, g.count), seat = [[0, 3], [-17, -8], [17, -7]]; ctx.save(); ctx.clip();
      for (let i = 0; i < n; i++) { const [dx, dy] = n === 2 ? [[-13, 0], [14, -4]][i] : seat[i], f = this.lings2 ||= [0, 1, 2].map(j => new C.Critter({ seed: 300 + j, eyes: { r: 5, lid: .1 } })), q = f[(i + g.id) % 3], bt = q.blinkT, bl = bt < 0 ? 0 : 1 - Math.abs(clamp(bt / .24) * 2 - 1); for (const s of [-1, 1]) C.eye(ctx, px + dx + s * 6.3, py + dy * ph / 52, 5.6, 6.2, { lid: g.on ? Math.max(.08, bl) : 1, low: 0, slope: 0, gx: q.gx.x, gy: q.gy.x, pr: 2.9, joy: 0, lidColor: th.onFold, line: th.on, white: '#FFFFFF', ink: C.INK }); } ctx.restore();
    },
    hits(b, f) {
      const a = this.a, W = C.W; if (a.next) b.hit('skip', 14, 134, this.eyeSize() + 12, 48, 'Skip once'); if (a.next) b.say('next', W * .45, 80, W * .5, 40, `Next ${a.next.time.text}, ${a.next.title}, ${a.next.until}`);
      for (const c of this.queue) b.hit(c.r.skipped ? 'unskip:' + c.r.key : 'nap:' + c.r.key, c.cx - this.cw / 2 + 2, c.cy - 66, this.cw - 4, 122, `${c.r.time.text} ${c.r.title}. ${c.r.skipped ? 'Bring back' : 'Skip once'}`);
      b.hit('new-alarm', this.egg.cx - this.cw / 2 + 2, this.egg.cy - 66, this.cw - 4, 112, 'New alarm');
      for (const c of this.rows) { const g = c.g; b.hit('group:' + g.id, 14, c.cy - 86, c.w - 84, 88, `${g.name}, ${g.daysText}, ${g.on ? 'on' : 'off'}`, { pressed: g.on }); b.hit('open-group:' + g.id, 14 + c.w - 82, c.cy - 86, 82, 88, `Open ${g.name}, ${g.count} alarms`); }
    },
    act(k, v) { if (k === 'nap') { L.skip(v); C.voice.yawn(1.3); return true; } return false; },
    press(k) { const [n, ...r] = k.split(':'), v = r.join(':'); if (n === 'skip') { (this.lip ||= new Spring(1, 420, 16)).to = .88; this.face.blink(); } else if (n === 'nap' || n === 'unskip') this.queue.find(c => c.r.key === v)?.poke(1); else if (n === 'group' || n === 'open-group') this.loaves.get(+v)?.poke(.7); else if (n === 'new-alarm') { this.egg.poke(1.2); this.egg.wantMouth = 1; } },
    release() { if (this.lip) this.lip.to = 1; this.egg.wantMouth = 0; },
    source(id) { const c = this.loaves.get(id); return c && { form: 'loaf', x: c.x, y: c.cy - this.scroll, w: c.w, h: c.h, eyes: c.eyes, color: c.color }; },
    actors() { return [...this.queue, ...this.rows]; },
    on(type) { if (type === 'skip') this.face.yawn(); else if (type === 'undo') this.face.blink(); }
  });
  const step = page.step; page.step = function (dt) { step.call(this, dt); this.lip?.step(dt); this.lings2?.forEach(q => { q.x = -999; q.step(dt); }); };

  /** A dark pill of a mouth with a word in it: the button of every face. */
  C.lip = (ctx, x, y, w, h, word, s = 1, size = 16.5, bg = C.INK, fg = '#FFFFFF') => { C.blob(ctx, x, y, w * s, h * (2 - s), h * .5); ctx.fillStyle = bg; ctx.fill(); C.text(ctx, word, x, y + size * .34, C.fit(word, size, 700, w - 16), 700, fg, 'center'); };
  /** Up to n lines, centred. */
  C.lines = (ctx, s, x, y, size, weight, max, n, color) => { const words = s.split(' '), out = ['']; for (const w of words) { const t = out.at(-1) ? out.at(-1) + ' ' + w : w; if (C.width(t, size, weight) <= max || !out.at(-1)) out[out.length - 1] = t; else out.push(w); } if (out.length > n) { out[n - 1] = out.slice(n - 1).join(' '); out.length = n; } out.forEach((t, i) => C.text(ctx, t, x, y + i * size * 1.14, C.fit(t, size, weight, max), weight, color, 'center')); };

  /* ---- inside one group ---- */
  new C.Page('group', {
    title: 'Group', lead: 'alarms', lings: new Map(), eyes: { lid: .14, pupil: .5 },
    enter(id) { this.gid = id; this.scroll = 0; this.age = 0; this.lings.clear(); this.update(true); },
    update() {
      const g = this.g = L.alarms().groups.find(q => q.id === this.gid), W = C.W; this.title = 'Alarms'; this.face.eyes.lid = g.on ? .14 : .7; let y = 206;
      this.rows = g.alarms.map(a => { let c = this.lings.get(a.id); if (!c) { c = C.alarmling(a.id, 58); this.lings.set(a.id, c); } if (c.on !== undefined && c.on !== a.on) a.on ? c.wake().hop(.9) : c.yawn(); c.on = a.on; c.sleep = a.on && g.on ? 0 : 1; c.a = a; c.x = 54; y += 84; c.cy = y; return c; });
      this.egg ||= new C.Critter({ seed: 78, form: 'egg', w: 52, h: 60, fold: 4, breath: .02, eyes: { r: 7.5, gap: .15, y: .6, pupil: .55, lid: 0 } }); y += 88; this.egg.cy = y; this.height = y + 40;
    },
    live(dt) { [...this.rows, this.egg].forEach((c, i) => { const q = this.rise(i); c.x = 54; c.y = c.cy - this.scroll + (1 - q) * 50; c.alpha = clamp(q * 1.6); c.step(dt, C.focus); }); this.lip?.step(dt); },
    head(ctx, s) { const g = this.g, W = C.W, x = lerp(20 + 132 + 14, 104, s), max = W - x - lerp(62, 14, s); if (s < .5) C.icon.cross(ctx, W - 31, 86 - this.scroll, 25, this.ink); const z = C.fit(g.name, lerp(28, 22, s), 800, max); C.text(ctx, g.name, x, lerp(96, 40, s), z, 800, this.ink); if (s < 1) { ctx.globalAlpha = 1 - s; const d = C.fit(g.daysText, 16.5, 600, max); C.text(ctx, g.daysText, x, 124, d, 600, this.ink); C.text(ctx, g.count === 1 ? '1 alarm' : `${g.count} alarms`, x, 146, 16.5, 600, this.ink); ctx.globalAlpha = 1; } },
    body(ctx) {
      const th = this.th, s = this.scroll, W = C.W, ink = this.ink, g = this.g; if (this.squeeze < 1) C.lip(ctx, 20 + 66, 164 - s, 118, 40, g.on ? 'Turn off' : 'Turn on', this.lip?.x);
      for (const c of this.rows) { if (!this.seen(c.cy, 90)) continue; const a = c.a, y = c.cy - s, live = a.on && g.on; c.color = live ? th.on : th.off; c.shade = live ? th.onFold : th.offFold; c.shadow(ctx, th.deep); c.draw(ctx); if (!a.on) C.blanket(ctx, c, '#FFFFFF', '#E9DDF5'); ctx.globalAlpha = c.alpha; const wT = C.width(a.time.h, 38, 800); C.text(ctx, a.time.h, 98, y - 22, 38, 800, ink); C.text(ctx, a.time.ap, 98 + wT + 5, y - 22, 17, 700, ink); C.text(ctx, a.on ? a.title : `${a.title}, off`, 98, y + 1, C.fit(a.title + (a.on ? '' : ', off'), 17, 600, W - 98 - 100), 600, ink); C.lip(ctx, W - 56, y - 26, 82, 38, 'Change', this.pressed === 'time:' + a.id ? .9 : 1, 16, th.deep, ink); ctx.globalAlpha = 1; }
      const e = this.egg, y = e.cy - s; e.shadow(ctx, th.deep); C.egg(ctx, e, '#FFFFFF', '#F1D9BF'); ctx.globalAlpha = e.alpha; C.text(ctx, 'New alarm', 98, y - 20, 21, 700, ink); ctx.globalAlpha = 1;
    },
    hits(b, f) { const W = C.W, g = this.g; b.hit('group:' + g.id, 20, 140, 132, 48, g.on ? 'Turn off' : 'Turn on', { pressed: g.on }); b.say('g', 160, 80, W - 170, 40, `${g.name}, ${g.daysText}`); for (const c of this.rows) { b.hit('alarm:' + c.a.id, 8, c.cy - 70, W - 112, 78, `${c.a.time.text} ${c.a.title}, ${c.a.on ? 'on' : 'off'}`, { pressed: c.a.on }); b.hit('time:' + c.a.id, W - 100, c.cy - 52, 88, 52, `Change ${c.a.title}`); } b.hit('new-alarm', 8, this.egg.cy - 66, W - 16, 76, `New alarm in ${g.name}`); b.hit('close', W - 58, 58, 54, 54, 'Back to all groups'); },
    press(k) { this.pressed = k; const [n, v] = k.split(':'); if (n === 'alarm' || n === 'time') this.lings.get(+v)?.poke(1); else if (n === 'new-alarm') this.egg.poke(1.2); else if (n === 'group') (this.lip ||= new Spring(1, 420, 16)).to = .88; },
    release() { this.pressed = ''; if (this.lip) this.lip.to = 1; },
    actors() { return this.rows; }
  });
})();
