/* Critters: money. The page is the frog: its eyes hide the amounts, its mouth takes an expense. The six who eat,
   the three who hold, the one who is waiting to be paid, and the log. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2, f = n => L.fmt.masked(n);
  const HOLD = [{ form: 'pear', color: '#C6F5D3', shade: '#8FDDA8', eyes: { r: .15, gap: .17, y: .74, pupil: .5, lid: .22, uneven: .12 } }, { form: 'block', color: '#A5E8C4', shade: '#66BE91', eyes: { r: .12, gap: .2, y: .74, pupil: .56, lid: .34, slope: .25 } }, { form: 'egg', color: '#E4F9A8', shade: '#B3D25C', eyes: { r: .19, gap: .19, y: .64, pupil: .46, lid: .05 } }];
  new C.Page('money', {
    title: 'Money', eyes: { lid: .2, pupil: .5 }, total: new Spring(0, 80, 18), level: new Spring(.5, 60, 8), open: 0, t: 0, lipF: new Spring(1, 420, 16),
    mouthAt() { return { x: 86, y: 160 - this.scroll, w: 136, h: 40 }; },
    enter() { this.scroll = 0; this.age = 0; this.open = 0; this.update(true); },
    update(jump) {
      const m = this.m = L.money(), W = C.W; this.total.to = m.total; this.level.to = clamp(1 - m.part); if (jump) { this.total.set(m.total); this.level.set(this.level.to); } this.face.eyes.lid = m.hidden ? 1 : .2; this.face.sleep = m.hidden ? 1 : 0;
      let y = 196; this.due = m.due.map((d, i) => { const c = this.waiter ||= new C.Critter({ seed: 61, form: 'bean', w: 52, h: 66, color: '#FFC83A', shade: '#E39A00', fold: 4.5, eyes: { r: 10.5, gap: .19, y: .72, pupil: .5, lid: .34, slope: .35, uneven: .08 }, mouthAt: { y: .42, w: .3, h: .3, thick: 3 }, feet: { gap: .2, r: 7.5, tap: true, color: '#E39A00' } }); c.sm.set(-.5); c.sm.to = -.5; c.d = d; y += 96; c.cy = y - 12; return c; });
      this.bellyY = y; y += 152; this.catY = y + 24; y += 40; const cw = (W - 16) / 3; this.six ||= L.CATS.map(c => C.folk(c, 82)); this.six.forEach((c, i) => { C.fed(c, m.categories[i], jump); c.cx = 8 + cw * (i % 3 + .5); c.cy = y + 98 + (i / 3 | 0) * 146; c.puffed = c.puff; }); this.cw = cw; y += 292 + 10;
      this.accY = y + 24; y += 40; const most = Math.max(...m.accounts.map(a => a.balance + a.invested)); this.holders = m.accounts.map((a, i) => { const h = HOLD[i % 3], all = a.balance + a.invested; let c = (this.keep ||= [])[i]; if (!c) c = this.keep[i] = new C.Critter({ seed: 201 + i, ...h, w: 90, h: 90, eyes: { ...h.eyes }, fold: 6, feet: { gap: .2, r: 9 }, mouthAt: { y: .42, w: .28, h: .2, thick: 3.4 } }); const u = lerp(58, 118, Math.sqrt(clamp(all / most))); c.w = u * [1.02, 1.04, .84][i % 3]; c.h = u * [1, .96, 1.04][i % 3]; c.eyes.r = h.eyes.r * u; c.feet.r = u * .11; c.a = a; c.cx = 8 + cw * (i + .5); c.cy = y + 124; return c; }); y += 124 + 74;
      this.soonY = y + 20; y += 34; this.soon = [...m.due.map(d => ({ t: d.name, n: d.amount, w: 'today' })), ...m.bills.map(b => ({ t: b.name, n: b.amount, w: b.text }))]; const rest = m.coming - this.soon.reduce((t, x) => t + x.n, 0); if (rest > 0) this.soon.push({ t: 'Things running low', n: rest, w: 'to buy again' }); this.soon.forEach(q => { q.y = y + 26; y += 34; }); y += 24;
      this.log = []; for (const d of m.log) { this.log.push({ day: d.day, spent: d.spent, y: y + 24 }); y += 36; for (const e of d.items) { this.log.push({ e, y: y + 28 }); y += 52; } y += 8; } this.height = y + 24;
    },
    live(dt) {
      this.t += dt; this.total.step(dt); this.level.step(dt); this.lipF.step(dt); const s = this.scroll; this.due.forEach((c, i) => { const q = this.rise(i); c.x = 48; c.y = c.cy - s + (1 - q) * 50; if (this.seen(c.cy, 90)) c.step(dt, C.focus); });
      this.six.forEach((c, i) => { const q = this.rise(i + 2); c.fill.step(dt); c.x = c.cx; c.y = c.cy - s + (1 - q) * 60; c.w = c.base.wide * 78; c.h = c.base.tall * 78; c.eyes.r = c.base.eyes.r * 78; if (c.w > this.cw - 6) c.w = this.cw - 6; c.wob = c.dizzy ? .035 : 0; if (this.seen(c.cy, 110)) c.step(dt, C.focus); }); this.holders.forEach((c, i) => { const q = this.rise(i + 5); c.x = c.cx; c.y = c.cy - s + (1 - q) * 60; c.sleep = this.m.hidden ? 1 : 0; if (this.seen(c.cy, 130)) c.step(dt, C.focus); });
    },
    head(ctx, s) {
      const m = this.m, W = C.W, x = lerp(20 + 132 + 18, 104, s), max = W - x - 16, t = f(Math.round(this.total.x)), z = C.fit(t, lerp(70, 30, s), 800, max); C.text(ctx, t, x, lerp(114, 42, s), z, 800, this.ink); if (s < 1) { ctx.globalAlpha = 1 - s; C.text(ctx, `${f(m.free)} free`, x + 2, 143, 18.5, 800, this.ink); C.text(ctx, `after ${f(m.coming)} coming up`, x + 2, 166, C.fit(`after ${f(m.coming)} coming up`, 16.5, 600, max), 600, this.ink); C.text(ctx, m.hidden ? 'Tap the eyes to show' : 'Tap the eyes to hide', W - 20, 36, 15, 600, this.ink, 'right'); ctx.globalAlpha = 1; }
    },
    body(ctx) {
      const th = this.th, s = this.scroll, W = C.W, ink = this.ink, m = this.m, p = C.pal(); if (this.squeeze < 1) { const q = this.mouthAt(); C.purse(ctx, q.x, q.y, q.w * this.lipF.x, q.h, { ...p, frogFold: th.deep }, 'Add expense', 16); }
      for (const c of this.due) { if (!this.seen(c.cy, 90)) continue; const y = c.cy - s, d = c.d; c.shadow(ctx, th.deep); c.draw(ctx); C.text(ctx, d.name, 88, y - 50, 20, 700, ink); { const t = `${f(d.amount)}, ${d.text}`; C.text(ctx, t, 88, y - 28, C.fit(t, 16, 600, W - 268), 600, ink); } C.lip(ctx, W - 58, y - 42, 84, 42, 'Log it', this.pressed === 'log-due:' + d.id ? .9 : 1); const x = W - 58 - 42 - 8 - 32; C.blob(ctx, x, y - 42, 64, 42, 21); ctx.fillStyle = th.deep; ctx.fill(); C.text(ctx, 'Skip', x, y - 36.5, 16.5, 700, '#FFFFFF', 'center'); }
      this.bellyArt(ctx, th, s, m, p);
      C.text(ctx, 'Limits this month', 20, this.catY - s, 21, 800, ink);
      for (const c of this.six) { if (!this.seen(c.cy, 120)) continue; const y = c.cy - s, l = c.lim; c.shadow(ctx, th.deep); c.draw(ctx, C.belly); C.text(ctx, l.name, c.cx, y + 20, 17, 700, ink, 'center'); const t = !l.limit ? `${f(l.spent)} spent` : l.over ? `${f(-l.left)} over` : `${f(l.left)} left`; if (l.over || l.near) { const w = C.width(t, 15.5, 800) + 18; C.blob(ctx, c.cx, y + 35, w, 25, 12); ctx.fillStyle = l.over ? '#FFFFFF' : p.gold; ctx.fill(); C.text(ctx, t, c.cx, y + 40.5, 15.5, 800, l.over ? '#B3200F' : C.INK, 'center'); } else C.text(ctx, t, c.cx, y + 40, 15.5, 600, ink, 'center'); }
      C.text(ctx, 'Accounts', 20, this.accY - s, 21, 800, ink);
      for (const c of this.holders) { if (!this.seen(c.cy, 130)) continue; const y = c.cy - s, a = c.a; c.shadow(ctx, th.deep); c.draw(ctx); C.text(ctx, a.name, c.cx, y + 21, 17, 700, ink, 'center'); C.text(ctx, f(a.balance), c.cx, y + 43, 20, 800, ink, 'center'); if (a.invested) C.text(ctx, `${f(a.invested)} invested`, c.cx, y + 62, C.fit(`${f(a.invested)} invested`, 14, 600, this.cw - 4), 600, ink, 'center'); }
      if (this.seen(this.soonY + 60, 140)) { C.text(ctx, 'Coming up', 20, this.soonY - s, 21, 800, ink); C.text(ctx, f(m.coming), W - 20, this.soonY - s, 21, 800, ink, 'right'); for (const q of this.soon) { C.text(ctx, q.t, 20, q.y - s, 17, 600, ink); C.text(ctx, q.w, 20 + C.width(q.t, 17, 600) + 8, q.y - s, 15, 500, ink); C.text(ctx, f(q.n), W - 20, q.y - s, 17, 700, ink, 'right'); } }
      for (const q of this.log) { if (!this.seen(q.y, 60)) continue; const y = q.y - s; if (!q.e) { C.text(ctx, q.day, 20, y, 19, 800, ink); if (q.spent) C.text(ctx, f(q.spent), W - 20, y, 16, 600, ink, 'right'); continue; } this.entry(ctx, q.e, y, W, ink, th); }
    },
    /** One entry: a small head of the one who ate it. */
    entry(ctx, e, y, W, ink, th) {
      const i = L.CATS.indexOf(e.category), base = i >= 0 ? this.six[i].base : null, col = base ? base.color : '#FFC83A', on = this.open === e.id, x = 38; C.oval(ctx, x, y - 4, 16, 14.5, base ? base.shade : '#E39A00'); C.oval(ctx, x - 1, y - 5.5, 14.8, 13, col); for (const s of [-1, 1]) { C.dot(ctx, x + s * 5, y - 7, 4.6, '#FFFFFF'); C.dot(ctx, x + s * 5 + (on ? 1.6 : .4), y - 6.6, 2.5, C.INK); }
      const right = on ? 112 : C.width(e.text, 18, 800) + 30; C.text(ctx, e.title, 66, y - 3, C.fit(e.title, 17.5, 600, W - 66 - right), 600, ink); const sub = `${e.type === 'move' ? `${e.account} to ${e.to}` : e.category && e.category !== e.title ? e.category : e.account}, ${e.time}`; C.text(ctx, sub, 66, y + 14, C.fit(sub, 14, 500, W - 66 - right), 500, ink);
      if (on) C.lip(ctx, W - 62, y - 2, 88, 40, 'Delete', this.pressed === 'delete:' + e.id ? .9 : 1, 16); else C.text(ctx, e.text, W - 20, y + 3, 18, 800, ink, 'right');
    },
    bellyArt(ctx, th, s, m, p) {
      const W = C.W, y0 = this.bellyY - s, h = 144; if (y0 > C.H || y0 + h < 0) return; const cx = W / 2, rx = W * .47, ry = h / 2; ctx.save(); ctx.beginPath(); ctx.ellipse(cx, y0 + ry, rx, ry, 0, 0, TAU); ctx.fillStyle = p.bellyLow; ctx.fill(); ctx.clip(); const y = lerp(y0 + h, y0, clamp(this.level.x)), k = this.level.v * 20 + Math.sin(this.t * .8) * 1.5; ctx.fillStyle = p.belly; ctx.beginPath(); ctx.moveTo(0, y + k); ctx.quadraticCurveTo(cx, y - k * 2, W, y + k); ctx.lineTo(W, y0 + h + 9); ctx.lineTo(0, y0 + h + 9); ctx.fill(); ctx.restore();
      C.text(ctx, f(m.perDay), cx, y0 + 61, 52, 800, C.INK, 'center'); C.text(ctx, 'a day left', cx, y0 + 83, 18, 700, C.INK, 'center'); C.text(ctx, `${f(m.spent)} of ${f(m.limit)} spent`, cx, y0 + 107, 16, 600, C.INK, 'center'); C.text(ctx, m.daysLeft === 1 ? 'last day of the month' : `${m.daysLeft} days to go`, cx, y0 + 126, 15, 600, C.INK, 'center');
    },
    hits(b) {
      const W = C.W, m = this.m; b.hit('hide', 12, 58, 146, 72, m.hidden ? 'Show amounts' : 'Hide amounts', { pressed: m.hidden }); b.hit('spend', 14, 134, 146, 54, 'Add expense'); b.say('total', 166, 70, W - 176, 100, `${f(m.total)} in total, ${f(m.free)} free after ${f(m.coming)} coming up`);
      for (const c of this.due) { const d = c.d, y = c.cy; b.hit('log-due:' + d.id, W - 104, y - 66, 92, 48, `Log ${d.name}`); b.hit('skip-due:' + d.id, W - 174, y - 66, 70, 48, `Skip ${d.name}`); b.say('due' + d.id, 88, y - 66, W - 270, 44, `${d.name} ${f(d.amount)}, ${d.text}`); }
      b.say('day', 40, this.bellyY + 24, W - 80, 90, `${f(m.perDay)} a day left, ${f(m.spent)} of ${f(m.limit)} spent`); for (const c of this.six) { const l = c.lim; b.say('c' + l.name, c.cx - this.cw / 2 + 4, c.cy + 6, this.cw - 8, 40, `${l.name} ${l.limit ? (l.over ? f(-l.left) + ' over' : f(l.left) + ' left') : f(l.spent) + ' spent'}`); } for (const c of this.holders) b.say('a' + c.a.id, c.cx - this.cw / 2 + 4, c.cy + 6, this.cw - 8, 56, `${c.a.name} ${f(c.a.balance)}`);
      for (const q of this.log) if (q.e) { const e = q.e; b.hit('entry:' + e.id, 8, q.y - 30, W - (this.open === e.id ? 122 : 16), 50, `${e.title} ${e.text}`, { pressed: this.open === e.id }); if (this.open === e.id) b.hit('delete:' + e.id, W - 112, q.y - 28, 102, 50, `Delete ${e.title}`); }
    },
    act(k, v) { if (k === 'entry') { this.open = this.open === +v ? 0 : +v; C.voice.click(.8); S.sync(); return true; } if (k === 'delete') { this.open = 0; L.deleteEntry(+v); return true; } return false; },
    press(k) { this.pressed = k; if (k === 'spend') this.lipF.to = .93; else if (k === 'hide') this.face.pop.kick(-2); }, release() { this.pressed = ''; this.lipF.to = 1; },
    actors() { return [...this.due, ...this.six, ...this.holders].filter(c => c.y > 80 && c.y < C.H - 20); },
    on(type, e) { if (type === 'hidden') { this.face.blink(); for (const c of this.holders) c.st.kick(-1.5); } else if (type === 'due') this.face.please(.8); else if (type === 'spend') this.face.please(.6); else if (type === 'delentry') this.face.startle(.5); }
  });
})();
