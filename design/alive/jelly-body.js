/* Jelly: numbers with a body. A Run is one number: a row of figures, each 28 small masses on springs.
   Changing a figure only moves the places its masses are pulled to, so a 7 flows into an 8. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, N = J.N, { clamp, Spring } = K;
  const H = 1 / 120; // one step of the simulation

  const rest = s => Math.abs(s.v) < 3 && Math.abs(s.to - s.x) < 0.12; // in pixels: nobody sees less

  /* ---- one figure ---- */
  class Figure {
    constructor(ch, run) {
      this.run = run; this.ch = ch; const rnd = run.rnd;
      this.p = new Float32Array(N * 3); this.v = new Float32Array(N * 2); this.g = new Float32Array(N * 3); // where each mass is, how fast, where it belongs
      this.X = new Spring(0, 210, 19 + rnd() * 3); this.Y = new Spring(0, 190 + rnd() * 50, 17 + rnd() * 3); this.S = new Spring(60, 170 + rnd() * 60, 15 + rnd() * 3);
      this.q = new Spring(0, 250 + rnd() * 50, 8.5 + rnd() * 2); this.l = new Spring(0, 190 + rnd() * 50, 7 + rnd() * 2); // squash and lean of the whole
      this.k = 310 + rnd() * 60; this.d = 11.5 + rnd() * 2.5; this.ph = rnd() * 9; this.bubbles = J.bubbles(rnd); this.air = this.bubbles.map(() => rnd());
      this.live = 1; this.ghost = false; this.awake = 1; this.heat = 0; this.flow = null; this.adv = 0; this.fade = new Spring(1, 200, 28);
      this.m = [1, 0, 0, 1]; this.x = 0; this.y = 0;
    }
    /** The places the masses are pulled to, for its character at the run's width. */
    aim(first) {
      const a = J.glyph(this.ch, this.run.t), k = this.run.k, r = J.radius(this.run.t), g = this.g; this.adv = a.adv; this.fat = Math.max(this.fat || 0, a.fat); g.set(a.pts);
      if (k !== 1) for (let i = 1; i < N * 3; i += 3) g[i] = r + (g[i] - r) * k; // taller figures, the tube as thick as before
      if (first) this.p.set(g); this.awake = 1;
    }
    /** Melts into another character. */
    become(ch) {
      if (ch === this.ch) return;
      // every mass takes the nearest free place in the new figure, and is tied to its new neighbours there
      const m = J.match(this.ch, ch), p = this.p.slice(), v = this.v.slice();
      for (let i = 0; i < N; i++) { const j = m[i]; this.p[j * 3] = p[i * 3]; this.p[j * 3 + 1] = p[i * 3 + 1]; this.p[j * 3 + 2] = p[i * 3 + 2]; this.v[j * 2] = v[i * 2]; this.v[j * 2 + 1] = v[i * 2 + 1]; }
      for (const b of this.bubbles) b[0] = m[b[0]];
      this.ch = ch; this.aim(); const r = this.run.rnd;
      this.q.kick(-2.6 - r() * 1.4); this.l.kick((r() - 0.5) * 2.4);
      if (K.calm) { this.p.set(this.g); this.v.fill(0); this.q.set(0); this.l.set(0); }
    }
    kick(squash, lean = 0) { this.q.kick(squash); this.l.kick(lean); this.awake = 1; }
    /** Pushes the masses near (x, y), in heights, by a velocity. */
    shove(x, y, vx, vy, reach = 0.2) {
      const { p, v } = this; for (let i = 0; i < N; i++) { const dx = p[i * 3] - x, dy = p[i * 3 + 1] - y, c = Math.exp(-(dx * dx + dy * dy) / (2 * reach * reach)); v[i * 2] += vx * c; v[i * 2 + 1] += vy * c; } this.awake = 1;
    }
    step(dt, now) {
      const { p, v, g, run } = this, touch = run.touch, k = this.k, d = this.d, near = k * 0.45, heat = this.heat, rnd = Math.random;
      this.X.step(dt); this.Y.step(dt); this.S.step(dt); this.q.step(dt); this.l.step(dt); this.fade.step(dt);
      const steps = Math.min(6, Math.max(1, Math.round(dt / H))), h = dt / steps, damp = Math.exp(-d * h);
      if (this.flow) { this.pouring(dt); this.place(now); return; }
      let grab = null, fx = 0, fy = 0; if (touch) { [fx, fy] = this.local(touch.x, touch.y); grab = touch; }
      let most = 0;
      for (let s = 0; s < steps; s++) {
        let ax0 = 0, ay0 = 0;
        for (let i = 0; i < N; i++) {
          const a = i * 3, b = i * 2, ux = g[a] - p[a], uy = g[a + 1] - p[a + 1]; let ax = ux * k, ay = uy * k;
          // tied to its neighbours: what pulls one pulls the next a little
          if (i > 0) { ax += (ux - ax0) * near; ay += (uy - ay0) * near; }
          if (i < N - 1) { ax += (ux - (g[a + 3] - p[a + 3])) * near; ay += (uy - (g[a + 4] - p[a + 4])) * near; }
          ax0 = ux; ay0 = uy;
          if (grab) { // the finger: pushes in where it presses, drags along what it holds
            const c = grab.c[this.slot * N + i] || 0;
            if (c > 0.01) { const dx = p[a] - fx, dy = p[a + 1] - fy, l = Math.hypot(dx, dy) + 1e-3, dent = 0.075 * grab.press; ax += ((g[a] + grab.ex * c + dx / l * dent * c) - p[a]) * 2600 * c; ay += ((g[a + 1] + grab.ey * c + dy / l * dent * c) - p[a + 1]) * 2600 * c; }
          }
          if (heat) { const u = now * 9 + this.ph; ax += (Math.sin(u + p[a + 1] * 9) * 7 + (rnd() - 0.5) * 210) * heat; ay += (Math.sin(u * 1.3 + p[a] * 8 + 2) * 8 + (rnd() - 0.55) * 210) * heat; }
          v[b] = (v[b] + ax * h) * damp; v[b + 1] = (v[b + 1] + ay * h) * damp;
        }
        for (let i = 0; i < N; i++) { const a = i * 3, b = i * 2; p[a] += v[b] * h; p[a + 1] += v[b + 1] * h; p[a + 2] += (g[a + 2] * this.live - p[a + 2]) * Math.min(1, 16 * h); most = Math.max(most, Math.abs(v[b]) + Math.abs(v[b + 1]) + Math.abs(g[a] - p[a]) * 6 + Math.abs(g[a + 1] - p[a + 1]) * 6); }
      }
      this.awake = Math.max(most, Math.abs(this.q.v) + Math.abs(this.q.x) * 8 + Math.abs(this.l.v) + Math.abs(this.l.x) * 8, rest(this.X) && rest(this.Y) && rest(this.S) ? 0 : 1);
      this.place(now);
    }
    /** Lets go of its shape: masses fall one after another, draw together and go in at the mouth. */
    pouring(dt) {
      const f = this.flow, { p, v, g } = this, [mx, my] = this.local(f.x, f.y), n = 3, h = dt / n; f.t += dt; let left = 0;
      for (let s = 0; s < n; s++) for (let i = 0; i < N; i++) {
        const a = i * 3, b = i * 2, t = f.t - f.wait[i]; if (t < 0) { v[b + 1] += 0.5 * h; p[a + 1] += v[b + 1] * h * 0.4; continue; }
        const down = my - p[a + 1], near = clamp(1 - down / Math.max(0.2, my - g[a + 1]), 0, 1);
        v[b + 1] += 24 * h; v[b] += ((mx - p[a]) * (30 + 380 * near * near) - v[b] * 16) * h; p[a] += v[b] * h; if (down > 0) p[a + 1] += v[b + 1] * h; else { p[a + 1] = my; p[a + 2] -= p[a + 2] * Math.min(1, 26 * h); }
      }
      for (let i = 0; i < N; i++) if (p[i * 3 + 2] > g[i * 3 + 2] * 0.1) left++; this.awake = left ? 1 : 0; this.gone = !left;
    }
    /** From heights to pixels: squash and lean about the foot, stretched along the way it travels, breathing at rest. */
    place(now) {
      const S = this.S.x, run = this.run, br = K.calm ? 0 : run.breath, c = this.adv / 2;
      const vx = clamp(this.X.v / 2600, -0.22, 0.22), vy = clamp(Math.abs(this.Y.v) / 3600, 0, 0.3), vs = clamp(this.S.v / 1400, -0.18, 0.18);
      const sy = clamp((1 + this.q.x * 0.1 + vy + vs + br * (0.011 * Math.sin(now * 1.35 + this.ph) + 0.005 * Math.sin(now * 2.17 + this.ph * 3))) * run.sy, 0.05, 2.2);
      const sx = clamp(1 / Math.pow(Math.max(sy, 0.1), 0.62), 0.5, 1.9) * run.sx, ln = this.l.x * 0.06 - vx + br * 0.006 * Math.sin(now * 0.9 + this.ph * 2), m = this.m;
      m[0] = S * sx; m[1] = 0; m[2] = -S * ln; m[3] = S * sy;
      const foot = run.foot; // 1 stands on its foot, 0.5 is squeezed about its middle
      this.x = this.X.x + S * (c * (1 - sx) + ln * foot * run.hh); this.y = this.Y.x + S * run.hh * foot * (1 - sy);
    }
    local(x, y) { const m = this.m, v = (y - this.y) / m[3]; return [(x - this.x - m[2] * v) / m[0], v]; }
    get still() { return this.awake * this.S.x < 2.6; } // too little to see at its size
  }

  /* ---- one number ---- */
  let seed = 11;
  J.Run = class {
    /** o: { text, skin, align: 'center' | 'left' | 'right' } */
    constructor(o = {}) {
      this.rnd = K.random(seed += 77); this.figs = []; this.gone = []; this.text = ''; this.t = 0; this.k = this.hh = 1; this.tall = o.tall || 1; this.box = { x: 0, y: 0, w: 100, h: 100 };
      this.align = o.align || 'center'; this.max = o.max || 1; this.skin = o.skin; this.alpha = 1; this.sx = this.sy = 1; this.foot = 1; this.breath = 1; this.touch = null; this.level = null; this.shown = true; this.gap = 0;
      if (o.text) this.set(o.text, true);
    }
    /** Shows another text. Figures are paired from the right, so ones stay ones; new ones come out of their neighbour. */
    set(text, first) {
      if (this.pours) { this.pours = false; this.figs = []; this.gone = []; this.text = ''; first = true; }
      if (text === this.text) return false;
      const old = this.figs, next = [], off = old.length - text.length;
      for (let i = 0; i < text.length; i++) {
        let f = old[i + off];
        if (f) f.become(text[i]);
        else {
          f = new Figure(text[i], this); const by = old[0];
          if (by && !first) { f.aim(true); f.X.set(by.X.x); f.Y.set(by.Y.x); f.S.set(by.S.x); f.m = [...by.m]; for (let j = 0; j < N; j++) f.p[j * 3 + 2] = 0; const c = f.adv / 2; for (let j = 0; j < N; j++) f.p[j * 3] = c + (f.p[j * 3] - c) * 0.3; f.fresh = true; }
        }
        next.push(f);
      }
      for (let i = 0; i < off; i++) { const f = old[i]; f.live = 0; f.ghost = true; f.end = 0.3; this.gone.push(f); }
      this.figs = next; this.text = text; next.forEach((f, i) => { f.slot = i; }); this.layout(first); return true;
    }
    /** Where the number may be: it takes the largest size that fits, wider figures if there is room. */
    fit(x, y, w, h, { align = this.align, max = this.max, tall = this.tall, jump = false } = {}) { this.box = { x, y, w, h }; this.align = align; this.max = max; this.tall = tall; this.layout(jump); return this; }
    layout(jump) {
      const { x, y, w, h } = this.box, s = this.text; if (!s) return;
      const a0 = J.width(s, 0), a1 = J.width(s, 1); let S = h, t = (w / S - a0) / (a1 - a0);
      if (t < 0) { t = 0; S = w / a0; } t = Math.min(t, this.max); this.t = t; this.S = S;
      const r = J.radius(t); this.k = clamp((h / S - 2 * r) / (1 - 2 * r), 1, this.tall); this.hh = 2 * r + (1 - 2 * r) * this.k; // room left above: taller
      const W = (a0 + (a1 - a0) * t) * S, px = this.align === 'left' ? x : this.align === 'right' ? x + w - W : x + (w - W) / 2, py = y + (h - S * this.hh) / 2;
      this.px = px; this.py = py; this.W = W; let at = px;
      for (const f of this.figs) {
        f.aim(jump); const move = (sp, v) => { if (jump || K.calm) sp.set(v); else sp.to = v; };
        move(f.X, at); move(f.Y, py); move(f.S, S); at += f.adv * S; f.fresh = false;
        if (jump) f.place(0);
      }
      for (const f of this.gone) { f.X.to = px - f.adv * S * 0.2; f.Y.to = py; f.S.to = S; }
      this.dirty = true;
    }
    /** Runs the masses on. Returns true while anything still moves enough to be worth drawing at full speed. */
    step(dt, now) {
      let busy = false;
      if (this.touch) { const t = this.touch; t.press += ((t.off ? 0 : 1) - t.press) * Math.min(1, dt * 26); t.ex += (t.tx - t.ex) * Math.min(1, dt * 34); t.ey += (t.ty - t.ey) * Math.min(1, dt * 34); busy = true; }
      for (const f of this.figs) { f.step(dt, now); if (!f.still) busy = true; }
      for (const f of this.gone) { f.step(dt, now); f.end -= dt; busy = true; }
      if (this.gone.length) this.gone = this.gone.filter(f => f.end > 0);
      return busy;
    }
    /* ---- the finger ---- */
    /** Bubbles that climb inside the strokes while a timer runs. part: how full, 0 to 1. */
    liquid(part, running, dt, now) {
      const y = this.hh * (1 - part) + 0.012 * this.hh, l = this.level ||= [y, 0]; l[0] += (y - l[0]) * Math.min(1, dt * 5); l[1] += dt * (running ? 1.7 : 0.35); void now;
      if (!running || K.calm) return; const r = J.radius(this.t);
      for (const f of this.figs) { const p = f.p, up = f.rise ||= f.bubbles.map((b, i) => ({ y: 2, x: 0, v: 0.12 + i * 0.05 }));
        f.bubbles.forEach((b, n) => { const u = up[n]; u.y -= u.v * dt; if (u.y > this.hh || u.y < Math.max(l[0] + 0.04, r * 0.6)) { let j = 0; for (let t = 0; t < 5; t++) { const c = Math.floor(this.rnd() * N); if (p[c * 3 + 1] > p[j * 3 + 1]) j = c; } if (p[j * 3 + 1] < l[0] + 0.1) { b[3] = 0.001; return; } u.y = p[j * 3 + 1]; u.x = p[j * 3]; b[3] = 0.05 + this.rnd() * 0.11; }
          let j = 0, d = 9; for (let i = 0; i < N; i++) { const e = Math.abs(p[i * 3 + 1] - u.y) * 3 + Math.abs(p[i * 3] - u.x); if (e < d) { d = e; j = i; } } if (d > 0.42) { u.y = 9; return; } u.x += (p[j * 3] - u.x) * Math.min(1, dt * 7); b[0] = j; b[1] = (u.x - p[j * 3]) / r + (n % 2 ? 0.3 : -0.3); b[2] = (u.y - p[j * 3 + 1]) / r; }); }
    }
    /** Which figure is under a point, or the nearest one. */
    at(x, y) { let best = -1, d = 1e9; this.figs.forEach((f, i) => { const c = f.X.x + f.adv * f.S.x / 2, e = Math.max(0, Math.abs(x - c) - f.adv * f.S.x / 2); if (e < d) { d = e; best = i; } }); return best; }
    /** Takes hold: every mass is held as firmly as it is near. */
    grab(x, y, reach = 0.24) {
      const c = new Float32Array(this.figs.length * N); let near = 0;
      this.figs.forEach((f, s) => { const [u, w] = f.local(x, y), own = Math.exp(-(Math.max(0, Math.abs(u - f.adv / 2) - f.adv / 2) ** 2) / 0.02); for (let i = 0; i < N; i++) { const dx = f.p[i * 3] - u, dy = f.p[i * 3 + 1] - w, e = Math.exp(-(dx * dx + dy * dy) / (2 * reach * reach)) * (0.35 + 0.65 * own); c[s * N + i] = e; near = Math.max(near, e); } });
      if (near > 0.15) for (let i = 0; i < c.length; i++) c[i] /= near; // the nearest mass is held fast
      this.touch = { x, y, x0: x, y0: y, c, press: 0.55, ex: 0, ey: 0, tx: 0, ty: 0, near };
      const i = this.at(x, y); this.figs.forEach((f, s) => f.kick(-1.5 * Math.exp(-Math.abs(s - i) * 1.3)));
      return near;
    }
    /** Holds on at the same place after the figures under the finger have changed. */
    regrab(x, y, reach = 0.3) { const p = this.touch?.press ?? 1; this.grab(x, y, reach); this.touch.press = p; }
    /** The finger moved: gel follows less and less the further it is pulled. */
    pull(x, y, give = 0.8) {
      const t = this.touch; if (!t) return; const S = this.S || 1, dx = (x - t.x0) / S, dy = (y - t.y0) / S, l = Math.hypot(dx, dy), k = l ? give * (1 - Math.exp(-l / give)) / l : 0;
      t.x = x; t.y = y; t.tx = dx * k; t.ty = dy * k;
    }
    letGo(vx = 0, vy = 0) {
      const t = this.touch; if (!t) return; this.touch = null; const i = this.at(t.x, t.y);
      this.figs.forEach((f, s) => { const e = Math.exp(-Math.abs(s - i) * 1.1); f.kick(e * clamp(t.ey * -9 - vy / 420, -5, 5) + 1.2 * e, e * clamp(t.ex * 9 + vx / 420, -6, 6)); });
    }
    /** The whole number melts and pours into the point (x, y). */
    pour(x, y) { let k = 0; this.touch = null; for (const f of this.figs) { const wait = new Float32Array(N), d = Math.abs(f.X.x + f.adv * f.S.x / 2 - x) / 900; for (let i = 0; i < N; i++) wait[i] = d + (1 - f.p[i * 3 + 1] / this.hh) * 0.17 + this.rnd() * 0.03; f.flow = { x, y, t: 0, wait }; f.v.fill(0); k++; } this.pours = true; return k; }
    /** A knock through the whole number, stronger near figure i. */
    knock(force = 3, i = -1) { this.figs.forEach((f, s) => f.kick(-force * (i < 0 ? 0.75 + this.rnd() * 0.5 : Math.exp(-Math.abs(s - i) * 0.9)), (this.rnd() - 0.5) * force * 0.7)); }
    eachDrawn(fn) { for (const f of this.gone) fn(f); for (const f of this.figs) fn(f); }
  };
})();
