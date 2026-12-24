/* Machine: the mechanisms. Each one is a small class with set() and its own movement in Kit.frames. */
(() => {
  'use strict';
  const M = window.M, { clamp, lerp, Spring, frames } = Kit, S = () => M.sound, TAU = Math.PI * 2;
  const el = M.el = (tag, cls = '', html = '') => { const e = document.createElement(tag); if (cls) e.className = cls; if (html) e.innerHTML = html; return e; };
  const rnd = (a, b) => a + (b - a) * Math.random();

  /* ================ split flaps: a row of cells on one canvas ================ */
  const LETTERS = ' ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789\'-.&', FIGURES = ' 0123456789';
  const order = (from, to, set) => { // the letters in between, six at most
    if (from === to) return [];
    const a = set.indexOf(from), b = set.indexOf(to); if (b < 0) return [to];
    let n = a < 0 ? 6 : (b - a + set.length) % set.length; n = Math.min(6, n);
    return Array.from({ length: n }, (_, i) => set[(b - n + 1 + i + set.length) % set.length]);
  };
  M.Flaps = class {
    /** cells: a list of { w, ch?, set?, fs? }; a cell without a set stands still. h: height, gap: between cells. */
    constructor({ cells, h, gap = 2, fs, split = 1.5, notch = 3, quiet = false }) {
      this.o = { h, gap, fs, split, notch, quiet }; this.cells = []; this.el = el('canvas', 'bk flaps'); this.el.setAttribute('aria-hidden', 'true'); this.g = this.el.getContext('2d');
      let x = 0; for (const c of cells) { this.cells.push({ x, w: c.w, low: c.low, dots: c.dots, fs: c.fs || fs, set: c.set || LETTERS, now: ' ', next: ' ', q: [], a: 0, t: 0, dur: 0.05, lag: 0, on: false, last: false, bounce: 0 }); x += c.w + gap; }
      this.w = x - gap; this.h = h; this.fit(); M.onLight(() => this.el.isConnected && this.draw());
    }
    fit() { const s = M.dpr; this.el.width = Math.round(this.w * s); this.el.height = Math.round(this.h * s); this.el.style.width = this.w + 'px'; this.el.style.height = this.h + 'px'; this.draw(); }
    pic(c, ch) { return M.master('glyph', c.w, this.h, { ch, fs: c.fs, gap: this.o.split, notch: this.o.notch, low: c.low }); }
    /** Shows a text, one entry for each cell. now: without movement. */
    set(list, now = false) {
      let k = 0;
      this.cells.filter(c => !c.dots).forEach((c, i) => {
        const to = list[i] ?? ' '; if ((c.q.at(-1) ?? (c.on ? c.next : c.now)) === to) return;
        if (now || Kit.calm) { c.now = c.next = to; c.q = []; c.on = false; c.bounce = 0; return; }
        c.q = order(c.on ? c.next : c.now, to, c.set); c.lag = c.on ? 0 : rnd(0, 0.09) + k * 0.007; c.pace = rnd(0.046, 0.060); k++;
      });
      if (now || Kit.calm) this.draw(); else this.go();
    }
    go() { if (this.off) return; this.off = frames(dt => this.step(dt)); }
    step(dt) {
      let busy = false;
      for (const c of this.cells) {
        if (!c.on && !c.q.length && !c.bounce) continue;
        busy = true;
        if (c.lag > 0) { c.lag -= dt; continue; }
        if (!c.on && c.q.length) { c.next = c.q.shift(); c.on = true; c.last = !c.q.length; c.t = 0; c.bounce = 0; c.dur = c.last ? c.pace * 1.75 : c.pace; }
        if (c.on) {
          c.t += dt / c.dur; const u = Math.min(1, c.t); c.a = 180 * (c.last ? u ** 2.3 : u ** 1.35);
          if (u >= 1) { c.now = c.next; c.on = false; c.a = 0; if (c.last) { c.bounce = 1; c.bt = 0; } if (!this.o.quiet) S()?.flap(c.w / 50, c.last); }
        } else if (c.bounce) { c.bt += dt / 0.085; c.bounce = c.bt >= 1 ? 0 : 1; }
      }
      this.draw();
      if (!busy) { this.off = null; return false; }
    }
    draw() {
      const g = this.g, s = M.dpr, { split } = this.o, h = this.h, m = h / 2; if (!g) return;
      const H = Math.round(h * s), hs = Math.round(m * s); g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, this.el.width, H);
      const leaves = [];
      for (const c of this.cells) {
        const W = Math.round(c.w * s), X = Math.round(c.x * s);
        if (c.dots) { const r2 = W * 0.21; g.fillStyle = M.printed(); for (const y of [0.34, 0.66]) { g.beginPath(); g.arc(X + W / 2, H * y, r2, 0, TAU); g.fill(); } continue; }
        const now = this.pic(c, c.now), up = p => g.drawImage(p, 0, 0, p.width, hs, X, 0, W, hs), low = p => g.drawImage(p, 0, hs, p.width, H - hs, X, hs, W, H - hs);
        const dark = (y, hh, a) => { if (a > 0.01) { g.fillStyle = `rgba(4,5,4,${a})`; g.fillRect(X, y, W, hh); } };
        if (c.on) {
          const next = this.pic(c, c.next), a = c.a; up(next); low(now);
          if (a < 90) { dark(0, hs, 0.55 * (1 - a / 90)); dark(hs, H - hs, 0.3 * (a / 90)); leaves.push([now, a, true, X, W]); } else { dark(hs, H - hs, 0.5 * (1 - (a - 90) / 90)); leaves.push([next, a, false, X, W]); }
        } else if (c.bounce) { up(now); low(now); dark(hs, H - hs, 0.9); leaves.push([now, 180 - Math.sin(c.bt * Math.PI) * 11 * (1 - c.bt * 0.4), false, X, W]); } else { up(now); low(now); }
      }
      // a flap at angle a: in front of the viewer it grows wider and darker, or catches the light from above
      for (const [p, a, top, X, W] of leaves) {
        const cs = Math.abs(Math.cos(a * Math.PI / 180)), sn = Math.sin(a * Math.PI / 180), len = hs * cs, n = 7; g.setTransform(1, 0, 0, 1, X, 0);
        for (let i = 0; i < n; i++) { // strips from the axle outwards, wider as they come closer
          const u0 = i / n, u1 = (i + 1) / n, ww = W * (1 + 0.17 * sn * (u0 + u1) / 2); g.drawImage(p, 0, top ? hs * (1 - u1) : hs + hs * u0, p.width, hs / n, (W - ww) / 2, top ? hs - len * u1 : hs + len * u0, ww, len / n + 0.6);
        }
        const f = W * 0.085 * sn, y = top ? hs - len : hs + len; g.beginPath(); g.moveTo(0, hs); g.lineTo(W, hs); g.lineTo(W + f, y); g.lineTo(-f, y); g.closePath();
        g.fillStyle = top ? `rgba(3,4,3,${0.80 * sn})` : `rgba(255,246,226,${0.30 * sn * Math.min(1, M.L.flat + 0.12)})`; g.fill();
      }
    }
  };
  M.LETTERS = LETTERS; M.FIGURES = FIGURES;

  /* ================ lamps ================ */
  const hot = new Set(); let dip = 0, lampJob = null, lampT = 0;
  const lampStep = dt => {
    lampT += dt; dip = dip > 0.004 ? dip * Math.exp(-dt / 0.07) : 0;
    for (const l of hot) {
      if (l.blinking) l.to = (lampT + l.phase) % 1.24 < 0.70 ? 1 : 0;
      l.level += (l.to - l.level) * (1 - Math.exp(-dt / (l.to > l.level ? 0.026 : 0.095))); if (Math.abs(l.to - l.level) < 0.004) l.level = l.to;
      l.show(); if (l.level === l.to && !l.blinking && !dip) hot.delete(l);
    }
    if (!hot.size) { lampJob = null; return false; }
  };
  const lampGo = l => { hot.add(l); lampJob ||= frames(lampStep); };
  const allLamps = new Set();
  /** The mains drop for a moment when something heavy closes. */
  M.dip = k => { dip = Math.max(dip, k); for (const l of allLamps) if (l.level > 0 && l.el.isConnected) lampGo(l); };
  M.Lamp = class {
    constructor(c, d, { halo = 3.7, k = 1 } = {}) {
      this.el = el('i', 'lamp'); this.el.style.cssText = `width:${d}px;height:${d}px`; const H = Math.round(d * halo); this.d = d; this.level = this.to = 0; this.phase = Math.random();
      this.halo = M.put('halo', H, H, { c, k }).at((d - H) / 2, (d - H) / 2); this.lit = M.put('jewel', d, d, { pad: 6, c, on: 1 });
      this.el.append(this.halo.el, M.put('jewel', d, d, { pad: 6, c, on: 0 }).el, this.lit.el); this.show(); allLamps.add(this);
    }
    show() { const v = this.level * (1 - dip); this.lit.el.style.opacity = v.toFixed(3); this.halo.el.style.opacity = (v * v).toFixed(3); }
    set(on, now) { this.blinking = false; this.to = on ? 1 : 0; if (now) { this.level = this.to; hot.delete(this); this.show(); } else if (this.level !== this.to) lampGo(this); }
    blink(on = true) { if (Kit.calm) return this.set(on); if (on && !this.blinking) { this.blinking = true; this.phase = 1.24 - lampT % 1.24; lampGo(this); } else if (!on) this.set(false); }
    drop() { hot.delete(this); allLamps.delete(this); }
  };

  /* ================ press helpers ================ */
  /** Runs fn for a tap or for Enter; a drag that ended on the button does not count. */
  M.tap = (b, fn) => { b.addEventListener('pointerdown', () => { b._drag = false; }); b.addEventListener('click', e => { if (b._drag) { b._drag = false; return; } fn(e); }); return b; };
  /** Shakes the panel and everything that hangs loosely in it. */
  const loose = new Set(); M.loose = fn => { loose.add(fn); return () => loose.delete(fn); };
  M.jolt = (k = 1) => { for (const f of loose) f(k); };

  /* ================ bat-handle switch ================ */
  const STEP = 10;
  M.Switch = class {
    constructor({ w, h, s, lamp = 'orange', on = false }) {
      this.o = { w, h, s, lamp }; this.el = el('div', 'sw'); this.el.style.cssText = `width:${w}px;height:${h}px`; this.on = on; this.sp = new Spring(on ? 1 : -1, 1500, 40); this.at = null; this.wait = 0;
      this.c = M.put('bat', w, h, this.at0(on ? 1 : -1)); this.el.append(M.put('nut', w, h, { pad: 8, s }).el, this.c.el);
      for (let i = -STEP; i <= STEP; i += 2) M.ahead('bat', w, h, this.at0(i / STEP));
    }
    at0(a) { const { s, lamp } = this.o, v = Math.round(clamp(a, -1.1, 1.1) * STEP) / STEP; return this.cache?.[v] || ((this.cache ||= {})[v] = { pad: Math.round(14 * s), s, a: v, lamp }); }
    show(a) { const o = this.at0(a); if (o !== this.now) { this.now = o; this.c.size(this.o.w, this.o.h, o); } }
    /** Throws the handle: slowly up to the middle, then over it with a snap. */
    set(on, now) {
      if (this.on === on && !now) return; this.on = on; if (now || Kit.calm) { this.sp.set(on ? 1 : -1); this.held = null; this.show(this.sp.x); return; }
      const dir = on ? 1 : -1; if (this.sp.x * dir < -0.4) this.wait = 0.045; this.sp.to = dir; this.cracked = false; this.go();
    }
    go() { this.off ||= frames(dt => {
      if (this.held != null) { this.show(this.held); return; }
      if (this.wait > 0) { this.wait -= dt; this.sp.x += (this.sp.to * -0.42 - this.sp.x) * (1 - Math.exp(-dt / 0.022)); this.sp.v = this.sp.to * 9; }
      else { const was = this.sp.x; this.sp.step(dt); if (!this.cracked && was * this.sp.to < 0.55 && this.sp.x * this.sp.to >= 0.55) { this.cracked = true; S().snap(this.on, this.o.s); Kit.buzz(14); M.dip(0.55 * this.o.s); M.jolt(0.5 * this.o.s); } }
      this.show(this.sp.x); if (this.sp.still) { this.off = null; return false; }
    }); }
    /** A finger on the button b moves the handle; act() is called once when it goes over the middle, and for a tap. */
    attach(b, act) {
      const L = 36 * this.o.s; let from = 0, base = 0, ext = null;
      Kit.drag(b, { axis: 'y', slop: 6, down: () => { ext = null; }, move: q => {
        b._drag = true; const y = -q.dy;
        if (ext != null) { ext = from > 0 ? Math.max(ext, y) : Math.min(ext, y); if (Math.abs(y - ext) < 9) return; ext = null; } // it went over: take hold again only when the finger turns back
        if (this.held == null) { from = this.on ? 1 : -1; base = y; this.held = from; this.go(); }
        const x = clamp(from + (y - base) / L, -1, 1), k = 1 - x * from; // stiff near the end it lies at, then lighter
        if (x * from > 0.02) { this.held = from * (1 - k * k * 0.8); if (k > 0.3) S().creak(); return; }
        this.held = null; act(); from = this.on ? 1 : -1; ext = y; this.wait = 0; this.sp.x = -from * 0.15; this.sp.v = from * 18; this.sp.to = from; this.cracked = false; this.go();
      }, up: () => { if (this.held != null) { this.sp.x = this.held; this.sp.v = 0; this.sp.to = this.on ? 1 : -1; this.held = null; this.cracked = true; this.go(); } } });
      M.tap(b, act);
    }
  };

  /* ================ keys ================ */
  /** A key in its well. w, h with the front wall; fire 'down' acts at the click point, 'up' when the finger leaves. latch: how deep it stays, 0 to 1. */
  M.Key = class {
    constructor({ w, h, c = 'ivory', html = '', cls = '', hook = '', aria = '', r = 7, wall = 5, dish, bevel, tag = 'button', quiet = false, lift }) {
      this.o = { w, h, c, r, wall, dish, bevel }; this.quiet = quiet; const b = this.el = el(tag, 'key ' + cls); if (tag === 'button') b.type = 'button'; if (hook) b.dataset.do = hook; if (aria) b.setAttribute('aria-label', aria);
      b.style.width = w + 'px'; b.style.height = h + 'px'; this.sp = new Spring(0, 2600, 74); this.rest = 0; this.down = false;
      this.shade = M.put('keyshade', w, h, { pad: 14, r, lift }); this.clip = el('span', 'clip'); this.cap = el('span', 'cap'); this.face = M.put('key', w, h, this.face0()); this.label = el('span', 'lb', html); this.label.style.height = h - wall + 'px';
      this.cap.append(this.face.el, this.label); this.clip.append(this.cap); b.append(this.shade.el, M.put('well', w + 3, h + 2, { r: r + 1.5 }).at(-1.5, -1).el, this.clip);
      if (tag === 'button') {
        const release = () => { if (!this.down) return; this.down = false; this.sp.to = this.rest; this.go(); if (!this.quiet) S().keyUp(); removeEventListener('pointerup', release); removeEventListener('pointercancel', release); };
        b.addEventListener('pointerdown', e => { if (e.button > 0) return; this.down = true; this.sp.x = Math.max(this.sp.x, 0.55); this.sp.to = 1; this.show(); this.go(); if (!this.quiet) S().key(); Kit.buzz(8); addEventListener('pointerup', release); addEventListener('pointercancel', release); });
        b.addEventListener('keydown', e => { if ((e.key === 'Enter' || e.key === ' ') && !e.repeat) { this.tap(); } });
      }
    }
    face0(lit) { const { c, r, wall, dish, bevel } = this.o; return lit ? { c, r, wall, dish, bevel, lit } : { c, r, wall, dish, bevel }; }
    show() { const x = this.sp.x, d = x * (this.o.wall - 0.5); this.cap.style.transform = `translateY(${d.toFixed(2)}px)`; this.shade.el.style.opacity = (1 - 0.78 * clamp(x)).toFixed(2); }
    go() { this.off ||= frames(dt => { this.sp.step(dt); this.show(); if (this.sp.still) { this.off = null; return false; } }); }
    /** Pressed from somewhere else: goes down and comes back by itself. */
    tap() { this.sp.x = Math.max(this.sp.x, 0.7); this.sp.v = 0; this.sp.to = this.down ? 1 : this.rest; this.show(); this.go(); }
    latch(on, now) { const to = on ? 0.62 : 0; if (this.rest === to) return; this.rest = to; if (now || Kit.calm) { this.sp.set(this.down ? 1 : to); this.show(); } else { this.sp.to = this.down ? 1 : to; if (!on) this.sp.v -= 6; this.go(); } }
    /** Light under the cap, or none. */
    light(col) { if (this.col === col) return; this.col = col; this.face.size(this.o.w, this.o.h, this.face0(col)); }
  };

  /* ================ number drums ================ */
  const RING = '0123456789 -';
  M.Drums = class {
    /** cells: 'd' for a drum, or any other character for a mark on the bar between two drums. */
    constructor({ cells, w, h, fs, gap = 1.5, mark = 6, ink }) {
      this.o = { w, h, fs, ink }; this.cells = []; let x = 0;
      for (const c of cells) { const d = c === 'd', cw = d ? w : mark; this.cells.push({ d, ch: c, x, w: cw, p: 10, from: 10, to: 10, t: 1, dur: 1, lag: 0 }); x += cw + gap; }
      this.w = x - gap; this.h = h; this.drums = this.cells.filter(c => c.d); this.el = el('canvas', 'bk drums'); this.el.setAttribute('aria-hidden', 'true'); this.g = this.el.getContext('2d'); const s = M.dpr;
      this.el.width = Math.round(this.w * s); this.el.height = Math.round(h * s); this.el.style.cssText = `width:${this.w}px;height:${h}px`; this.off = null; const p = this.el._part = { stale: false, draw: () => { p.stale = false; this.draw(); } }; M.onLight(() => this.el.isConnected && this.draw()); this.draw();
    }
    /** text: one character for each drum. dir: which way they roll; spin: turns the last drum makes on top. */
    set(text, { now = false, dir = 1, spin = 0, dur = 0.5, quick = false } = {}) {
      const n = RING.length; let any = false; text = String(text).padStart(this.drums.length, ' ').slice(-this.drums.length);
      this.drums.forEach((c, i) => {
        const to = RING.indexOf(text[i]), at = ((c.to % n) + n) % n; if (to === at || to < 0) return; any = true;
        if (now || Kit.calm) { c.p = c.from = c.to = to; c.t = 1; return; }
        const k = this.drums.length - 1 - i, p = ((c.p % n) + n) % n; let d = to - p; if (dir > 0 && d < 0) d += n; if (dir < 0 && d > 0) d -= n;
        if (Math.abs(d) > 7 && !quick) d = d > 0 ? d - n : d + n; d += dir * n * Math.max(0, spin - k); c.from = p; c.to = p + d; c.t = 0; c.dur = quick ? 0.17 : dur * (0.62 + 0.38 / (k + 1)) + k * 0.05; c.lag = quick ? 0 : k * 0.035;
      });
      if (any) { if (now || Kit.calm) this.draw(); else this.off ||= frames(dt => this.step(dt)); }
    }
    step(dt) {
      let busy = false; for (const c of this.drums) {
        if (c.t >= 1) continue; busy = true; if (c.lag > 0) { c.lag -= dt; continue; } const was = Math.floor(c.p);
        c.t = Math.min(1, c.t + dt / c.dur); const u = c.t, e = 1 - (1 - u) ** 3 * Math.cos(u * 4.2); c.p = c.from + (c.to - c.from) * e; if (u >= 1) c.p = c.from = c.to; if (Math.floor(c.p) !== was) S()?.drum();
      }
      this.draw(); if (!busy) { this.off = null; return false; }
    }
    draw() {
      if (M.lazy) { this.el._part.stale = true; M.later(() => !M.slice('strip', this.o.w, this.o.h * (RING.length + 1), { set: RING, fs: this.o.fs, ink: this.o.ink })); M.later(() => { if (this.el._part.stale) this.el._part.draw(); }); return; }
      const g = this.g, s = M.dpr, { w, h, fs, ink } = this.o, n = RING.length, strip = M.master('strip', w, h * (n + 1), { set: RING, fs, ink }), curve = M.master('curve', w, h, {}), H = this.el.height, ph = strip.height / (n + 1);
      g.setTransform(1, 0, 0, 1, 0, 0); g.clearRect(0, 0, this.el.width, H);
      for (const c of this.cells) {
        const X = Math.round(c.x * s), W = Math.round(c.w * s);
        if (!c.d) { g.fillStyle = M.printed(); const r = Math.max(1.3 * s, W * 0.24), at = c.ch === ':' ? [0.36, 0.64] : c.ch === ',' ? [0.76] : []; for (const y of at) { g.beginPath(); g.arc(X + W / 2, H * y, r, 0, TAU); g.fill(); } if (c.ch === ',') { g.beginPath(); g.moveTo(X + W / 2 + r, H * 0.76); g.quadraticCurveTo(X + W / 2 + r, H * 0.76 + r * 2, X + W / 2 - r * 0.7, H * 0.76 + r * 2.5); g.lineTo(X + W / 2 - r * 0.1, H * 0.76); g.fill(); } continue; }
        const p = ((c.p % n) + n) % n; g.drawImage(strip, 0, p * ph, strip.width, ph, X, 0, W, H); g.drawImage(curve, 0, 0, curve.width, curve.height, X, 0, W, H);
      }
    }
  };
  /** Drums in their frame, with a shutter that can close over them. */
  M.Counter = class {
    constructor({ cells, w, h, fs, mark, gap, ink, f = 4, r = 6, shutter = false, label = '' }) {
      this.d = new M.Drums({ cells, w, h, fs, mark, gap, ink }); this.w = this.d.w + 2 * f; this.h = h + 2 * f; this.el = el('div', 'counter'); this.el.style.cssText = `width:${this.w}px;height:${this.h}px`; this.el.setAttribute('role', 'img'); this.label = label;
      this.in = el('div', 'inner'); this.in.style.cssText = `left:${f}px;top:${f}px;width:${this.d.w}px;height:${h}px`; this.in.append(this.d.el); this.el.append(M.put('frame', this.w, this.h, { pad: 10, f, r }).el, this.in);
      if (shutter) { this.sh = new M.Shutter(this.d.w, h); this.in.append(this.sh.el); }
    }
    say(t) { this.el.setAttribute('aria-label', (this.label ? this.label + ' ' : '') + t); }
    set(text, o) { this.d.set(text, o); }
  };
  M.Shutter = class {
    constructor(w, h, r = 2) { this.w = w; this.h = h; this.el = el('div', 'shutter'); this.el.style.cssText = `width:${w}px;height:${h}px`; this.p = M.put('shutter', w, h, { r }); this.in = el('div', 'blind'); this.in.append(this.p.el); this.el.append(this.in); this.sp = new Spring(0, 420, 34); this.show(); }
    show() { const x = this.sp.x; this.in.style.transform = `translateY(${(-(1 - x) * (this.h + 2)).toFixed(1)}px)`; this.el.style.visibility = x < 0.004 ? 'hidden' : ''; }
    set(shut, now) { const to = shut ? 1 : 0; if (this.sp.to === to && !now) return; if (now || Kit.calm) { this.sp.set(to); this.show(); return; } this.sp.to = to; this.off ||= frames(dt => { this.sp.step(dt); if (this.sp.x > 1 && this.sp.to === 1) { this.sp.x = 1 - (this.sp.x - 1) * 0.5; this.sp.v *= -0.25; } this.show(); if (this.sp.still) { this.off = null; return false; } }); }
  };

  /* ================ small furniture ================ */
  const mc = document.createElement('canvas').getContext('2d');
  /** Width of a text in CSS pixels; ls is the letter spacing in em. */
  M.tw = (t, font, ls = 0) => { mc.font = font; const px = +font.match(/([\d.]+)px/)[1]; return mc.measureText(t).width + t.length * ls * px; };
  const LEG = '"National Park", "Barlow Condensed", system-ui, sans-serif';
  const move = M.move = (e, x, y) => { e.style.left = x + 'px'; e.style.top = y + 'px'; return e; };
  /** An engraved nameplate; with a hook it can be pressed and has an arrow. The button is 44 px high, the plate ph. */
  M.Plate = class {
    constructor(text, { ph = 27, hook, w, aria, x = 0, y = 0, left = false } = {}) {
      const f = `700 13.5px ${LEG}`; this.w = w || Math.ceil(M.tw(text.toUpperCase(), f, 0.08)) + (hook ? 33 : 20); const e = this.el = el(hook ? 'button' : 'div', 'plate'); if (hook) { e.type = 'button'; e.dataset.do = hook; e.setAttribute('aria-label', aria || text); }
      e.style.width = this.w + 'px'; move(e, x, y - (44 - ph) / 2); const p = el('span', 'pl'); p.style.cssText = `width:${this.w}px;height:${ph}px`; this.part = M.put('plate', this.w, ph, { pad: 8 }); this.t = el('span', 't', text);
      p.append(this.part.el, this.t); if (hook) p.insertAdjacentHTML('beforeend', '<svg viewBox="0 0 6 10" aria-hidden="true"><path d="M0 0l6 5-6 5z"/></svg>'); e.append(p);
      if (hook) { const set = v => { p.style.transform = v ? 'translateY(1.5px)' : ''; p.style.opacity = v ? 0.82 : 1; }; e.addEventListener('pointerdown', () => { set(1); S().tick(); }); for (const k of ['pointerup', 'pointercancel', 'pointerleave']) e.addEventListener(k, () => set(0)); }
    }
  };
  /** A window lit from behind, with words in it. */
  M.Window = class {
    constructor({ w, h, fs = 16, c, g, shutter }) { this.o = { w, h }; const e = this.el = el('div', 'win'); e.style.cssText = `width:${w}px;height:${h}px`; this.t = el('span'); this.t.style.fontSize = fs + 'px'; this.fs = fs; e.append(M.put('window', w, h, { pad: 8, c, g }).el, this.t); if (shutter) { this.sh = new M.Shutter(w - 6, h - 6); move(this.sh.el, 3, 3); e.append(this.sh.el); } }
    set(text) { if (text === this.text) return; this.text = text; this.t.textContent = text; const max = this.o.w - 14, tw = M.tw(text.toUpperCase(), `700 ${this.fs}px "Barlow Condensed"`, 0.03); this.t.style.fontSize = Math.max(13, tw > max ? this.fs * max / tw : this.fs) + 'px'; }
  };
  /** Embossed tape; a name that is too long for w goes on two strips. */
  M.tape = (text, w = 999, big) => {
    const px = big || 14.5, wide = (t, p) => Math.ceil(M.tw(t.toUpperCase(), `600 ${p}px "Barlow Condensed", "Arial Narrow", sans-serif`, 0.07)) + 13, d = el('div', 'tapes'); let lines = [text], size = px;
    const fit = t => { for (let p = px; p >= 13; p -= 0.5) if (wide(t, p) <= w) return p; return 0; }; size = fit(text);
    if (!size) { const a = text.split(' '); let best = null; for (let i = 1; i < a.length; i++) { const q = [a.slice(0, i).join(' '), a.slice(i).join(' ')], m = Math.max(wide(q[0], 13), wide(q[1], 13)); if (!best || m < best.m) best = { m, q }; } if (best) lines = best.q; size = Math.min(...lines.map(t => fit(t) || 13)); }
    for (const t of lines) { const s = el('span', 'tape'); s.textContent = t; s.style.fontSize = size + 'px'; if (big) s.style.height = Math.round(size * 1.5) + 'px'; const k = wide(t, size); if (k > w) { s.style.letterSpacing = '0'; s.style.padding = '0 4px'; } d.append(s); }
    return d;
  };

  /** Runs fn after ms on the shared clock. */
  M.after = (ms, fn) => { let t = ms / 1000; return frames(dt => { t -= dt; if (t <= 0) { fn(); return false; } }); };
  /** The base of a drawer: an enamel panel with its own scroller, h high. */
  M.drawer = (id, W, top, h) => { const e = el('div', 'drawer'); e.id = 'area-' + id; e.style.top = top + 'px'; e.style.height = h + 'px'; const f = el('div', 'face enamel'), sc = el('div', 'scroll'), box = el('div', 'box'); sc.append(box); f.append(sc); e.append(f); return { el: e, sc, box }; };
  M.legend = (t, cls = '') => { const e = el('span', 'leg ' + cls); e.textContent = t; return e; };
})();
