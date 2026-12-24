/* Machine: the routine. A bed of latching keys on the start panel, and the drawer with every row of keys. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, Spring, frames } = Kit, S = M.sound, { el, move, tap } = M;

  /** One latching key of a step: its lamp is lit when done and blinks when it is next. */
  M.StepKey = class {
    constructor(step, w, h, { fs = 16, lamp = 13, note = false } = {}) {
      const k = this.key = new M.Key({ w, h, c: 'ivory', cls: 'ivory step' + (note ? ' tall' : ''), r: 6, aria: step.name }); this.step = step; this.lamp = new M.Lamp('pink', lamp, { halo: 3.2, k: 0.9 });
      k.shade.el.remove(); k.label.append(this.lamp.el); const t = el('span', 'nm'); t.textContent = step.name; t.style.fontSize = fs + 'px'; k.label.append(t); this.el = k.el;
      const words = step.name.split(' '), long = Math.max(...words.map(x => M.tw(x, `600 ${fs}px "Barlow Condensed"`))); if (long > w - 10) t.style.fontSize = Math.max(13, fs * (w - 10) / long) + 'px';
      if (note && step.note) { const q = el('span', 'nt'); q.textContent = step.note; k.label.append(q); }
      tap(k.el, () => { const on = this.step.state !== 'done'; if (on) S.latch(); else S.release(); Kit.buzz(on ? 14 : 8); L.tick(this.step.key); });
    }
    set(step, next, now) {
      this.step = step; const done = step.state === 'done', skip = step.state === 'skip'; this.key.latch(done, now); if (done) this.lamp.set(true, now); else if (next) this.lamp.blink(); else this.lamp.set(false, now);
      this.el.dataset.do = next && this.home ? 'tick-next' : `tick:${step.key}`; this.el.setAttribute('aria-pressed', done); this.el.setAttribute('aria-label', `${step.name}, ${done ? 'done' : skip ? 'skipped' : next ? 'next' : 'not done'}`); this.el.classList.toggle('skipped', skip);
    }
  };

  /* The bed on the start panel: today's keys in one row that slides sideways, marked Morning, Shower, Night. */
  M.KeyBed = class {
    constructor(host, { w, h, m }) {
      this.host = host; this.w = w; this.h = h; this.m = m; const cw = w - 2 * m; this.in = cw - 6; host.append(M.put('well', cw, h + 7, { r: 9 }).at(m, 0).el);
      this.sc = el('div', 'bedsc'); this.sc.style.cssText = `left:${m + 3}px;top:3px;width:${this.in}px;height:${h + 1}px`; this.row = el('div', 'bedrow'); this.sc.append(this.row); host.append(this.sc); this.kw = Math.floor((this.in - 17 - 4 * 3 - 13) / 4); this.sp = new Spring(0, 150, 24);
      this.sc.addEventListener('pointerdown', () => { this.off?.(); this.off = null; });
    }
    update(r, now) {
      const sig = r.steps.map(s => s.key).join(); if (sig !== this.sig) {
        this.sig = sig; this.row.textContent = ''; this.keys = new Map(); let slot = '';
        for (const s of r.steps) { if (s.slot !== slot) { slot = s.slot; const d = el('div', 'tab', `<span>${s.slotName}</span>`); d.style.height = this.h + 'px'; this.row.append(d); } const k = new M.StepKey(s, this.kw, this.h, { fs: 16, lamp: this.h > 62 ? 14 : 12 }); k.home = true; this.keys.set(s.key, k); this.row.append(k.el); }
      }
      for (const s of r.steps) this.keys.get(s.key).set(s, r.next?.key === s.key, now); const n = r.next || r.steps.filter(s => s.state === 'done').at(-1); if (n && n.key !== this.seen) { this.seen = n.key; this.reveal(n.key, now); }
    }
    /** Slides the bed so that the key can be seen, with the start of its group if there is room. */
    reveal(key, now) {
      const k = this.keys.get(key); if (!k) return; const x = k.el.offsetLeft, w = this.kw, s = this.sc.scrollLeft, V = this.in; if (!now && x - 20 >= s - 1 && x + w <= s + V + 1) return;
      let tab = k.el.previousElementSibling; while (tab && !tab.classList.contains('tab')) tab = tab.previousElementSibling; let to = tab ? tab.offsetLeft : x; if (x + w > to + V) to = x + w - V + 4; to = clamp(to, 0, this.row.scrollWidth - V);
      if (now || Kit.calm) { this.sc.scrollLeft = to; return; } this.sp.set(s); this.sp.to = to; S.slide(); this.off?.(); this.off = frames(dt => { this.sp.step(dt); this.sc.scrollLeft = this.sp.x; if (Math.abs(this.sp.x - to) < 0.4 && Math.abs(this.sp.v) < 4) { this.sc.scrollLeft = to; this.off = null; return false; } });
    }
  };

  /* ================ the drawer ================ */
  M.Areas ||= {};
  M.Areas.routine = class {
    constructor(W, home) {
      const top = home.heads.routine, h = this.h = home.A - top, m = this.m = home.m, CW = this.CW = home.CW, d = M.drawer('routine', W, top, h); this.el = d.el; this.sc = d.sc; this.W = W;
      this.rows = el('div', 'rows'); this.rows.style.padding = `10px ${m}px 0`; const card = this.cardBox = el('div', 'rel'); card.style.cssText = `margin:16px ${m}px 0;height:${46 + 146}px`; this.glass = el('div', 'rel glasses'); this.glass.style.cssText = `margin:18px ${m}px 0;`; d.box.append(this.rows, card, this.glass); d.box.style.paddingBottom = '20px';
      this.streak = new M.Counter({ cells: ['d', 'd'], w: 22, h: 28, fs: 27, f: 4, r: 6, label: 'Days in a row' }); const t = M.legend('Last 28 days', 'big abs'), t2 = M.legend('in a row', 'abs'); move(t, 0, 13); t2.style.cssText = 'right:0;top:14px'; this.streak.el.style.cssText += `;left:auto;right:${Math.ceil(M.tw('IN A ROW', '600 13px "National Park"', 0.06)) + 8}px;top:2px`; card.append(t, this.streak.el, t2);
      this.gl = {};
    }
    show() {}
    update(r0, now) {
      const type = r0, r = L.routine(), sig = r.steps.map(s => s.key).join(); if (sig !== this.sig) { this.sig = sig; this.build(r); }
      let i = 0; for (const sl of r.slots) { const q = this.slots[sl.id]; q.n.textContent = `${sl.done} of ${sl.due}`; const all = sl.done === sl.due; q.all.latch(all, now); q.all.el.setAttribute('aria-pressed', all);
        for (const s of sl.steps) { const k = q.keys[s.key], set = () => k.set(L.routine().steps.find(x => x.key === s.key) || s, L.routine().next?.key === s.key, now); if (type === 'slotdone' && s.state === 'done' && k.step.state !== 'done') { const n = i++; M.after(40 + n * 95, () => { set(); S.latch(); Kit.buzz(10); M.jolt(0.12); }); } else set(); } }
      this.streak.set(String(r.streak), { now }); this.streak.say(r.streak); this.card(r, now); this.tanks(r, now);
      const all = r.due && r.done === r.due; if (all && !this.full && !now && (type === 'tick' || type === 'slotdone')) M.after(type === 'slotdone' ? 420 : 160, () => S.chime()); this.full = all;
    }
    build(r) {
      this.rows.textContent = ''; this.slots = {}; const CW = this.CW;
      for (const sl of r.slots) {
        const row = el('div', 'rel slot'), nT = sl.steps.filter(s => s.timer).length, n = sl.steps.length, kw = Math.floor(Math.min(112, (CW - 6 - 3 * (n + nT - 1) - nT * 46) / n)), two = (t, f) => t.includes(' ') && M.tw(t, f) > kw - 8, kh = sl.steps.some(s => two(s.name, '600 16.5px "Barlow Condensed"') && two(s.note, '500 13.5px "Barlow Condensed"')) ? 112 : 98; row.style.height = 46 + kh + 8 + 12 + 'px';
        const lg = M.legend(sl.name, 'big abs'); move(lg, 0, 15); const c = M.legend('', 'abs'); c.style.left = Math.ceil(M.tw(sl.name.toUpperCase(), '700 16px "National Park"', 0.06)) + 12 + 'px'; c.style.top = '17px'; const all = new M.Key({ w: 92, h: 44, c: 'pink', html: 'All done', cls: 'allk', r: 6, hook: 'slot-done:' + sl.id, aria: `All done for ${sl.name.toLowerCase()}` });
        all.el.style.cssText += ';position:absolute;right:0;top:0'; tap(all.el, () => { const q = L.routine().slots.find(x => x.id === sl.id); if (q.done < q.due) { S.slide(); L.slotDone(sl.id); } }); row.append(lg, c, all.el);
        const total = 6 + n * kw + nT * 46 + 3 * (n + nT - 1), bed = el('div', 'abs'); move(bed, 0, 50); bed.append(M.put('well', total, kh + 7, { r: 9 }).el); const keys = {}; let x = 3;
        for (const s of sl.steps) { const k = new M.StepKey(s, kw, kh, { fs: 16.5, lamp: 13, note: true }); k.el.style.cssText += `;position:absolute;left:${x}px;top:3px`; keys[s.key] = k; bed.append(k.el); x += kw + 3;
          if (s.timer) { const t = new M.Key({ w: 46, h: kh, c: 'blue', html: `<b>${s.timer / 60}</b>min`, cls: 'tk', r: 6, aria: `Start ${s.timer / 60} minutes for ${s.name}`, hook: 'step-timer:' + s.key }); t.shade.el.remove(); t.el.style.cssText += `;position:absolute;left:${x}px;top:3px`; tap(t.el, () => L.startTimer(s.timer, s.name)); bed.append(t.el); x += 49; } }
        row.append(bed); if (total < CW - 90 && sl.steps.length === 1 && 0) row.append(M.legend(sl.steps[0].note)); this.slots[sl.id] = { row, n: c, all, keys }; this.rows.append(row);
      }
    }
    card(r, now) {
      const marks = r.history.map(d => d.mark[0]).join(''), o = { marks, nums: r.history.map(d => d.date), days: r.history.slice(0, 7).map(d => d.day[0]) }; if (marks === this.marks) return; const punched = this.marks && marks.at(-1) === 'f' && this.marks.at(-1) !== 'f'; this.marks = marks;
      if (!this.cp) { this.cp = M.put('card', this.CW, 144, { pad: 8, ...o }).at(0, 48); this.cardBox.append(this.cp.el); this.cardBox.setAttribute('aria-label', 'The last 28 days'); } else this.cp.size(this.CW, 144, { pad: 8, ...o }); if (punched && !now) { S.latch(1); M.jolt(0.4); }
    }
    tanks(r, now) {
      const list = r.buy, sig = list.map(p => p.id).join(); if (sig !== this.gsig) {
        const old = this.gl; this.gsig = sig; const leave = Object.keys(old).filter(id => !list.some(p => p.id == id)); if (leave.length && !now) { for (const id of leave) { const p = r.stock.find(q => q.id == id); if (p) this.fill(old[id], p); } this.gsig = ''; clearTimeout(this.gt); if (!this.wait) { this.wait = true; M.after(1500, () => { this.wait = false; this.gsig = null; this.gl = {}; this.tanks(L.routine(), true); }); } return; }
        this.glass.textContent = ''; this.gl = {}; const n = Math.max(3, Math.min(4, list.length)), w = Math.floor((this.CW - (n - 1) * 8) / n), H = 128; const t = M.legend(list.length ? 'Running low' : 'Nothing is running low', 'big abs'); move(t, 0, 2); this.glass.append(t); this.glass.style.height = 34 + Math.ceil(list.length / n) * (H + 58) + 'px';
        list.forEach((p, i) => {
          const b = el('div', 'abs'); move(b, (i % n) * (w + 8), 32 + Math.floor(i / n) * (H + 58)); b.style.width = w + 'px'; const T = new M.Tank(40, H); const nm = el('div', 'abs gn'), a = el('b'), c = el('span'); nm.style.cssText = `left:48px;top:8px;width:${w - 48}px`; nm.append(a, c); a.textContent = p.name;
          const k = new M.Key({ w, h: 46, c: 'ivory', html: 'Bought', cls: 'ivory bought', r: 6, hook: 'bought:' + p.id, aria: `${p.name} bought` }); k.el.style.cssText += `;position:absolute;left:0;top:${H + 6}px`; tap(k.el, () => { S.glug(); L.buy(p.id); }); b.append(T.el, nm, k.el); this.glass.append(b); this.gl[p.id] = { T, c }; T.set(p.part, true); });
      }
      for (const p of list) this.fill(this.gl[p.id], p, now);
    }
    fill(q, p, now) { if (!q) return; q.T.set(p.part, now); q.c.textContent = p.left === 1 ? '1 day left' : `${p.left} days left`; q.c.classList.toggle('low', p.low); }
  };

  /* A sight glass: a tube with liquid; the red line is at ten days. */
  M.Tank = class {
    constructor(w, h) {
      this.w = w; this.h = h; this.el = el('div', 'abs'); this.el.style.cssText = `left:0;top:0;width:${w}px;height:${h}px`; const x = 8, y = 13, iw = w - 16, ih = h - 26; this.ih = ih; const win = el('div', 'inner'); win.style.cssText = `left:${x}px;top:${y}px;width:${iw}px;height:${ih}px`; this.liq = el('div', 'liq'); this.liq.style.cssText = `left:-6px;width:${iw + 12}px;height:${ih + 20}px`; win.append(this.liq);
      this.el.append(M.put('tubeback', w, h, { pad: 6 }).el, win, M.put('tube', w, h, { red: 10 / 60 }).el); this.sp = new Spring(0, 34, 7); this.tilt = new Spring(0, 90, 5); this.show(); M.loose(k => { if (!this.el.isConnected) return false; if (!Kit.calm) { this.tilt.v += k * 60 * (Math.random() - 0.5); this.go(); } });
    }
    show() { this.liq.style.transform = `translateY(${(this.ih * (1 - this.sp.x)).toFixed(1)}px) rotate(${this.tilt.x.toFixed(2)}deg)`; }
    set(p, now) { if (now || Kit.calm) { this.sp.set(p); this.show(); return; } if (p !== this.sp.to) { this.sp.to = p; this.tilt.v += 90; this.go(); } }
    go() { this.off ||= frames(dt => { this.sp.step(dt); this.tilt.step(dt); this.show(); if (this.sp.still && this.tilt.still) { this.off = null; return false; } }); }
  };
})();
