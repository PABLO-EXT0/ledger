/* Machine: the money drawer. Free money, the bill in its clip, an edge meter for each limit, the accounts, and the log on its roll. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, Spring, frames } = Kit, S = M.sound, { el, move, tap, keyAt } = M, { px, field, rbox, sd, cover, shade, edge, sm, MAT, recipes: r } = M;

  /* an upright edge meter: a narrow ivory scale, red above the limit */
  r.edgemeter = (g, w, h, o, pad) => {
    const f = 5, x0 = f, x1 = w - f, y0 = f, y1 = h - f, ink = M.FACE.ink; r.frame(g, w, h, { f, r: 7 }, pad);
    field(g, x0, y0, x1 - x0, y1 - y0, (X, Y) => { const d = rbox(X - w / 2, Y - h / 2, (x1 - x0) / 2, (y1 - y0) / 2, 3), a = cover(d); if (!a) return 0; const v = (X - w / 2) / (w / 2), u = (Y - h / 2) / (h / 2); M.face(-d, 0.95 - Math.abs(u) * 0.55, 0, 0); px.mul(1 - 0.30 * (1 - sm(-1, 6, -rbox(X + 1.5 - w / 2, Y - 3 - h / 2 + 6, (x1 - x0) / 2, (y1 - y0) / 2, 3))) - 0.10 * v * v); return a; });
    const T = p => M.emy(h, p); g.fillStyle = M.L.glow === 1 ? '#b3180f' : '#c4231a'; g.fillRect(x1 - 13, T(1.25), 9, T(1) - T(1.25));
    g.fillStyle = ink; for (let i = 0; i <= 10; i++) { const p = i / 8, big = i % 4 === 0; g.fillRect(x1 - (big ? 24 : 20), T(p) - (big ? 1 : 0.5), big ? 20 : 16, big ? 2 : 1); }
  };
  M.emy = (h, p) => h - 5 - 12 - (h - 10 - 24) * clamp(p, -0.03, 1.28) / 1.25;
  r.emhand = (g, w, h, o) => { g.fillStyle = o.shade ? `rgba(20,14,4,${M.L.shadow * 0.8})` : '#191817'; g.beginPath(); g.moveTo(0, h / 2 - 2.6); g.lineTo(w - 13, h / 2 - 1); g.lineTo(w - 13, h / 2 + 1); g.lineTo(0, h / 2 + 2.6); g.fill(); g.fillStyle = o.shade ? g.fillStyle : '#1f9d63'; g.beginPath(); g.moveTo(w - 15, h / 2 - 5); g.lineTo(w - 2, h / 2); g.lineTo(w - 15, h / 2 + 5); g.fill(); };
  /* a spring clip of nickel */
  r.clip = (g, w, h, o, pad) => {
    const f = (x, y) => rbox(x, y, w / 2, h / 2, 5); field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - w / 2, y = Y - h / 2; if (f(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.7); });
    field(g, 0, 0, w, h, (X, Y) => { const x = X - w / 2, y = Y - h / 2, d = f(x, y), a = cover(d); if (!a) return 0; const e = edge(-d, 3, 62); px.lit(MAT.nickel, sd.gx * e, sd.gy * e + (Y / h - 0.5) * 0.9, 1); return a; }); g.save(); g.translate(w / 2, h / 2); r.screwAt(g, Math.min(5, h * 0.3), 0.5); g.restore();
  };

  M.Edge = class {
    constructor(w, h) {
      this.w = w; this.h = h; this.el = el('div', 'abs'); this.el.style.cssText = `width:${w}px;height:${h}px`; const win = el('div', 'inner'); win.style.cssText = `left:5px;top:5px;width:${w - 10}px;height:${h - 10}px;border-radius:3px`; const hw = w - 24; this.a = M.put('emhand', hw, 14, { shade: 1 }).at(1, 2); this.b = M.put('emhand', hw, 14, {}).at(0, 0); this.hand = el('div', 'abs'); this.hand.append(this.a.el, this.b.el); this.sh = new M.Shutter(w - 10, h - 10, 3); win.append(this.hand, M.put('glass', w - 10, h - 10, { r: 3 }).el, this.sh.el); this.el.append(M.put('edgemeter', w, h, { pad: 10 }).el, win);
      this.sp = new Spring(0, 70, 6.5); this.show(); M.loose(k => { if (!this.el.isConnected) return false; if (!Kit.calm) { this.sp.v += (Math.random() - 0.4) * 0.5 * k; this.go(); } });
    }
    show() { this.hand.style.transform = `translateY(${(M.emy(this.h, this.sp.x) - 5 - 7).toFixed(1)}px)`; }
    set(p, now) { p = Math.min(p, 1.24); if (now || Kit.calm) { this.sp.set(p); this.show(); } else if (p !== this.sp.to) { this.sp.to = p; this.go(); } }
    go() { this.off ||= frames(dt => { this.sp.step(dt); this.show(); if (this.sp.still) { this.off = null; return false; } }); }
  };

  M.Areas.money = class {
    constructor(W, home) {
      const top = home.heads.money, h = this.h = home.A - top, m = this.m = home.m, CW = this.CW = home.CW, d = M.drawer('money', W, top, h); this.el = d.el; this.sc = d.sc; this.box = d.box; this.W = W; this.home = home; const half = home.cw, x2 = W - m - half;
      // the free half of the head: two keys that come up with the drawer
      const hy = home.yd + home.dh + 8 - home.yh, hw = Math.floor((half - 8) * 0.58), hx = this.hx = el('div', 'headx'); hx.style.cssText = `left:${x2 - 12}px;top:${-(home.heads.money - home.yh) - 6}px;width:${W - x2 + 12}px;height:${home.heads.money - home.yh + 6}px`; this.el.append(hx);
      keyAt(hx, 12, 6, { w: hw, h: hy, c: 'green', html: 'Spend', cls: 'go2', r: 7, hook: 'spend', aria: 'Add an expense' }, () => M.open('spend')); this.hide = keyAt(hx, hw + 20, 6, { w: half - hw - 8, h: hy, c: 'black', html: 'Hide', cls: 'go2', r: 7, hook: 'hide', aria: 'Hide amounts' }, () => { S.shutter(!L.money().hidden); Kit.buzz(12); L.toggleHidden(); });
      let y = 14; const at = (e, x, yy) => { this.box.append(move(e, x, yy)); return e; };
      at(M.legend('Free after bills', 'abs'), m, y); this.free = new M.Counter({ cells: ['d', 'd', ',', 'd', 'd', 'd'], w: Math.floor((half - 8 - 13.5) / 5 * 2) / 2, h: 34, fs: 33, mark: 6, shutter: true, label: 'Free after bills' }); at(this.free.el, m, y + 20); this.come = el('div', 'abs sum2'); at(this.come, x2, y + 19); y += 78;
      this.due = el('div', 'rel'); this.lower = el('div', 'rel'); this.box.append(this.due, this.lower); this.due.style.cssText = `position:absolute;left:0;right:0;top:${y}px`; this.y0 = y; this.lower.style.cssText = 'position:absolute;left:0;right:0;top:0;will-change:transform'; this.gap = new Spring(0, 130, 19); this.low(); this.dues = new Map(); this.box.style.height = '900px'; this.lastS = 0;
      this.sc.addEventListener('scroll', () => { const s = this.sc.scrollTop; if (Math.abs(s - this.lastS) > 24 && M.nav.cur === 'money') { this.lastS = s; if (s > this.logY - this.h * 0.7) S.paper(1.2); } }, { passive: true });
    }
    low() {
      const { m, CW, W, lower } = this, lim = L.money().limits, n = Math.max(1, lim.length), gw = 10, w = Math.floor((CW - (n - 1) * gw) / n), eh = 132, ew = Math.min(64, w - 8); let y = 0; lower.append(move(M.legend('Limits this month', 'big abs'), m, y)); y += 28; this.em = {};
      lim.forEach((c, i) => { const b = el('div', 'abs em'); b.style.cssText = `left:${m + i * (w + gw)}px;top:${y}px;width:${w}px;height:${eh + 48}px`; const E = new M.Edge(ew, eh), lamp = new M.Lamp('red', 13, { halo: 3.2 }); move(E.el, (w - ew) / 2, 0); const t = el('div', 'abs'); t.style.cssText = `left:-4px;right:-4px;top:${eh + 9}px`; t.append(el('b'), el('span')); t.firstChild.textContent = c.name; b.append(E.el, t); move(lamp.el, (w - ew) / 2 + 11, 11); E.el.append(lamp.el); move(lamp.el, 11, 11); lower.append(b); this.em[c.key] = { E, lamp, t: t.lastChild }; }); y += eh + 56;
      this.no = el('div', 'abs sum2'); lower.append(move(this.no, m, y)); this.no.style.width = CW + 'px'; y += 38; const acc = L.money().accounts, aw = (CW - 16) / 3; this.ac = {}; lower.append(move(M.legend('Accounts', 'big abs'), m, y)); y += 28;
      acc.forEach((a, i) => { const x = m + i * (aw + 8), c = new M.Counter({ cells: ['d', 'd', 'd', 'd', 'd'], w: Math.floor((aw - 8 - 6) / 5 * 2) / 2, h: 34, fs: 32, shutter: true, label: a.name }); lower.append(move(c.el, x, y)); const t = el('div', 'abs em'); t.style.cssText = `left:${x}px;top:${y + 51}px;width:${c.w}px`; t.append(el('b'), el('span')); t.firstChild.textContent = a.name; lower.append(t); this.ac[a.id] = { c, t: t.lastChild }; }); y += 100;
      lower.append(move(M.legend('Log', 'big abs'), m, y)); y += 26; this.logRel = y; this.slot = M.put('paperslot', CW, 15, { pad: 6 }).at(m, y); this.roll = el('div', 'roll'); this.roll.style.cssText = `position:absolute;left:${m + 14}px;width:${CW - 28}px;top:${y + 8}px;min-height:120px;padding-top:4px`; const cv = this.slot.el; lower.append(this.roll, cv);
    }
    show(o = {}) { if (o.log) { const to = this.logY - 6; if (Kit.calm) { this.sc.scrollTop = to; return; } const sp = new Spring(this.sc.scrollTop, 90, 19); sp.to = to; this.stopS?.(); this.stopS = frames(dt => { sp.step(dt); this.sc.scrollTop = sp.x; if (Math.abs(sp.x - to) < 1) return false; }); this.sc.addEventListener('pointerdown', () => this.stopS?.(), { once: true }); } else if (M.nav.p.money.x < 0.1) this.sc.scrollTop = 0; }
    get logY() { return this.y0 + this.gap.to + this.logRel; }
    place() { this.lower.style.transform = `translateY(${(this.y0 + this.gap.x).toFixed(1)}px)`; }
    update(type, now) {
      const mo = L.money(), f = L.fmt.masked, hid = mo.hidden; this.free.set(M.amount(mo.free, 5), { now, dir: type === 'undo' ? 1 : -1 }); this.free.sh.set(hid, now); this.free.say(hid ? 'hidden' : L.fmt.money(mo.free)); this.come.innerHTML = `<b>${f(mo.coming)}</b> coming up<br>${mo.daysLeft} days to go`; this.hide.latch(hid, now); this.hide.label.textContent = hid ? 'Show' : 'Hide'; this.hide.el.setAttribute('aria-pressed', hid); this.hide.el.setAttribute('aria-label', hid ? 'Show amounts' : 'Hide amounts');
      for (const c of mo.limits) { const q = this.em[c.key]; if (!q) continue; q.E.set(c.part, now); q.E.sh.set(hid, now); q.lamp.set((c.near || c.over) && !hid, now); if (c.over && !hid && !now) q.lamp.blink(); else if (c.over && !hid) q.lamp.set(true, true); q.t.textContent = hid ? '••••' : c.over ? `${L.fmt.num(c.left)} over` : `${f(c.left)} left`; q.t.classList.toggle('over', c.over); }
      const nl = mo.categories.filter(c => !c.limit && c.spent); this.no.innerHTML = nl.length ? `${nl.map(c => `${c.name} <b>${f(c.spent)}</b>`).join(', ')}, no limit` : ''; for (const a of mo.accounts) { const q = this.ac[a.id]; q.c.set(M.amount(a.balance, 5), { now }); q.c.sh.set(hid, now); q.c.say(hid ? 'hidden' : L.fmt.money(a.balance)); q.t.textContent = a.invested ? `${f(a.invested)} invested` : ''; }
      this.bills(mo, now); const sig = JSON.stringify(mo.log.map(d => d.items.map(i => [i.id, i.text]))); if (sig !== this.sig) { this.sig = sig; this.paper(mo, now); }
    }
    bills(mo, now) {
      const { m, CW } = this, BH = 138, ids = new Set(mo.due.map(d => d.id)); for (const [id, q] of this.dues) if (!ids.has(id)) { this.dues.delete(id); q.el.inert = true; q.lamp.drop(); let t = 0; if (now || Kit.calm) q.el.remove(); else frames(dt => { t += dt; q.el.style.transform = `translate(${(t * t * 90).toFixed(1)}px,${(-90 * t + t * t * 1500).toFixed(1)}px) rotate(${(t * 34).toFixed(1)}deg)`; q.el.style.opacity = clamp(1.5 - t * 3.2); if (t > 0.46) { q.el.remove(); return false; } }); }
      mo.due.forEach((d, i) => {
        let q = this.dues.get(d.id); if (!q) {
          const e = el('div', 'abs'); e.style.cssText = `left:${m}px;top:${i * BH}px;width:${CW}px;height:${BH - 14}px`; const c = el('div', 'abs bill'); c.style.cssText = `left:0;top:8px;width:${CW}px;height:66px`; c.innerHTML = '<span class="t"></span><span class="s"></span><span class="a"></span>'; const lamp = new M.Lamp('green', 16, { halo: 2.6 }); move(lamp.el, 15, 33); c.append(lamp.el); lamp.blink(); e.append(c, M.put('clip', 58, 18, { pad: 8 }).at(CW / 2 - 29, 0).el); const kw = Math.floor((CW - 8) * 0.6);
          keyAt(e, 0, 80, { w: kw, h: 48, c: 'green', html: 'Paid, log it', cls: 'go2', hook: 'log-due:' + d.id, aria: `Log ${d.name} as paid` }, () => { S.print(); Kit.buzz(14); L.logDue(d.id); }); keyAt(e, kw + 8, 80, { w: CW - 8 - kw, h: 48, c: 'black', html: 'Skip', cls: 'go2', hook: 'skip-due:' + d.id, aria: `Skip ${d.name}` }, () => { S.paper(2); L.skipDue(d.id); }); this.due.append(e); this.dues.set(d.id, q = { el: e, c, lamp });
        }
        const [t, s, a] = q.c.querySelectorAll('span'); t.textContent = d.name; s.textContent = `Due today from ${d.account}`; a.textContent = L.fmt.masked(d.amount);
      });
      const to = mo.due.length * BH + (mo.due.length ? 6 : 0); if (now || Kit.calm) { this.gap.set(to); this.place(); this.size(); } else if (to !== this.gap.to) { this.gap.to = to; this.job ||= frames(dt => { this.gap.step(dt); this.place(); if (this.gap.still) { this.job = null; this.size(); return false; } }); }
    }
    paper(mo, now) {
      this.roll.textContent = ''; this.on = null; for (const d of mo.log) {
        const h = el('div', 'day'); h.innerHTML = `<span></span><span>${d.spent ? L.fmt.masked(d.spent) : ''}</span>`; h.firstChild.textContent = d.day; this.roll.append(h);
        for (const i of d.items) { const row = el('div', 'row'), b = el('button', 'en', '<span class="l"><b></b><span></span></span><span class="r"></span>'); b.type = 'button'; b.dataset.do = 'entry:' + i.id; b.querySelector('b').textContent = i.title; b.querySelector('.l span').textContent = [i.category && i.category !== i.title ? i.category : '', i.to ? `${i.account} to ${i.to}` : i.account, i.time].filter(Boolean).join(', '); const a = b.querySelector('.r'); a.textContent = i.text; a.classList.toggle('plus', i.sign > 0); b.setAttribute('aria-label', `${i.title}. Tap to delete`); tap(b, () => this.pick(row, i)); row.append(b); this.roll.append(row); }
      }
      this.size(); if (!now && M.nav.cur === 'money') { S.paper(2); const sp = new Spring(-10, 300, 16); sp.to = 0; frames(dt => { sp.step(dt); this.roll.style.transform = `translateY(${sp.x.toFixed(1)}px)`; if (sp.still) return false; }); }
    }
    pick(row, i) { const was = this.on; if (was) { was.k.el.remove(); was.row.classList.remove('on'); this.on = null; if (was.row === row) { S.paper(1.5); return; } } S.tick(); row.classList.add('on'); const k = new M.Key({ w: 92, h: 46, c: 'black', html: 'Delete', cls: 'dele', r: 6, hook: 'delete-entry:' + i.id, aria: `Delete ${i.title}` }); tap(k.el, () => { S.tear(); L.deleteEntry(i.id); }); row.append(k.el); this.on = { row, k }; }
    size() { const n = this.roll.children.length; let h = 4; for (const c of this.roll.children) h += c.className === 'day' ? 42 : 48; this.box.style.height = this.logY + 8 + Math.max(120, h + 10) + 22 + 'px'; return n; }
  };
})();
