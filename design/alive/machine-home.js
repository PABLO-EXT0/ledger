/* Machine: the start panel. All sizes come from the room there is: t runs from 0 (tight, about 600 px) to 1 (780 px and more). */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, lerp } = Kit, S = M.sound, { el, move, tap } = M, FIG = M.FIGURES;
  const cut = (t, n) => { t = t.toUpperCase(); return t.length <= n ? t : t.slice(0, n - 1).trimEnd() + '.'; };
  M.cut = cut;
  M.amount = (n, len) => { const s = L.money().hidden ? '' : L.fmt.money(n).replace('−', '-').replace(/,/g, ''); return s.length > len ? '-'.repeat(len) : s; };

  M.Home = class {
    constructor(W, H) {
      this.W = W; this.H = H; const BH = this.bar = H >= 760 ? 64 : 56, A = H - BH, t = this.t = clamp((A - 600) / 176), tt = clamp((A - 600) / 176, 0, 1.35), low = clamp((600 - A) / 56), R = (a, b, c = a) => Math.round(low ? lerp(a, c, low) : lerp(a, b, t)), RR = (a, b, c = a) => Math.round(low ? lerp(a, c, low) : lerp(a, b, tt)); // low: the compact panel for very short screens
      const m = this.m = W >= 380 ? 12 : 10, CW = W - 2 * m; this.CW = CW;
      this.el = el('div', 'panel home'); this.el.style.cssText = `position:absolute;left:0;top:0;width:${W}px;height:${A}px`; const sc = this.sc = el('div', 'scroll enamel'), box = this.box = el('div'); sc.append(box); this.el.append(sc); box.style.cssText = 'position:relative;contain:paint';
      const sec = (x, y, w, h, name) => { const s = el('section', 'sec ' + name); s.style.cssText = `position:absolute;left:${x}px;top:${y}px;width:${w}px;height:${h}px`; s.setAttribute('aria-label', name); box.append(s); return s; };

      /* ---- alarms ---- */
      const ph = R(25, 28, 24), ch = R(68, 92, 58), nh = R(22, 30, 20), sh = R(72, 88, 67), a = { pad: R(8, 12, 7), g1: R(5, 8, 4), g2: R(5, 8, 4), g3: R(5, 9, 4), end: R(4, 7, 3) }, bh = ch + 12;
      const y1 = a.pad + ph + a.g1, y2 = y1 + bh + a.g2, y3 = y2 + nh + 10 + a.g3, HA = y3 + sh + a.end; const A1 = this.alarm = sec(0, 0, W, HA, 'alarms');
      const p1 = new M.Plate('Alarms', { ph, hook: 'open:alarms', x: m, y: a.pad, aria: 'Open alarms' }); A1.append(p1.el);
      const lw = 58, bw = CW - lw - 10, inner = bw - 12, g = 2.5, cd = 12, ap = Math.round(inner * 0.145), dw = Math.floor((inner - cd - ap - 5 * g) / 4 * 2) / 2;
      this.clock = new M.Flaps({ cells: [{ w: dw, set: FIG }, { w: dw, set: FIG }, { w: cd, dots: 1 }, { w: dw, set: FIG }, { w: dw, set: FIG }, { w: ap, low: 1, set: [' ', 'AM', 'PM'], fs: Math.round(ap * 0.76) }], h: ch, gap: g, fs: Math.round(ch * 1.06), split: 2, notch: 4 });
      A1.append(M.put('frame', bw, bh, { pad: 14, f: 6, r: 9 }).at(m, y1).el, move(this.clock.el, m + (bw - this.clock.w) / 2, y1 + 6));
      const nw = Math.floor((CW - 10 - 15 * 1.6) / 16 * 2) / 2; this.names = new M.Flaps({ cells: Array.from({ length: 16 }, () => ({ w: nw })), h: nh, gap: 1.6, fs: Math.round(nh * 0.94), split: 1, notch: 1.5 });
      A1.append(M.put('frame', CW, nh + 10, { pad: 12, f: 5, r: 7 }).at(m, y2).el, move(this.names.el, m + (CW - this.names.w) / 2, y2 + 5));
      this.until = new M.Window({ w: 116, h: ph, fs: 17 }); A1.append(move(this.until.el, W - m - 116, a.pad));
      const ls = clamp(bh / 106, 0.76, 1), ly = Math.round(4 + 42 * ls); this.lever = new M.Lever({ w: lw, h: bh, s: ls, y: ly, sh: 46 * ls }); const lb = this.skip = el('button', 'abs'); lb.type = 'button'; lb.dataset.do = 'skip'; lb.style.cssText = `left:${W - m - lw}px;top:${y1}px;width:${lw}px;height:${bh}px`;
      const sk = el('span', 'abs lvl', 'Skip'); sk.style.cssText = `left:0;width:${lw}px;text-align:center;bottom:5px`; lb.append(this.lever.el, sk); this.lever.el.after(sk); this.lever.el.insertBefore(sk, this.lever.c.el); A1.append(lb);
      this.lever.attach(lb, () => { const n = L.alarms().next; if (n) L.skip(n.key); });
      this.bank = el('div', 'abs'); this.bank.style.cssText = `left:${m}px;top:${y3}px;width:${CW}px;height:${sh}px`; A1.append(this.bank); this.sh = sh;

      /* ---- routine ---- */
      const rp = { pad: R(7, 10, 5), h: R(27, 32, 26), g: R(7, 10, 6), k: R(53, 70, 50), end: R(8, 12, 7) }, HR = rp.pad + rp.h + rp.g + rp.k + rp.end, A2 = this.routine = sec(0, HA, W, HR, 'routine');
      const p2 = new M.Plate('Routine', { ph: rp.h - 2, hook: 'open:routine', x: m, y: rp.pad + 1, aria: 'Open routine' }); A2.append(p2.el);
      this.count = el('div', 'abs'); A2.append(this.count); this.rp = rp; this.nextWin = null; this.winX = m + p2.w + 8;
      const ry = rp.pad + rp.h + rp.g; this.bed = el('div', 'bed'); this.bed.style.cssText = `position:absolute;left:0;top:${ry - 4}px;width:${W}px;height:${rp.k + 10}px`; A2.append(this.bed);

      /* ---- money and timer, side by side on one grid ---- */
      const b = { pad: R(6, 10, 5), h: R(25, 28, 24), g1: R(5, 7, 4), d: R(30, 38, 28), g2: R(6, 9, 5), g3: R(5, 9, 5), k: RR(49, 60, 47), end: R(6, 10, 6) }, fixed = b.pad + b.h + b.g1 + b.d + 8 + b.g2 + b.g3 + b.k + b.end, cw = Math.floor((CW - 17) / 2), room = A - HA - HR - fixed, ins = Math.round(clamp(room, low ? 101 : 121, cw)), slack = Math.max(0, room - ins);
      const HB = fixed + ins + slack, top = HA + HR, e = slack / 4; box.style.height = top + HB + 'px'; const x2 = W - m - cw;
      const A3 = this.money = sec(0, top, W / 2, HB, 'money'), A4 = this.timer = sec(W / 2, top, W / 2, HB, 'timer'), ox = W / 2;
      let y = b.pad + e * 0.6; const yh = this.yh = y; y += b.h + b.g1 + e * 0.4; const yd = y; y += b.d + 8 + b.g2 + e; const yi = y; y += ins + b.g3 + e; const yk = y;
      const p3 = new M.Plate('Money', { ph: b.h, hook: 'open:money', x: m, y: yh, aria: 'Open money' }), p4 = new M.Plate('Timer', { ph: b.h, hook: 'open:timer', x: x2 - ox, y: yh, aria: 'Open timer' });
      this.plates = { alarms: p1, routine: p2, money: p3, timer: p4 }; for (const k in this.plates) tap(this.plates[k].el, () => M.toggle(k));
      this.day = new M.Window({ w: cw - p3.w - 8, h: b.h, fs: 16, shutter: true }); A3.append(p3.el, move(this.day.el, m + p3.w + 8, yh)); this.nameW = cw - p4.w - 8; this.name = el('div', 'abs tname'); this.name.style.cssText = `left:${x2 - ox + p4.w + 8}px;top:${yh}px;width:${this.nameW}px;height:${b.h}px`; A4.append(p4.el, this.name);
      const dws = Math.floor((cw - 8 - 6 - 5 * 1.5) / 5 * 2) / 2; this.total = new M.Counter({ cells: ['d', 'd', ',', 'd', 'd', 'd'], w: dws, h: b.d, fs: Math.round(b.d * 0.96), mark: cw - 8 - dws * 5 - 7.5, shutter: true, label: 'Total' }); A3.append(move(this.total.el, m, yd));
      this.yd = yd; this.tx = x2 - ox; this.cw = cw; this.dh = b.d; this.left = null; this.leftBox = el('div', 'abs'); A4.append(this.leftBox); move(this.leftBox, x2 - ox, yd);
      const slot = R(33, 42, 0), mh = ins - slot; const mo = L.money(); this.meter = new M.Meter({ w: cw, h: mh, ...M.scale(mo.limit), fs: mh < 100 ? 14 : 15, skirt: Math.round(mh * 0.12), head: mh < 100 ? 21 : 25, span: mh < 100 ? 0.70 : 0.80, words: ['EGP', '× 1000'], mark: '', shutter: true }); A3.append(move(this.meter.el, m, yi));
      if (slot > 20) { this.paper = new M.Slip(cw, slot); A3.append(move(this.paper.el, m, yi + mh)); }
      this.spend = new M.Key({ w: cw, h: b.k, c: 'green', html: 'Spend', cls: 'go', hook: 'spend', aria: 'Add an expense' }); A3.append(move(this.spend.el, m, yk)); this.spend.el.style.position = 'absolute'; tap(this.spend.el, () => M.open('spend'));
      const ds = Math.min(cw, ins), fs = ds > 160 ? 15 : 14, big = ds > 150, Rn = ds / 2 - Math.max(4, ds * 0.026) - 3.5 - 8.5 - fs * 0.6; this.dial = new M.Dial({ size: ds, fs, k: Math.min(1, (Rn - fs * 0.45 - 2) / (0.605 * ds / 2)), step: big || ds > 116 ? 5 : 15 }); A4.append(move(this.dial.el, x2 - ox + (cw - ds) / 2, yi));
      this.dial.attach(this.dial.el, { wind: n => { this.setting = n; this.clockText(n * 60, true); this.tag(n ? 'Set' : 'Off'); }, set: n => { this.setting = null; L.startTimer(n * 60); M.ticking = performance.now() + 7000; }, back: () => { this.setting = null; this.update('timer'); } });
      const kw = Math.round((cw - 8) * 0.58); this.hold = new M.Key({ w: kw, h: b.k, c: 'blue', html: 'Hold', cls: 'go', hook: 'timer-toggle', aria: 'Pause or resume the timer' }); this.plus = new M.Key({ w: cw - 8 - kw, h: b.k, c: 'ivory', html: '+1', cls: 'ivory go', hook: 'timer-add', aria: 'One minute more' });
      for (const [k, x] of [[this.hold, x2 - ox], [this.plus, x2 - ox + kw + 8]]) { A4.append(move(k.el, x, yk)); k.el.style.position = 'absolute'; }
      tap(this.hold.el, () => { const q = L.timers().main; if (q) L.toggleTimer(q.id); else this.dial.kick(26); }); tap(this.plus.el, () => { const q = L.timers().main; if (q) L.addMinute(q.id); else L.startTimer(60); });
      const seam = (host, css) => { const d = el('div', 'seam ' + css[0]); d.style.cssText = css[1]; host.append(d); }; seam(A2, ['h', 'top:-1px']); seam(A3, ['h', 'top:-1px']); seam(A4, ['h', 'top:-1px']); seam(A4, ['v', `left:-1px;top:1px;height:${HB}px`]);
      this.yR = HA; this.yM = top; this.A = A; this.w2 = W / 2; // where the sections start, and where each head ends when its drawer is out
      this.heads = { alarms: y3 - 1, routine: rp.pad + rp.h + 7, money: Math.round(yi - 3), timer: Math.round(yi - 3) }; this.covered = { alarms: [this.bank, A2, A3, A4], routine: [A1, this.bed, A3, A4], money: [A1, A2, A4, this.meter.el, this.paper?.el, this.spend.el], timer: [A1, A2, A3, this.dial.el, this.hold.el, this.plus.el] };
    }

    /** Shifts the sections for the drawers that are out: a, r, m, t are 0 to 1. */
    place(a, r, m, t) {
      const k = Math.min(1, a + r + m + t), y = -(r * this.yR + (m + t) * this.yM) + this.sc.scrollTop * k, T = (e, x) => { e.style.transform = `translate(${x.toFixed(1)}px, ${y.toFixed(1)}px)`; };
      T(this.alarm, 0); T(this.routine, 0); T(this.money, -t * this.w2 * 1.04); T(this.timer, m * this.w2 * 1.04); this.sc.style.overflowY = k > 0.01 ? 'hidden' : 'auto';
    }
    hide(id) { for (const e of new Set(Object.values(this.covered).flat())) if (e) e.style.visibility = id && this.covered[id].includes(e) ? 'hidden' : ''; for (const k of ['alarms', 'routine', 'money', 'timer']) this.plates[k].el.classList.toggle('open', id === k); }

    /* ---- showing what is ---- */
    update(type, now = false) {
      const al = L.alarms(), n = al.next, r = L.routine(), mo = L.money();
      this.clock.set(n ? [...n.time.h.replace(':', '').padStart(4, ' '), n.time.ap] : [' ', ' ', ' ', ' ', ' '], now); this.names.set([...cut(n ? n.title : 'No alarm set', 16).padEnd(16)], now); this.until.set(n ? n.until : 'none');
      this.skip.setAttribute('aria-label', n ? `Skip ${n.title} ${n.time.text}` : 'Nothing to skip');
      this.groups(al, now); this.steps(r, now); this.cash(mo, type, now); this.watch(now);
    }
    groups(al, now) {
      const list = al.groups.filter(g => g.runsToday), key = list.map(g => g.id).join(); if (key !== this.gkey) {
        this.gkey = key; this.bank.textContent = ''; this.sws = {}; const n = Math.max(1, list.length), w = this.CW / n, s = clamp(this.sh / 98, 0.74, 0.95) * (n > 4 ? 0.9 : 1), sw = Math.round(48 * s), th = 20;
        list.forEach((g, i) => {
          const b = el('button', 'abs gsw'); b.type = 'button'; b.dataset.do = `group:${g.id}`; b.style.cssText = `left:${i * w}px;top:0;width:${w}px;height:${this.sh}px`; const tp = M.tape(g.name, w - 3), two = tp.children.length > 1, hh = this.sh - th + 2;
          const S1 = new M.Switch({ w: sw, h: hh, s: two ? s * 0.8 : s, on: g.on }), lamp = new M.Lamp('orange', Math.round(17 * Math.max(0.9, s))); const cx = w / 2 + 11; move(S1.el, cx - sw / 2, two ? -7 : 0); move(lamp.el, cx - 19 * s - 9 - lamp.d, hh / 2 - lamp.d / 2 - (two ? 7 : 0)); tp.style.cssText = `position:absolute;left:0;right:0;bottom:0`;
          b.append(lamp.el, S1.el, tp); S1.attach(b, () => L.toggleGroup(g.id)); lamp.set(g.on, true); this.bank.append(b); this.sws[g.id] = { b, sw: S1, lamp };
        });
        if (!list.length) this.bank.innerHTML = '<span class="leg none">No group rings today</span>';
      }
      for (const g of list) { const q = this.sws[g.id]; q.sw.set(g.on, now); q.lamp.set(g.on, now); q.b.setAttribute('aria-pressed', g.on); q.b.setAttribute('aria-label', `${g.name}, ${g.on ? 'on' : 'off'}`); }
    }
    steps(r, now) {
      const rp = this.rp, wide = r.due > 9; if (this.wide !== wide || !this.nextWin) {
        this.wide = wide; this.count.textContent = ''; const o = { w: 21, h: rp.h - 6, fs: Math.round((rp.h - 6) * 0.98), f: 3, r: 5 }, cells = wide ? ['d', 'd'] : ['d']; this.cDone = new M.Counter({ cells, ...o, label: 'Done' }); this.cDue = new M.Counter({ cells, ...o, label: 'of' });
        const of = el('span', 'abs leg', 'of'); this.count.append(this.cDone.el, of, move(this.cDue.el, this.cDone.w + 25, 0)); of.style.cssText = `left:${this.cDone.w}px;width:25px;text-align:center;top:${rp.h / 2 - 6}px`;
        const w = this.cDone.w * 2 + 25; move(this.count, this.W - this.m - w, rp.pad); this.nextWin?.el.remove(); this.nextWin = new M.Window({ w: this.W - this.m - w - 9 - this.winX, h: rp.h, fs: 18 }); this.routine.append(move(this.nextWin.el, this.winX, rp.pad));
      }
      this.cDone.set(r.done, { now }); this.cDue.set(r.due, { now }); this.cDone.say(r.done); this.cDue.say(r.due); this.nextWin.set(r.next ? r.next.name : r.due ? 'All done' : 'Nothing today');
      if (!this.keys) this.keys = new M.KeyBed(this.bed, { w: this.W, h: rp.k, m: this.m }); this.keys.update(r, now);
    }
    cash(mo, type, now) {
      this.total.set(M.amount(mo.total, 5), { now, dir: type === 'income' || type === 'undo' ? 1 : -1, spin: type === 'spend' || type === 'due' ? 1 : 0 }); this.total.say(mo.hidden ? 'hidden' : L.fmt.money(mo.total)); this.day.set(mo.hidden ? '' : `${L.fmt.money(mo.perDay)} a day`);
      for (const s of [this.total.sh, this.day.sh, this.meter.shut]) s.set(mo.hidden, now); this.meter.set(mo.spent, now); this.meter.markAt(mo.limit * mo.monthPart / this.meter.max); if (this.meter.mark) this.meter.mark.firstChild.textContent = new Date(L.dateOf(L.today())).getDate();
      this.paper?.set(mo);
    }
    watch(now) {
      const q = L.timers().main; if (this.setting != null) return; const id = q?.id; this.dial.run(q ? q.left / 60 : 0, now); this.clockText(q ? q.left : 0, now, id !== this.tid || !this.ticked); this.tid = id; this.ticked = true;
      this.hold.latch(!!q?.paused, now); this.hold.light(q?.paused ? '#7fb8ff' : null); this.hold.el.setAttribute('aria-pressed', !!q?.paused); this.hold.el.setAttribute('aria-label', q ? (q.paused ? 'Resume the timer' : 'Pause the timer') : 'No timer'); this.tag(q ? q.name : 'No timer', !q);
    }
    tag(text, plain) { if (this.tagged === text) return; this.tagged = text; this.name.textContent = ''; if (plain) { const s = el('span', 'leg'); s.textContent = text; this.name.append(s); } else this.name.append(M.tape(text, this.nameW)); }
    clockText(sec, now, jump) {
      const s = Math.max(0, Math.ceil(sec)), mm = Math.floor(s / 60), long = mm > 99; if (!this.left || this.long !== long) {
        this.long = long; this.leftBox.textContent = ''; const n = long ? 5 : 4, mark = 11, w = Math.floor((this.cw - 8 - mark - n * 1.5) / n * 2) / 2; this.left = new M.Counter({ cells: long ? ['d', 'd', 'd', ':', 'd', 'd'] : ['d', 'd', ':', 'd', 'd'], w, h: this.dh, fs: Math.round(this.dh * 0.96), mark: this.cw - 8 - n * (w + 1.5), label: 'Time left' }); this.leftBox.append(this.left.el); now = true;
      }
      const text = String(mm).padStart(2, ' ') + String(s % 60).padStart(2, '0'); this.left.set(text, now === true && !jump ? { now: false, dir: 1, quick: true } : jump ? { now, dir: 1, dur: 0.45 } : { dir: -1, quick: true }); this.left.say(L.fmt.clock(s));
    }
    second() { const q = L.timers().main; if (this.setting == null) { if (q) { this.dial.run(q.left / 60); this.clockText(q.left); if (!q.paused && performance.now() < (M.ticking || 0)) S.tock(); } } }
  };

  /** A round scale for the month: the limit and a fifth more. */
  M.scale = limit => { const step = limit > 20000 ? 5000 : limit > 9000 ? 2000 : limit > 3500 ? 1000 : limit > 1500 ? 500 : 200, max = Math.ceil((limit * 1.2) / step) * step; return { limit, max, major: step * 2, minor: step / 2, unit: limit > 1500 ? 1000 : 0 }; };
})();
