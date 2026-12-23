/* Critters: the routine. Every step is a hungry one that wants to be fed with a tap; the days wind down the page
   as one long caterpillar; what runs low has grown thin. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2;
  const LOOK = [
    { form: 'egg', w: 1, h: 1.1, eyes: { r: .2, gap: .21, y: .7, pupil: .46, uneven: .06 }, mouthAt: { y: .34, w: .44, h: .5 } },
    { form: 'ball', w: 1.12, h: 1, eyes: { r: .15, gap: .14, y: .74, pupil: .56, uneven: .2 }, mouthAt: { y: .36, w: .56, h: .42 } },
    { form: 'pear', w: 1.16, h: 1.06, eyes: { r: .16, gap: .19, y: .76, pupil: .42, uneven: -.16 }, mouthAt: { y: .36, w: .4, h: .46 } },
    { form: 'block', w: 1, h: 1, eyes: { r: .19, gap: .24, y: .72, pupil: .4, uneven: .04, slope: -.2 }, mouthAt: { y: .3, w: .5, h: .4 } },
    { form: 'drop', w: 1.06, h: 1.14, eyes: { r: .14, gap: .16, y: .68, pupil: .5, uneven: .12, slope: .25 }, mouthAt: { y: .34, w: .46, h: .46 } },
    { form: 'bean', w: .9, h: 1.16, eyes: { r: .17, gap: .19, y: .74, pupil: .5, uneven: 0, tilt: .3 }, mouthAt: { x: .02, y: .42, w: .42, h: .5 } }
  ];
  C.muncher = (seed, u, i) => { const o = LOOK[i % LOOK.length]; return new C.Critter({ seed: seed * 23 + 7, form: o.form, w: o.w * u, h: o.h * u, fold: u * .08, breath: .02, eyes: { lid: .08, ...o.eyes, r: o.eyes.r * u }, mouthAt: { ...o.mouthAt, tongue: '#FF7C97', thick: 3.2 }, feet: { gap: .2, r: u * .11 } }); };

  new C.Page('routine', {
    title: 'Routine', eyes: { lid: .1, pupil: .5 }, bodies: new Map(), thin: new Map(), t: 0,
    enter() { this.scroll = 0; this.age = 0; this.keep = new Set(); this.update(true); },
    update(jump) {
      const r = this.r = L.routine(), W = C.W; let y = 200, i = 0; this.rows = []; this.heads = [];
      for (const s of r.slots) { this.heads.push({ s, y: y + 26, open: s.steps.some(q => q.state === 'todo' && !q.optional) }); y += 40;
        for (const q of s.steps) { let c = this.bodies.get(q.key); const done = q.state === 'done'; if (!c) { c = C.muncher(q.pid, 54, this.bodies.size); c.full01 = new Spring(done ? 1 : 0, 160, 11); this.bodies.set(q.key, c); c.done = done; } else if (jump) c.full01.set(done ? 1 : 0); c.full01.to = done ? 1 : 0; if (c.done !== done) { c.done = done; if (!done) { c.st.kick(3); } } c.q = q; y += 76; c.cy = y - 6; c.i = i++; this.rows.push(c); } y += 14; }
      for (const p of r.buy) this.keep.add(p.id); this.low = [...this.keep].map(id => r.stock.find(p => p.id === id)).filter(Boolean); this.lowY = y + 26; if (this.low.length) y += 40;
      this.slim = this.low.map((p, k) => { let c = this.thin.get(p.id); if (!c) { c = new C.Critter({ seed: p.id * 11, form: 'tube', w: 34, h: 62, fold: 4, breath: .02, eyes: { r: 8.5, gap: .2, y: .76, pupil: .5, lid: .4, slope: -.3, uneven: .1 }, mouthAt: { y: .5, w: .3, h: .3, thick: 2.6 }, feet: { gap: .2, r: 6 } }); c.fat = new Spring(0, 130, 9); this.thin.set(p.id, c); c.fat.set(clamp(p.left / 60)); } c.fat.to = clamp(p.left / 60); c.p = p; c.eyes.lid = p.left > 30 ? .1 : .44; c.eyes.slope = p.left > 30 ? 0 : -.35; c.sm.to = p.left > 30 ? .6 : -.5; y += 84; c.cy = y - 8; return c; });
      y += 22; this.histY = y + 20; y += 52; const cw = (W - 34) / 7, rh = cw * .98; this.worm = r.history.map((d, k) => { const row = k / 7 | 0, col = row % 2 ? 6 - k % 7 : k % 7; return { d, x: 17 + cw * (col + .5), y: y + rh * (row + .5) }; }); this.wormR = cw * .54; this.height = y + rh * 4 + 40;
      this.crawlHead ||= new C.Critter({ seed: 33, form: 'egg', w: 60, h: 60, fold: 4, eyes: { r: 12, gap: .2, y: .6, pupil: .52, lid: .12, uneven: .1 }, mouthAt: { y: .26, w: .26, h: .3, thick: 2.8 } }); const e = this.worm.at(-1); this.crawlHead.w = this.crawlHead.h = cw * 1.2; this.crawlHead.eyes.r = cw * .25; this.wormEnd = e;
    },
    live(dt) {
      this.t += dt; const s = this.scroll; for (const c of this.rows) { const q = this.rise(c.i), on = clamp(c.full01.x); c.full01.step(dt); c.x = 50; c.y = c.cy - s + (1 - q) * 50; c.alpha = clamp(q * 1.6); if (!this.seen(c.cy, 90)) continue; const todo = c.q.state === 'todo'; c.wantMouth = todo ? .62 + .12 * Math.sin(this.t * 2.2 + c.i * 1.9) : 0; c.sm.to = todo ? .1 : .9; c.eyes.lid = todo ? .06 : c.q.state === 'skip' ? .8 : .3; c.full = on * .22; c.step(dt, C.focus || (todo ? { x: C.W * .5, y: c.y - 40 } : null)); }
      this.slim.forEach((c, k) => { const q = this.rise(k + 6); c.fat.step(dt); c.x = 50; c.y = c.cy - s + (1 - q) * 50; const f = clamp(c.fat.x, 0, 1.2); c.w = lerp(29, 62, f); c.h = lerp(64, 60, f); if (this.seen(c.cy, 90)) c.step(dt, C.focus); });
      const e = this.wormEnd, h = this.crawlHead; h.x = e.x; h.y = e.y - s + this.wormR * .95; if (this.seen(e.y, 90)) h.step(dt); this.lipA?.step(dt);
    },
    head(ctx, s) {
      const r = this.r, W = C.W, x = lerp(20 + 132 + 14, 104, s), max = W - x - 16, t = `${r.done} of ${r.due}`, ink = this.ink; C.text(ctx, t, x, lerp(116, 42, s), C.fit(t, lerp(74, 30, s), 800, max), 800, ink); if (s < 1) { ctx.globalAlpha = 1 - s; C.text(ctx, r.next ? `Next, ${r.next.name}` : 'All done today', x + 2, 143, C.fit(`Next, ${r.next ? r.next.name : ''}`, 18.5, 600, max), 600, ink); C.text(ctx, `${r.streak} days in a row`, x + 2, 167, 18.5, 800, ink); ctx.globalAlpha = 1; }
    },
    body(ctx) {
      const th = this.th, s = this.scroll, W = C.W, ink = this.ink, night = L.part === 'night'; if (this.squeeze < 1) C.mouth(ctx, 86, 152 - s, 46, clamp(this.face.mo.x) * 26, .5, { line: C.INK, thick: 5, tongue: '#FF7C97' });
      for (const h of this.heads) { if (!this.seen(h.y, 50)) continue; C.text(ctx, h.s.name, 20, h.y - s, 21, 800, ink); C.text(ctx, h.open ? `${h.s.done} of ${h.s.due}` : 'Done', 20 + C.width(h.s.name, 21, 800) + 10, h.y - s, 16, 600, ink); if (h.open) C.lip(ctx, W - 64, h.y - s - 7, 98, 38, 'All done', this.pressed === 'slot-done:' + h.s.id ? .9 : 1, 16, th.deep, night ? '#FFFFFF' : C.INK); }
      for (const c of this.rows) { if (!this.seen(c.cy, 90)) continue; const q = c.q, k = clamp(c.full01.x), y = c.cy - s, skip = q.state === 'skip'; c.color = mix(th.off, th.on, k); c.shade = mix(th.offFold, th.onFold, k); c.mouthAt.line = C.INK; c.shadow(ctx, th.deep); c.draw(ctx); ctx.globalAlpha = c.alpha; const room = W - 98 - (q.timer ? 88 : 20), note = q.optional ? `Optional${q.note ? ', ' + q.note : ''}` : q.note; C.text(ctx, q.name, 98, y - (note ? 30 : 20), C.fit(q.name, 21, 700, room), 700, ink); if (note) C.text(ctx, skip ? 'Skipped today' : note, 98, y - 9, C.fit(note, 15.5, 600, room), 600, ink); if (q.timer) this.sprint(ctx, W - 46, y, q); ctx.globalAlpha = 1; }
      if (this.low.length) C.text(ctx, 'Running low', 20, this.lowY - s, 21, 800, ink);
      for (const c of this.slim) { if (!this.seen(c.cy, 90)) continue; const p = c.p, y = c.cy - s, ok = p.left > 30; c.color = ok ? th.on : th.off; c.shade = ok ? th.onFold : th.offFold; c.shadow(ctx, th.deep); c.draw(ctx); C.text(ctx, p.name, 98, y - 32, C.fit(p.name, 20, 700, W - 98 - 114), 700, ink); C.text(ctx, p.left === 1 ? '1 day left' : `${p.left} days left`, 98, y - 10, 16, ok ? 600 : 800, ink); if (!ok) C.lip(ctx, W - 62, y - 28, 92, 40, 'Bought', this.pressed === 'bought:' + p.id ? .9 : 1, 16.5); }
      this.days(ctx, th, s);
    },
    /** A small blue one that starts the step's own timer. */
    sprint(ctx, x, y, q) { const p = C.pal(), h = 50, k = this.pressed === 'steptimer:' + q.key ? .92 : 1; C.blob(ctx, x, y - h / 2 * k, 62 * (2 - k), h * k, 20); ctx.fillStyle = p.blue; ctx.fill(); C.text(ctx, String(Math.round(q.timer / 60)), x, y - 25, 21, 800, '#FFFFFF', 'center'); C.text(ctx, 'min', x, y - 9, 14, 600, '#FFFFFF', 'center'); },
    days(ctx, th, s) {
      if (!this.seen(this.histY + 200, 340)) return; const w = this.worm, R = this.wormR, ink = this.ink; C.text(ctx, 'Last 28 days', 20, this.histY - s, 21, 800, ink); const full = w.filter(q => q.d.mark === 'full').length; C.text(ctx, `${full} full`, 20 + C.width('Last 28 days', 21, 800) + 10, this.histY - s, 16, 600, ink);
      w.forEach((q, i) => {
        if (i === w.length - 1) return; const y = q.y - s + Math.sin(this.t * 1.5 - i * .55) * 1.6, m = q.d.mark, x = q.x; if (y < -40 || y > C.H + 40) return; const r = m === 'missed' ? R * .74 : R;
        if (m === 'missed') { ctx.strokeStyle = th.deep; ctx.lineWidth = 3.5; ctx.fillStyle = th.color; ctx.beginPath(); ctx.arc(x, y, r, 0, TAU); ctx.fill(); ctx.stroke(); }
        else { C.dot(ctx, x, y, r, m === 'full' ? th.onFold : th.offFold); C.dot(ctx, x - r * .06, y - r * .07, r * .92, m === 'full' ? th.on : th.off); if (m === 'part') { ctx.save(); ctx.beginPath(); ctx.arc(x - r * .06, y - r * .07, r * .92, 0, TAU); ctx.clip(); ctx.fillStyle = th.on; ctx.fillRect(x - r, y + r - r * 1.9 * q.d.done / q.d.due, r * 2, r * 2); ctx.restore(); } }
        const night = window.Ledger.part === 'night'; C.text(ctx, String(q.d.date), x, y + 5.5, 15.5, 700, m === 'full' ? (night ? C.INK : '#FFFFFF') : m === 'missed' ? ink : C.INK, 'center');
      });
      const h = this.crawlHead, p = C.pal(); h.color = window.Ledger.part === 'night' ? p.pink : '#FFB3D5'; h.shade = p.pinkFold; h.draw(ctx);
    },
    hits(b) {
      const W = C.W, r = this.r; b.say('sum', 160, 76, W - 170, 60, `${r.done} of ${r.due} done, ${r.streak} days in a row`);
      for (const h of this.heads) if (h.open) b.hit('slot-done:' + h.s.id, W - 122, h.y - 30, 112, 46, `${h.s.name}, all done`);
      for (const c of this.rows) { const q = c.q; b.hit('tick:' + q.key, 8, c.cy - 66, W - (q.timer ? 92 : 16), 74, `${q.name}. ${q.note}`, { pressed: q.state === 'done' }); if (q.timer) b.hit('steptimer:' + q.key, W - 82, c.cy - 58, 74, 62, `Start ${q.timer / 60} min for ${q.name}`); }
      for (const c of this.slim) { const p = c.p; b.say('low' + p.id, 98, c.cy - 50, 150, 40, `${p.name}, ${p.left} days left`); if (p.left <= 30) b.hit('bought:' + p.id, W - 114, c.cy - 52, 104, 48, `${p.name} bought`); }
      b.say('hist', 20, this.histY - 20, W - 40, 24, `Last 28 days, ${r.history.filter(q => q.mark === 'full').length} full`);
    },
    act(k, v) { if (k === 'steptimer') { const q = this.r.steps.find(x => x.key === v); L.startTimer(q.timer, q.name); return true; } return false; },
    press(k) { this.pressed = k; const i = k.indexOf(':'), n = k.slice(0, i), v = k.slice(i + 1); if (n === 'tick') { const c = this.bodies.get(v); c?.st.kick(-2.5); if (c && c.q.state === 'todo') c.mo.kick(5); } else if (n === 'bought') this.thin.get(+v)?.poke(1); }, release() { this.pressed = ''; },
    actors() { return this.rows.filter(c => c.y > 80 && c.y < C.H - 40); },
    on(type, e) {
      if (type === 'tick') { const c = this.bodies.get(e.key); if (!c) return; if (e.done) { c.gulp(); c.hop(.95); c.please(1.1); this.face.please(.8); this.face.mo.kick(4); } else { c.startle(.5); } if (e.allDone) this.party(); }
      else if (type === 'slotdone') { e.keys.forEach((k, i) => setTimeout(() => { const c = this.bodies.get(k); if (c) { c.gulp(); c.hop(1.1); c.please(1.2); S.awake(1.4); } }, 80 * i)); this.face.please(1.2); if (e.allDone) this.party(); }
      else if (type === 'buy') { const c = this.thin.get(e.id); if (c) { c.gulp(); c.please(1.3); c.hop(.7); } }
    },
    party() { this.rows.forEach((c, i) => setTimeout(() => { c.hop(1.2); c.please(1.3); S.awake(1.4); }, 260 + i * 70)); }
  });
})();
