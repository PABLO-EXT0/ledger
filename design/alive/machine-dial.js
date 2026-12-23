/* Machine: the big instruments. The winding dial, the fan meter with its needle, the lever that skips the next alarm. */
(() => {
  'use strict';
  const M = window.M, { clamp, Spring, frames } = Kit, S = M.sound, el = M.el, TAU = Math.PI * 2;

  /* ================ the winding dial: v is minutes, 60 to a turn ================ */
  const PHASES = 10;
  M.Dial = class {
    constructor({ size, fs, k = 1, step = 5, tip = '#3f8be0', n = 40, max = 180, hook, label = 'Timer dial' }) {
      const d = this.el = el('div', 'dial'); d.style.cssText = `width:${size}px;height:${size}px`; this.size = size; this.max = max; this.n = n; this.k = k; this.v = 0; this.sp = new Spring(0, 240, 21);
      const f = size / 2 * M.DIAL.foot * k; this.fw = Math.ceil(2 * f + 4); this.fo = PHASES; this.base = M.put('dialring', size, size, { pad: 14, fs, k, step });
      this.fl = el('canvas', 'bk'); const s = M.dpr; this.fl.width = this.fl.height = Math.round(this.fw * s); this.fl.style.cssText = `width:${this.fw}px;height:${this.fw}px;left:${(size - this.fw) / 2}px;top:${(size - this.fw) / 2}px`; this.fg = this.fl.getContext('2d');
      this.hand = M.put('pointer', size, size, { tip, k }, 'hand'); d.append(this.base.el, M.put('knob', size, size, { k }).el, this.fl, this.hand.el);
      M.onLight(() => { if (!this.el.isConnected) return; this.ph = null; this.show(); }); this.show(); for (let i = 1; i < PHASES; i++) M.later(() => !M.slice(...this.phase0(i)));
    }
    phase0(i) { return ['flutes', this.fw, this.fw, { n: this.n, step: (i % PHASES) / PHASES, R: this.size / 2, k: this.k }]; }
    phase(i) { return M.master(...this.phase0(i)); }
    show() {
      const v = this.v, a = v * 6, u = ((a / (360 / this.n)) % 1 + 1) % 1 * PHASES, i = Math.floor(u), f = Math.round((u - i) * 6) / 6, ph = i + f;
      this.hand.el.style.transform = `rotate(${a.toFixed(2)}deg)`; if (ph === this.ph) return; this.ph = ph;
      const g = this.fg, w = this.fl.width; g.globalAlpha = 1; g.clearRect(0, 0, w, w); g.drawImage(this.phase(i), 0, 0); if (f > 0) { g.globalAlpha = f; g.drawImage(this.phase(i + 1), 0, 0); }
    }
    /** Where the dial stands by itself: minutes left on the timer. */
    run(min, now) {
      this.left = min; if (this.winding) return; if (now || Kit.calm) { this.v = min; this.sp.set(min); this.show(); return; }
      if (!this.off && Math.abs(min - this.v) < 0.12) { this.v = min; this.sp.set(min); this.show(); return; }
      this.sp.x = this.v; this.sp.to = min; this.go();
    }
    go() { this.off ||= frames(dt => { if (this.winding) { this.off = null; return false; } this.sp.to = this.left ?? this.sp.to; this.sp.step(dt); this.v = this.sp.x; this.show(); if (this.sp.still) { this.off = null; return false; } }); }
    kick(v) { if (Kit.calm || this.winding) return; this.sp.x = this.v; this.sp.v += v; this.go(); }
    /** wind(minutes) at every tooth, set(minutes) when let go, back() when let go at zero. */
    attach(box, { wind, set, back }) {
      let last = 0, raw = 0, tooth = 0; const c = this.size / 2, ang = q => { const r = this.el.getBoundingClientRect(); return Math.atan2(q.event.clientY - r.top - r.height / 2, q.event.clientX - r.left - r.width / 2); };
      Kit.drag(box, { slop: 3,
        down: q => { const r = this.el.getBoundingClientRect(), x = q.event.clientX - r.left - r.width / 2, y = q.event.clientY - r.top - r.height / 2; if (Math.hypot(x, y) > r.width / 2 + 10) return false; last = Math.atan2(y, x); raw = clamp(this.v, 0, this.max); tooth = Math.round(raw); this.kick(1.2); S.tock(1.6); },
        move: q => {
          const a = ang(q); let d = a - last; if (d > Math.PI) d -= TAU; if (d < -Math.PI) d += TAU; last = a; if (!this.winding) { this.winding = true; this.first = true; }
          raw += d / TAU * 60; if (raw > this.max) raw = this.max; if (raw < -1.5) raw = -1.5;
          const v = Math.max(0, raw), t = Math.round(v), f = v - t, up = t > tooth;
          if (t !== tooth || this.first) { if (t !== tooth) { S.ratchet(up); Kit.buzz(t % 5 ? 5 : 11); } tooth = t; this.first = false; wind?.(t); }
          this.v = raw < 0 ? -0.5 * (1 - Math.exp(raw)) : t + Math.sign(f) * 0.5 * (2 * Math.abs(f)) ** 2.4; this.show(); // it lies in the tooth, then jumps to the next
        },
        up: () => { if (!this.winding) return; this.winding = false; const t = tooth; this.sp.set(this.v); if (t > 0) { this.left = t; set?.(t); } else back?.(); this.go(); } });
    }
  };

  /* ================ the fan meter ================ */
  M.Meter = class {
    constructor({ w, h, tip = '#1f9d63', mark, shutter, ...o }) {
      this.o = { pad: 10, ...o }; const d = this.el = el('div', 'meter'); d.style.cssText = `width:${w}px;height:${h}px`; const F = this.F = M.fan(w, h, o), x0 = F.f, y0 = F.f, ww = w - 2 * F.f, hh = h - F.skirt - F.f; this.w = w; this.h = h; this.max = o.max;
      this.face = M.put('meter', w, h, this.o); const win = this.win = el('div', 'inner'); win.style.cssText = `left:${x0}px;top:${y0}px;width:${ww}px;height:${hh}px;border-radius:4px`;
      const nw = 14, nh = F.len + 4, put = (shade, dx, dy) => { const p = M.put('needle', nw, nh, { len: F.len, tip, shade }); p.at(F.cx - x0 - nw / 2 + dx, F.cy - y0 - F.len - 2 + dy); p.el.style.transformOrigin = `50% ${F.len + 2}px`; return p; };
      if (mark != null) { this.mark = el('div', 'daymark', `<b>${mark}</b>`); this.mark.style.cssText = `left:${F.cx - x0 - 11}px;top:${F.cy - y0 - F.len}px;transform-origin:50% ${F.len}px`; win.append(this.mark); }
      this.sh = put(1, 1.6, 2.6); this.nd = put(0, 0, 0); win.append(this.sh.el, this.nd.el, M.put('glass', ww, hh, {}).el); if (shutter) { this.shut = new M.Shutter(ww, hh, 4); win.append(this.shut.el); }
      d.append(this.face.el, win); this.sp = new Spring(0, 64, 5.4); this.show(); M.loose(k => { if (!this.el.isConnected) return false; if (!Kit.calm) this.kick((Math.random() - 0.35) * 0.55 * k); });
    }
    show() { const r = `rotate(${this.F.at(clamp(this.sp.x, -0.035, 1.03)).toFixed(4)}rad)`; this.nd.el.style.transform = r; this.sh.el.style.transform = r; }
    set(v, now) { const p = v / this.max; if (now || Kit.calm) { this.sp.set(p); this.show(); return; } if (p !== this.sp.to) { this.sp.to = p; this.go(); } }
    kick(v) { this.sp.v += v; this.go(); }
    go() { this.off ||= frames(dt => { this.sp.step(dt); this.show(); if (this.sp.still) { this.off = null; return false; } }); }
    markAt(p) { if (this.mark) this.mark.style.transform = `rotate(${this.F.at(p).toFixed(4)}rad)`; }
  };

  /* ================ the lever: 1 is up, -1 pulled right down ================ */
  M.Lever = class {
    constructor({ w, h, s = 1, y, sh, sy }) {
      this.o = { w, h, s, y }; this.el = el('div', 'lever'); this.el.style.cssText = `width:${w}px;height:${h}px`; this.sp = new Spring(1, 300, 17); this.c = M.put('lever', w, h, this.at0(1)); this.el.append(M.put('slot', w, h, { pad: 8, sh, y: sy ?? y }).el, this.c.el);
      for (let i = 9; i >= -10; i--) M.ahead('lever', w, h, this.at0(i / 10));
    }
    at0(a) { const { s, y } = this.o, v = Math.round(clamp(a, -1, 1.1) * 10) / 10; return (this.cache ||= {})[v] ||= { pad: 14, s, a: v, y }; }
    show(a) { const o = this.at0(a); if (o !== this.now) { this.now = o; this.c.size(this.o.w, this.o.h, o); } }
    /** Pulled by itself, for a tap. */
    pull() { if (Kit.calm) return; this.t = 0; this.down = true; S.lever(); this.go(); }
    go() { this.off ||= frames(dt => {
      if (this.held != null) { this.show(this.held); return; }
      if (this.down) { this.t += dt / 0.10; this.sp.x = 1 - 2 * Math.min(1, this.t) ** 1.7; if (this.t >= 1.25) { this.down = false; this.sp.v = 0; this.sp.to = 1; S.leverBack(); M.jolt(0.35); } }
      else { this.sp.step(dt); if (this.sp.x > 1.06 && this.sp.v > 0) this.sp.v *= -0.35; }
      this.show(this.sp.x); if (!this.down && this.sp.still) { this.off = null; return false; }
    }); }
    attach(b, act) {
      const L = 50 * this.o.s; let fired = false;
      Kit.drag(b, { axis: 'y', slop: 4, down: () => { fired = false; }, move: q => {
        b._drag = true; this.down = false; const x = clamp(q.dy / L, 0, 1); this.held = 1 - 2 * x; this.go(); if (!fired && x > 0.86) { fired = true; S.lever(); Kit.buzz(16); M.jolt(0.35); act(); } if (x < 0.4) fired = false;
      }, up: () => { if (this.held != null) { this.sp.x = this.held; this.held = null; this.sp.v = 0; this.sp.to = 1; S.leverBack(); this.go(); } } });
      M.tap(b, () => { this.pull(); Kit.buzz(12); act(); });
    }
  };
})();
