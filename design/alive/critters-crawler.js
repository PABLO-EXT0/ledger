/* Critters, part 3: the caterpillar. A head and one body segment for each step; a wave of joy can run through it. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2;

  C.Crawler = class {
    constructor(o = {}) {
      this.head = new C.Critter({ seed: 31, form: 'egg', w: 92, h: 96, fold: 6, light: -1, eyes: { r: 17, gap: .19, y: .6, pupil: .52, lid: .16, uneven: .1 }, mouthAt: { y: .24, w: .26, h: .34, thick: 3.4 }, breath: .018, ...o.head });
      this.head.sm.set(.5); this.segs = []; this.waves = []; this.t = 0; this.feel = [new Spring(0, 90, 5), new Spring(0, 110, 6)]; this.eye = new C.Critter({ seed: 37, eyes: { r: 8, gap: 0, lid: 0 } }); this.arch = o.arch ?? 10; this.next = -1; this.lift = { x: 0, y: 0 };
    }
    /** steps: [{ key, full, next }], left to right from the head. Returns nothing; sizes ease to their new state. */
    set(steps, jump) {
      while (this.segs.length > steps.length) this.segs.pop();
      steps.forEach((s, i) => {
        let q = this.segs[i];
        if (!q) this.segs.push(q = { full: new Spring(s.full, 150, 11), sq: new Spring(0, 260, 11), up: new Spring(0, 220, 13), mouth: new Spring(0, 260, 20), hx: 0, hy: 0, vx: 0, vy: 0, x: 0, y: 0, w: 40, h: 40, ph: i * 1.7, odd: 1 + Math.sin(i * 12.9898) * .05, dx: Math.sin(i * 4.1) * 1.6 });
        if (jump) q.full.set(s.full);
        q.full.to = s.full; q.key = s.key; q.next = !!s.next; q.mouth.to = s.next ? 1 : 0; if (jump) q.mouth.set(q.mouth.to);
      });
    }
    /** A gulp in one segment, then a bump that runs to the head. */
    joy(i, strength = 1) { const q = this.segs[i]; if (q) { q.sq.kick(-7 * strength); q.up.kick(260 * strength); } this.waves.push({ p: i, v: -17, s: strength }); }
    run() { this.waves.push({ p: this.segs.length, v: -13, s: 1.2 }); }
    layout(x, y, w, unit) { this.x = x; this.y = y; this.w = w; this.unit = unit; const h = this.head; h.x = x; h.y = y; h.w = 1.62 * unit; h.h = 1.72 * unit; h.eyes.r = .31 * unit; }
    get gap() { return this.segs.length ? this.w / this.segs.length : 40; }
    step(dt, near) {
      this.t += dt; const n = this.segs.length, h = this.head, g = this.gap;
      for (const w of this.waves) { w.p += w.v * dt; if (w.p < -.4 && !w.done) { w.done = true; h.please(1.1); h.st.kick(3.4 * w.s); h.pop.kick(2); this.arrived?.(); } }
      this.waves = this.waves.filter(w => w.p > -1.5);
      h.step(dt, near);
      const held = h.held; this.feel.forEach((f, i) => { f.to = -h.ln.x * .8 - h.hx.v / 1400 - h.gx.x * .1 + h.rot.x * .5; f.v -= h.st.v * dt * (i ? 9 : -9); f.step(dt); }); this.eye.x = -999; this.eye.step(dt, near);
      for (let i = 0; i < n; i++) {
        const q = this.segs[i]; q.full.step(dt); q.sq.step(dt); q.mouth.step(dt); let up = 0;
        for (const w of this.waves) { const d = i - w.p; up += Math.exp(-d * d * .9) * 17 * w.s; }
        q.up.to = up; q.up.step(dt);
        const f = clamp(q.full.x, 0, 1.25), wr = q.next && !K.calm ? 1 : 0, u = this.unit, br = K.calm ? 0 : Math.sin(this.t * 1.7 + q.ph) * .012;
        q.w = lerp(Math.min(.66, g / u * .93), 1.06, f) * u * q.odd; q.h = lerp(.74, 1.04, f) * u * q.odd; const nx = clamp(q.mouth.x, 0, 1.2) * (1 - f);
        q.w = lerp(q.w, 1.2 * u, nx); q.h = lerp(q.h, 1.3 * u, nx);
        const beat = wr * Math.max(0, Math.sin(this.t * 2.1)) ** 6;
        const sy = clamp((1 + q.sq.x * .1) * (1 + br + beat * .06), .5, 1.6); q.sy = sy; q.sx = Math.pow(sy, -.8);
        const rx = this.x + .52 * u + g * (i + .5) + q.dx, ry = this.y - Math.sin((i + .7) / (n + .4) * Math.PI) * this.arch - Math.max(0, q.up.x);
        q.lean = wr * Math.sin(this.t * 15) * .085 * Math.max(0, Math.sin(this.t * 2.1 + .6)) ** 3;
        // carried by the head: a loose chain
        if (held || Math.abs(q.hx) + Math.abs(q.hy) > .3 || Math.abs(q.vx) + Math.abs(q.vy) > 4) {
          const p = i ? this.segs[i - 1] : { hx: h.hx.x, hy: h.hy.x - h.air }, k = held ? 190 : 150, tx = p.hx * (held ? .93 : .8), ty = Math.min(0, p.hy * (held ? .9 : .8) + (held ? (i + 1) * 3 : 0));
          q.vx += ((tx - q.hx) * k - q.vx * 13) * dt; q.vy += ((ty - q.hy) * k - q.vy * 13) * dt; q.hx += q.vx * dt; q.hy = Math.min(0, q.hy + q.vy * dt);
        } else q.hx = q.hy = q.vx = q.vy = 0;
        q.x = rx + q.hx; q.y = ry + q.hy;
      }
    }
    get busy() { return this.waves.length > 0 || this.head.busy || this.segs.some(q => Math.abs(q.full.v) > .02 || Math.abs(q.sq.v) > .05 || Math.abs(q.up.v) > .5); }
    shadow(ctx, color) {
      this.head.shadow(ctx, color); ctx.fillStyle = color; ctx.beginPath();
      for (const q of this.segs) { const x = q.x + q.w * .12, w = q.w * .56; ctx.moveTo(x + w, this.y); ctx.ellipse(x, this.y, w, this.unit * .11, 0, 0, TAU); } ctx.fill();
    }
    draw(ctx, p) {
      const u = this.unit, n = this.segs.length; let front = -1;
      for (let i = n - 1; i >= 0; i--) { if (this.segs[i].mouth.x > .3) front = i; else this.segment(ctx, p, this.segs[i], u); }
      const h = this.head; this.antennae(ctx, p, u); h.color = p.pink; h.shade = p.pinkFold;
      if (front > 1) { h.draw(ctx); this.segment(ctx, p, this.segs[front], u); } else { if (front >= 0) this.segment(ctx, p, this.segs[front], u); h.draw(ctx); }
    }
    antennae(ctx, p, u) {
      const h = this.head; ctx.lineCap = 'round'; ctx.lineWidth = u * .075;
      this.feel.forEach((f, i) => {
        const s = i ? 1 : -1; h.at(s * h.w * .16, h.h * .93); const x = h.ox, y = h.oy, a = s * .42 + clamp(f.x, -1.1, 1.1) + h.ln.x, l = u * (i ? .5 : .42), ex = x + Math.sin(a) * l, ey = y - Math.cos(a) * l;
        ctx.strokeStyle = p.pinkFold; ctx.beginPath(); ctx.moveTo(x, y + 3); ctx.quadraticCurveTo(x + Math.sin(a * .3) * l * .6, y - l * .6, ex, ey); ctx.stroke(); C.dot(ctx, ex, ey, u * .11, p.full);
      });
    }
    segment(ctx, p, q, u) {
      const f = clamp(q.full.x), m = clamp(q.mouth.x), w = q.w * q.sx / 2, h = q.h * q.sy, body = mix(mix(p.thin, p.pink, m), p.full, f), fold = mix(mix(p.thinFold, p.pinkFold, m), p.fullFold, f);
      ctx.save(); ctx.translate(q.x, q.y); ctx.transform(1, 0, -q.lean, 1, 0, 0);
      ctx.fillStyle = fold; ctx.beginPath(); ctx.ellipse(-w * .34, -u * .05, w * .3, u * .11, 0, 0, TAU); ctx.ellipse(w * .3, -u * .05, w * .3, u * .11, 0, 0, TAU); ctx.fill();
      ctx.beginPath(); ctx.ellipse(0, -h * .52, w, h * .52, 0, 0, TAU); ctx.fill();
      ctx.fillStyle = body; ctx.beginPath(); ctx.ellipse(this.head.light * w * .1, -h * .55, w * .89, h * .48, 0, 0, TAU); ctx.fill();
      if (m > .03) {
        const k = m, open = (.19 + .045 * Math.sin(this.t * 6)) * u * k, my = -h * .36, e = this.eye, r = .185 * u * k; ctx.fillStyle = C.INK; ctx.beginPath(); ctx.ellipse(-w * .04, my, .25 * u * k, open, 0, 0, TAU); ctx.fill();
        ctx.save(); ctx.clip(); C.oval(ctx, u * .02, my + open * .95, .2 * u * k, open * .62, p.full); ctx.restore();
        const b = e.blinkT, bl = b < 0 ? 0 : b < .08 ? b / .08 : b < .11 ? 1 : 1 - clamp((b - .11) / .13);
        for (const s of [-1, 1]) C.eye(ctx, -w * .04 + s * r * .96, -h * .76, r * (s > 0 ? 1.08 : .96), r * 1.12, { lid: bl, low: 0, slope: 0, gx: e.gx.x, gy: e.gy.x, pr: r * .52, joy: f > .1 ? 1 : 0, lidColor: fold, line: fold, white: '#FFFFFF', ink: C.INK });
      }
      ctx.restore();
    }
  };
})();
