/* Machine: the panels that come up over everything. The adding machine, setting a time, one group. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, lerp, Spring, frames } = Kit, S = M.sound, { el, move, tap } = M;
  M.Sheets ||= {};
  const X = '<svg viewBox="0 0 14 14" width="15" height="15" aria-hidden="true"><path d="M1.5 1.5l11 11M12.5 1.5l-11 11" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"/></svg>';
  /** A key at a place. */
  const key = (host, x, y, o, fn) => { const k = new M.Key(o); k.el.style.position = 'absolute'; move(k.el, x, y); if (fn) tap(k.el, fn); host.append(k.el); return k; };
  M.keyAt = key;
  /** The panel itself with its nameplate and close key; h is its height. */
  const base = (s, W, h, name) => {
    const m = s.m = W >= 380 ? 12 : 10; s.W = W; s.h = h; s.CW = W - 2 * m; s.el = el('div', 'sheet'); s.el.style.height = h + 'px'; const face = el('div', 'face enamel'), sc = s.sc = el('div', 'scroll'), b = s.box = el('div', 'box'); b.style.height = h + 'px'; sc.append(b); face.append(sc); s.el.append(face); s.el.setAttribute('role', 'dialog'); s.el.setAttribute('aria-label', name);
    if (name) { s.plate = new M.Plate(name, { ph: 30, x: m, y: 19 }); b.append(s.plate.el); } key(b, W - m - 48, 12, { w: 48, h: 46, c: 'black', html: X, cls: 'x', r: 6, hook: 'close', aria: 'Close' }, () => s.close());
  };

  /* ================ a thumbwheel: turned with a flick, it runs on and stops in a notch ================ */
  const PH = 8, RIDGES = 26;
  M.Thumb = class {
    constructor({ w, h, per = 22, label, turn }) {
      this.w = w; this.h = h; this.per = per; this.turn = turn; this.el = el('button', 'abs thumbw'); this.el.type = 'button'; this.el.setAttribute('aria-label', label); this.el.style.cssText = `width:${w}px;height:${h}px`; this.fw = w - 12; this.fh = h - 8; this.el.append(M.put('frame', w, h, { pad: 10, f: 4, r: 8 }).el);
      const c = this.c = el('canvas', 'bk'); c.width = Math.round((this.fw + 4) * M.dpr); c.height = Math.round(this.fh * M.dpr); c.style.cssText = `left:4px;top:4px;width:${this.fw + 4}px;height:${this.fh}px;border-radius:4px`; this.el.append(c); this.g = c.getContext('2d'); this.v = 0; this.at = 0; this.sp = new Spring(0, 70, 15); this.ph = -1;
      for (let i = 0; i < PH; i++) M.ahead('thumb', this.fw + 4, this.fh, { step: i / PH }); if (!M.lazy) this.show(); M.onLight(() => { if (!this.el.isConnected) return; this.ph = -1; this.show(); });
      let from = 0; Kit.drag(this.el, { slop: 4, down: () => { this.held = true; this.off?.(); this.off = null; from = this.v; this.el._drag = false; }, move: q => { this.el._drag = true; this.v = from - q.dy / per; this.tick(); this.show(); },
        up: q => { this.held = false; if (!this.el._drag) { this.go(Math.round(this.v)); return; } const v = clamp(-q.vy / per, -60, 60); this.sp.set(this.v); this.sp.v = v; this.go(Math.round(this.v + v * 0.26)); } });
      this.el.addEventListener('click', e => { if (this.el._drag) { this.el._drag = false; return; } const r = this.el.getBoundingClientRect(); this.step(e.detail && e.clientY > r.top + r.height / 2 ? -1 : 1); });
      this.el.addEventListener('keydown', e => { const d = { ArrowUp: 1, ArrowRight: 1, ArrowDown: -1, ArrowLeft: -1 }[e.key]; if (d) { e.preventDefault(); this.step(d); } });
    }
    step(d) { if (!this.off) this.sp.set(this.v); this.go(Math.round(this.off ? this.sp.to + d : this.v + d)); }
    tick() { const n = Math.round(this.v); if (n === this.at) return; const d = n - this.at; this.at = n; S.wheel(); Kit.buzz(6); this.turn(d); }
    go(to) { if (Kit.calm) { this.v = to; this.sp.set(to); this.tick(); this.show(); return; } this.sp.x = this.v; this.sp.to = to; this.off ||= frames(dt => { this.sp.step(dt); this.v = this.sp.x; this.tick(); this.show(); if (Math.abs(this.sp.v) < 0.05 && Math.abs(this.sp.x - this.sp.to) < 0.01) { this.v = this.sp.to; this.sp.set(this.v); this.tick(); this.show(); this.off = null; return false; } }); }
    show() { const pitch = this.fh / 2 * 1.04 * Math.PI / RIDGES, u = -this.v * this.per / pitch, i = ((Math.round((u - Math.floor(u)) * PH)) % PH + PH) % PH; if (i === this.ph) return; this.ph = i; this.g.drawImage(M.master('thumb', this.fw + 4, this.fh, { step: i / PH }), 0, 0, this.c.width, this.c.height); }
  };

  /* ================ a slide switch with two ends ================ */
  M.Slide = class {
    constructor({ w, h = 44, names, set }) {
      this.el = el('button', 'abs slide2'); this.el.type = 'button'; this.el.style.cssText = `width:${w}px;height:${h}px`; this.on = 0; const kw = 38, a = 36, tw = this.tw = w - 2 * a; this.run = tw - kw - 4; this.lb = names.map((n, i) => { const s = el('span', 'sl'); s.textContent = n; s.style.cssText = `width:${a}px;${i ? 'right' : 'left'}:0;line-height:${h}px`; return s; });
      this.kn = el('div', 'abs'); this.kn.style.cssText = `left:${a + 2}px;top:7px;width:${kw}px;height:${h - 14}px`; this.kn.append(M.put('keyshade', kw, h - 14, { pad: 8, r: 5, lift: 0.4 }).el, M.put('key', kw, h - 14, { c: 'orange', r: 5, wall: 3, dish: 0.3 }).el);
      this.el.append(M.put('plate', w, h, { pad: 8, r: 6 }).el, M.put('well', tw, h - 12, { r: 6 }).at(a, 6).el, this.kn, ...this.lb); this.sp = new Spring(0, 900, 42); this.cb = set; let from = 0;
      Kit.drag(this.el, { axis: 'x', slop: 5, down: () => { from = this.sp.x; }, move: q => { this.el._drag = true; this.sp.set(clamp(from + q.dx / this.run)); this.show(); }, up: q => { if (this.el._drag) this.pick(this.sp.x > 0.5 ? 1 : 0, true); } }); tap(this.el, () => this.pick(1 - this.on));
    }
    show() { this.kn.style.transform = `translateX(${(this.sp.x * this.run).toFixed(1)}px)`; }
    pick(v, always) { if (v !== this.on) { S.snap(v, 0.6); Kit.buzz(12); } const was = this.on; this.set(v); if (always || v !== was) this.cb(v); }
    set(v, now) { this.on = v; this.lb.forEach((l, i) => l.classList.toggle('y', i === v)); this.sp.to = v; if (now || Kit.calm) { this.sp.set(v); this.show(); return; } this.off ||= frames(dt => { this.sp.step(dt); this.show(); if (this.sp.still) { this.off = null; return false; } }); }
  };

  /* ================ the adding machine ================ */
  M.Sheets.spend = class {
    constructor(W, H) {
      const tall = H >= 760, strip = tall ? 138 : H >= 640 ? 92 : 62, ch = tall ? 58 : 48, qk = tall ? 44 : 0, fixed = 66 + ch + 8 + 12 + (qk ? qk + 12 : 0) + 12 + 16, kk = Math.floor(clamp((H - strip - fixed - 4 * 6) / 6, 44, 66)), h = fixed + 6 * kk + 4 * 6; base(this, W, h, 'Spend');
      const { box, m, CW } = this; this.acc = 0; this.n = ''; let y = 12;
      const x0 = m + this.plate.w + 8, aw = Math.floor((W - m - 48 - 8 - x0 - 8) / 3), names = L.money().accounts; this.accs = names.map((a, i) => key(box, x0 + i * (aw + 4), y, { w: aw, h: 46, c: 'black', html: a.name, cls: 'acc', r: 5, wall: 5, hook: 'account:' + a.id, aria: 'Pay from ' + a.name }, () => { this.acc = a.id; this.pay(); S.latch(0.7); })); this.pay(true); y = 66;
      const dw = Math.floor(ch * 0.68); this.d = new M.Counter({ cells: ['d', 'd', ',', 'd', 'd', 'd'], w: dw, h: ch, fs: Math.round(ch * 0.98), mark: 12, label: 'Amount' }); box.append(move(this.d.el, W - m - this.d.w, y)); const ww = CW - this.d.w - 10; this.win = new M.Window({ w: ww, h: 32, fs: 16 }); this.lg = M.legend('Left per day', 'abs'); move(this.lg, m + 1, y + 6); box.append(this.lg, move(this.win.el, m, y + ch + 8 - 32)); y += ch + 8 + 12;
      const kw = Math.floor((CW - 12) / 3 * 2) / 2, col = i => m + i * (kw + 6), num = (t, i, r, hook, aria, c = 'ivory') => key(box, col(i), y + r * (kk + 6), { w: kw, h: kk, c, html: t, cls: (c === 'ivory' ? 'ivory ' : '') + 'num', r: 8, wall: 6, hook, aria }, () => this.type(t, hook));
      '123456789'.split('').forEach((t, i) => num(t, i % 3, Math.floor(i / 3), 'key:' + t, t)); num('00', 0, 3, 'key:00', 'Double zero'); num('0', 1, 3, 'key:0', '0'); num('<svg viewBox="0 0 30 20" width="30" height="20" aria-hidden="true"><path d="M9 1h19v18H9L1.5 10z" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linejoin="round"/><path d="M14 6l8 8M22 6l-8 8" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/></svg>', 2, 3, 'key:del', 'Delete the last figure', 'black'); y += 4 * (kk + 6) - 6 + 12;
      this.cats = {}; L.CATS.forEach((c, i) => { this.cats[c] = key(box, col(i % 3), y + Math.floor(i / 3) * (kk + 6), { w: kw, h: kk, c: 'green', html: `<span>${c}</span><i><b></b></i>`, cls: 'cat', r: 8, wall: 6, hook: 'cat:' + c }, () => this.save({ category: c })); }); y += 2 * kk + 6 + 12;
      if (qk) { const q = this.q = el('div', 'abs'); move(q, m, y - 1); this.box.append(q); }
      const pw = this.pw = 216; this.top = 12; this.paper = el('div', 'rcpt'); this.paper.style.width = pw + 'px'; this.paper.style.left = (W - pw) / 2 + 'px'; this.sp = new Spring(18, 900, 46);
      this.el.append(M.put('paperslot', pw + 28, 13, { pad: 6 }).at((W - pw - 28) / 2, -5).el); this.draw();
    }
    pay(now) { this.accs.forEach((k, i) => { const on = L.money().accounts[i].id === this.acc; k.latch(on, now); k.light(null); k.el.setAttribute('aria-pressed', on); }); }
    draw() { this.paper.style.transform = `translateY(${(-this.sp.x).toFixed(1)}px)`; }
    type(t, hook) { if (this.done) return; const was = this.n; if (hook === 'key:del') this.n = was.slice(0, -1); else if ((was + t).replace(/^0+/, '').length <= 5) this.n = (was + t).replace(/^0+/, ''); else { this.d.d.drums[0].t = 1; S.release(); return; } if (this.n !== was) this.d.set(this.n, { quick: true, dir: hook === 'key:del' ? -1 : 1 }); this.d.say(this.n || '0'); this.say(); }
    say(t) {
      const mo = L.money(), n = +this.n || 0; if (t) { this.win.set(t); this.lg.textContent = 'Amount'; return; } this.lg.textContent = n ? 'Then left a day' : 'Left per day'; this.win.set(mo.hidden ? 'hidden' : L.fmt.money(Math.max(0, Math.floor((mo.limit - mo.spent - n) / mo.daysLeft)))); if (M.tw(this.lg.textContent.toUpperCase(), '600 13px "National Park"', 0.06) > this.CW - this.d.w - 6) this.lg.textContent = 'A day';
    }
    update() {
      const mo = L.money(); if (!this.paper.isConnected && this.wrap) this.wrap.insertBefore(this.paper, this.el); this.paper.style.top = this.wrap ? this.wrap.clientHeight - this.h + 'px' : 0; if (this.done) return; this.say();
      for (const c of mo.categories) { const k = this.cats[c.name].el, b = k.querySelector('i'); b.style.visibility = c.limit ? '' : 'hidden'; b.firstChild.style.transform = `scaleX(${mo.hidden ? 0 : clamp(c.part)})`; b.classList.toggle('over', c.over); k.setAttribute('aria-label', `Save on ${c.name}${c.over ? ', over its limit' : c.near ? ', near its limit' : ''}`); }
      if (this.q) { this.q.textContent = ''; const qw = Math.floor((this.CW - 12) / 3); mo.quick.slice(0, 3).forEach((q, i) => { const b = el('button', 'abs quick'); b.type = 'button'; b.dataset.do = 'quick:' + i; b.style.cssText = `left:${i * (qw + 6)}px;width:${qw}px`; b.innerHTML = '<span></span><b></b>'; b.firstChild.textContent = q.note || q.category; b.lastChild.textContent = L.fmt.masked(q.amount); tap(b, () => { this.n = String(q.amount); this.d.set(this.n, { spin: 0 }); this.save({ category: q.category, note: q.note }); }); this.q.append(b); }); }
    }
    save({ category, note = '' }) {
      if (this.done) return; const n = +this.n; if (!n) { S.release(); M.jolt(0.4); this.say('Amount first'); this.t?.(); this.t = M.after(1600, () => !this.done && this.say()); return; }
      this.done = true; Kit.buzz(14); const r = L.spend({ amount: n, category, note, account: this.acc }), mo = L.money(), k = r.limit, f = L.fmt.masked, now = L.fmt.time(L.T()).text; this.d.set('', { dir: -1, spin: 1, dur: 0.4 });
      const row = (a, b = '', c = '') => `<div class="ln ${c}"><span></span><b>${b}</b></div>`, lines = [[L.dateOf(L.today()).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' }), now], [note || category, f(n), 'sum'], ['From ' + mo.accounts[this.acc].name, f(mo.accounts[this.acc].balance)], ...(k.limit ? [[k.over ? category + ' over by' : category + ' left', f(Math.abs(k.left)), k.over ? 'bad' : '']] : []), ['Left per day', f(mo.perDay)]];
      this.paper.innerHTML = lines.map(l => row(...l)).join(''); this.paper.querySelectorAll('.ln span').forEach((e, i) => { e.textContent = lines[i][0]; }); this.print(lines.length);
    }
    print(n) {
      if (Kit.calm) { this.close(); return; } this.sp.to = 14; let i = 0, t = 0.03; const full = 26 + n * 21;
      this.job = frames(dt => { this.sp.step(dt); this.draw(); t -= dt; if (t <= 0 && i < n) { i++; t = 0.075; this.sp.to = i === n ? full : 14 + i * 21; S.print(); M.jolt(0.12); } else if (t <= -0.05 && i >= n) { this.fly(); return false; } });
    }
    /* torn off, a moment in the air, then into the slot on the panel */
    fly() {
      const p = this.paper, st = M.stage.getBoundingClientRect(), r = p.getBoundingClientRect(), x0 = r.left - st.left, y0 = r.top - st.top, hh = 34 + p.children.length * 21; S.tear(); p.classList.add('loose'); p.style.height = hh + 'px'; p.style.left = x0 + 'px'; p.style.top = y0 + 'px'; M.stage.append(p);
      const slot = (M.nav.cur === 'money' ? M.areas.money.slot.el : M.home.paper?.lip.el || M.home.total.el), q = slot.getBoundingClientRect(), see = q.width > 0 && q.top < innerHeight - 40 && M.nav.cur !== 'timer', tx = see ? q.left - st.left + q.width / 2 : x0 + this.pw / 2, ty = see ? q.top - st.top + 4 : st.height + 20, k = see ? Math.min(1, (q.width - 30) / this.pw) : 1, cx = x0 + this.pw / 2; let t = 0, tick = 0; this.close(); const e = u => u < 0.5 ? 2 * u * u : 1 - 2 * (1 - u) ** 2;
      frames(dt => {
        t += dt; const a = clamp(t / 0.22), b = e(clamp((t - 0.42) / 0.42)), c = clamp((t - 0.86) / 0.34), s = lerp(1, k, b), lift = -10 * Math.sin(a * Math.PI / 2) * (1 - b), y = lerp(y0 + lift, ty - hh * s, b) + c * (hh * s + 6), x = lerp(cx, tx, b) - this.pw / 2, rot = (Math.sin(t * 7) * 1.6 - 2.5 * a) * (1 - b);
        p.style.transformOrigin = '50% 0'; p.style.transform = `translate(${(x - x0).toFixed(1)}px,${(y - y0).toFixed(1)}px) rotate(${rot.toFixed(2)}deg) scale(${s.toFixed(3)})`; if (c) { p.style.clipPath = `inset(0 -10px ${clamp(c * 100, 0, 100).toFixed(1)}% -10px)`; if ((tick += dt) > 0.05) { tick = 0; S.paper(1.6); } } if (c >= 1) { p.remove(); return false; }
      });
    }
    closing() { if (!this.done) this.paper.style.visibility = 'hidden'; }
  };

  /* ================ setting a time ================ */
  M.Sheets.time = class {
    constructor(W, H, { id, g = 0 } = {}) {
      this.id = id; this.g = g; const al = L.alarms(), a = id ? [...al.groups.flatMap(x => x.alarms), ...al.oneDay].find(x => x.id === id) : null, tall = H >= 760, wh = tall ? 150 : 116, dh = tall ? 92 : 78, gk = tall ? 50 : 46, h = 66 + wh + 12 + 44 + 14 + (id ? 0 : 22 + 2 * gk + 6 + 14 + 46 + 14) + 58 + 14; base(this, W, h, id ? 'Change the time' : 'New alarm');
      const { box, m, CW } = this; this.min = a ? a.min % 1440 : Math.ceil((L.T() % 1440 + 30) / 30) * 30 % 1440; let y = 66; const tw = 54, fw = CW - 2 * (tw + 10), dw = Math.floor((fw - 8 - 14 - 7.5) / 4 * 2) / 2;
      this.c = new M.Counter({ cells: ['d', 'd', ':', 'd', 'd'], w: dw, h: dh, fs: Math.round(dh * 0.98), mark: 14, f: 5, r: 8, label: 'Alarm time' }); box.append(move(this.c.el, (W - this.c.w) / 2, y + (wh - this.c.h) / 2));
      const turn = k => d => { const h0 = Math.floor(this.min / 60), m0 = this.min % 60, pm = h0 >= 12 ? 12 : 0; this.min = k ? h0 * 60 + ((m0 + d) % 60 + 60) % 60 : (((h0 % 12 + d) % 12 + 12) % 12 + pm) * 60 + m0; this.say(d); };
      const hw = new M.Thumb({ w: tw, h: wh, per: 30, label: 'Hours', turn: turn(0) }), mw = new M.Thumb({ w: tw, h: wh, per: 15, label: 'Minutes', turn: turn(1) }); hw.el.dataset.do = 'hours'; mw.el.dataset.do = 'minutes'; box.append(move(hw.el, m, y), move(mw.el, W - m - tw, y)); y += wh + 12;
      this.ap = new M.Slide({ w: 158, names: ['AM', 'PM'], set: v => { this.min = this.min % 720 + v * 720; this.say(0); } }); this.ap.el.dataset.do = 'am-pm'; this.win = new M.Window({ w: CW - 168, h: 36, fs: 18 }); box.append(move(this.ap.el, m, y), move(this.win.el, m + 168, y + 4)); y += 58;
      if (!id) {
        box.append(move(M.legend('Rings', 'abs'), m, y)); y += 22; const list = [{ id: 0, name: 'Once' }, ...al.groups], kw = Math.floor((CW - 18) / 4 * 2) / 2; this.gk = list.map((q, i) => { const k = key(box, m + (i % 4) * (kw + 6), y + Math.floor(i / 4) * (gk + 6), { w: kw, h: gk, c: 'ivory', html: `<span>${q.name}</span>`, cls: 'ivory grp', r: 6, wall: 6, hook: 'into:' + q.id, aria: q.id ? `Add to ${q.name}` : 'Rings once' }, () => { this.g = q.id; S.latch(0.8); this.say(0); }); k.id = q.id; return k; }); y += 2 * gk + 6 + 14;
        const t = this.t = el('input', 'tapein'); t.type = 'text'; t.maxLength = 24; t.placeholder = 'Name, if you like'; t.setAttribute('aria-label', 'Name of the alarm'); t.autocomplete = 'off'; t.enterKeyHint = 'done'; t.style.cssText = `left:${m}px;top:${y}px;width:${CW}px`; t.addEventListener('beforeinput', e => { if (e.data || e.inputType.startsWith('delete')) { e.data ? S.emboss() : S.release(); Kit.buzz(6); } }); t.addEventListener('keydown', e => { if (e.key === 'Enter') t.blur(); }); box.append(t); y += 60;
      }
      const dl = id ? 116 : 0; this.ok = key(box, m + (dl ? dl + 8 : 0), y, { w: CW - (dl ? dl + 8 : 0), h: 58, c: 'orange', html: id ? 'Set' : 'Set alarm', cls: 'go', hook: 'save-alarm' }, () => { if (this.gone0) return; this.gone0 = true; S.latch(); if (id) { if (this.min !== a.min % 1440) L.moveAlarm(id, this.min); } else L.addAlarm({ min: this.min, title: this.t.value, g: this.g }); this.close(); });
      if (dl) key(box, m, y, { w: dl, h: 58, c: 'black', html: 'Delete', cls: 'go del', hook: 'delete-alarm' }, () => { L.deleteAlarm(id); this.close(); }); if (a) { const tp = M.tape(a.title, W - m - 48 - 16 - m - this.plate.w - 8); move(tp, m + this.plate.w + 8, 0); tp.style.position = 'absolute'; tp.style.height = '46px'; tp.style.top = '11px'; tp.style.justifyContent = 'center'; box.append(tp); }
      this.say(0, true);
    }
    say(d, now) {
      const t = L.fmt.time(this.min); this.c.set(t.h.replace(':', '').padStart(4, ' '), now ? { now } : { dir: d < 0 ? -1 : 1, quick: true }); this.c.say(t.text); this.ap.set(this.min >= 720 ? 1 : 0, now); const gs = L.alarms().groups, g = this.id ? gs.find(x => x.alarms.some(a => a.id === this.id)) : gs.find(x => x.id === this.g), at = L.today() * 1440 + this.min; this.win.set(!g ? L.fmt.until(at > L.T() ? at : at + 1440) : g.daysText);
      this.gk?.forEach(k => { const on = k.id === this.g; k.latch(on, now); k.light(on ? '#ff9d3c' : null); k.el.setAttribute('aria-pressed', on); });
    }
    closing() { this.t?.blur(); }
  };

  /* ================ one group with its alarms ================ */
  M.Sheets.group = class {
    constructor(W, H, { id = 1 } = {}) {
      this.id = id; this.H = H; const g = L.alarms().groups.find(x => x.id === id), rows = g.alarms.length, full = 66 + 82 + rows * 64 + 14 + 58 + 14, h = Math.min(full, H - 56); base(this, W, h, ''); const { box, m, CW } = this; this.box.style.height = full + 'px';
      const tp = M.tape(g.name, CW - 60, 20); tp.style.cssText = `position:absolute;left:${m}px;top:20px`; box.append(tp);
      const sw = this.sw = new M.Switch({ w: 56, h: 74, s: 0.92, on: g.on }), lamp = this.lamp = new M.Lamp('orange', 18), b = this.b = el('button', 'abs'); b.type = 'button'; b.dataset.do = 'group:' + id; b.style.cssText = `left:${m}px;top:62px;width:96px;height:76px`; move(lamp.el, 6, 28); move(sw.el, 34, 0); b.append(lamp.el, sw.el); sw.attach(b, () => L.toggleGroup(id)); box.append(b);
      const p = el('div', 'pap abs gdays'); p.style.cssText = `left:${m + 108}px;top:74px;width:${CW - 108}px`; p.innerHTML = `<div class="days">${L.DAYS.map((d, i) => `<i class="${g.days.includes(i) ? 'y' : ''}">${d}</i>`).join('')}</div>`; box.append(p);
      this.list = el('div', 'abs'); move(this.list, m, 148); this.list.style.width = CW + 'px'; box.append(this.list); this.add = key(box, m, full - 72, { w: CW, h: 58, c: 'orange', html: 'Add an alarm', cls: 'go', hook: 'add-to-group' }, () => M.sheet('time', { g: id })); this.build(g);
    }
    build(g) {
      this.sig = g.alarms.map(a => a.id).join(); this.list.textContent = ''; this.rows = {}; const CW = this.CW, full = 148 + g.alarms.length * 64 + 14 + 58 + 14; this.box.style.height = full + 'px'; this.add.el.style.top = full - 72 + 'px'; const h = Math.min(full, this.H - 56); this.h = h; this.el.style.height = h + 'px';
      g.alarms.forEach((a, i) => {
        const r = el('div', 'abs arow'); r.style.cssText = `left:0;top:${i * 64}px;width:${CW}px;height:64px`; const s = el('div', 'seam h'); s.style.top = 0; const b = el('button', 'abs'); b.type = 'button'; b.dataset.do = 'alarm:' + a.id; b.style.cssText = `left:0;top:2px;width:96px;height:62px`; const lamp = new M.Lamp('orange', 14), sw = new M.Switch({ w: 50, h: 60, s: 0.68, on: a.on }); move(lamp.el, 8, 24); move(sw.el, 37, 1); b.append(lamp.el, sw.el); sw.attach(b, () => L.toggleAlarm(a.id));
        const k = key(r, CW - 118, 8, { w: 118, h: 50, c: 'ivory', html: '', cls: 'ivory tm', r: 6, hook: 'change:' + a.id }, () => M.sheet('time', { id: a.id })), n = el('span', 'abs an'); n.style.cssText = `left:108px;width:${CW - 118 - 118}px;top:2px;height:62px`; n.append(el('b')); n.firstChild.textContent = a.title; r.append(s, b, n); this.list.append(r); this.rows[a.id] = { b, sw, lamp, k, n };
      });
    }
    update(type, now) {
      const g = L.alarms().groups.find(x => x.id === this.id); if (!g) return; if (g.alarms.map(a => a.id).join() !== this.sig) this.build(g); this.sw.set(g.on, now); this.lamp.set(g.on, now); this.b.setAttribute('aria-pressed', g.on); this.b.setAttribute('aria-label', `${g.name}, ${g.on ? 'on' : 'off'}`);
      for (const a of g.alarms) { const q = this.rows[a.id]; q.sw.set(a.on, now); q.lamp.set(a.on && g.on, now); q.b.setAttribute('aria-pressed', a.on); q.b.setAttribute('aria-label', `${a.title}, ${a.on ? 'on' : 'off'}`); q.k.label.textContent = a.time.text; q.k.el.setAttribute('aria-label', `${a.title} at ${a.time.text}. Change the time`); q.n.classList.toggle('dim', !a.on); }
    }
  };
})();
