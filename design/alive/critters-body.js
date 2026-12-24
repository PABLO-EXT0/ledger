/* Critters, part 1: the creature. One construction for all of them: a flat body that keeps its volume,
   two eyes with lids, a mouth, stubby feet. Body coordinates run from the feet up (y = 0 is the ground). */
(() => {
  'use strict';
  const K = window.Kit, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2, abs = Math.abs;
  const C = window.Critters = { INK: '#1C1230' };

  /* ---- the outline: a box with two round shoulders and two round feet corners ----
     top and bot are [how far in, how far down] as parts of width and height; a third value 1 measures the second one by the width too. */
  const FORMS = C.FORMS = {
    dome: { top: [.5, .96], bot: [.05, .06], e: 2.3 },
    hill: { top: [.5, .9], bot: [.12, .2], e: 2.15 },
    loaf: { top: [.24, .8], bot: [.09, .28], e: 2.3 },
    tube: { top: [.5, .5, 1], bot: [.34, .26, 1], e: 2.15 },
    bean: { top: [.5, .5], bot: [.42, .34], e: 2.1, bend: .1 },
    pear: { top: [.5, .56], bot: [.46, .34], e: 2.1, taper: .34 },
    egg: { top: [.5, .62], bot: [.5, .38], e: 2.05 },
    ball: { top: [.5, .5], bot: [.5, .5], e: 2.05 },
    drop: { top: [.5, .8], bot: [.44, .24], e: 1.9, taper: .2 },
    block: { top: [.3, .3, 1], bot: [.2, .2, 1], e: 2.5 },
    brick: { top: [.34, .5], bot: [.22, .3], e: 2.6 },
    toad: { top: [.44, .74], bot: [.2, .34], e: 2.2, taper: -.02 }
  };
  const RX = new Float64Array(128), RY = new Float64Array(128), X = new Float64Array(128), Y = new Float64Array(128), TX = new Float64Array(128), TY = new Float64Array(128), D = new Float64Array(128);
  let N = 0;
  const put = (x, y) => { if (N && abs(x - RX[N - 1]) + abs(y - RY[N - 1]) < .6) return; RX[N] = x; RY[N++] = y; };
  const STEPS = 6, COS = {}, table = e => COS[e] ||= Array.from({ length: STEPS + 1 }, (_, i) => { const a = i / STEPS * Math.PI / 2; return [Math.pow(Math.max(0, Math.cos(a)), 2 / e), Math.pow(Math.max(0, Math.sin(a)), 2 / e)]; });
  /** Writes the resting outline of a form into RX, RY. */
  function outline(f, w, h) {
    N = 0;
    const t = table(f.e), hw = w / 2;
    let ax = Math.min(hw, f.top[0] * w), ay = f.top[2] ? f.top[1] * w : f.top[1] * h, bx = Math.min(hw, f.bot[0] * w), by = f.bot[2] ? f.bot[1] * w : f.bot[1] * h;
    if (ay + by > h) { const s = h / (ay + by); ay *= s; by *= s; }
    const side = h - ay - by, flat = w - 2 * ax, base = w - 2 * bx;
    for (let i = 0; i <= STEPS; i++) put(-hw + bx - bx * t[i][1], by - by * t[i][0]);
    for (let i = 1; i < 5; i++) put(-hw, by + side * i / 5);
    for (let i = 0; i <= STEPS; i++) put(-hw + ax - ax * t[i][0], h - ay + ay * t[i][1]);
    for (let i = 1; i < 5; i++) put(-hw + ax + flat * i / 5, h);
    for (let i = STEPS; i >= 0; i--) put(hw - ax + ax * t[i][0], h - ay + ay * t[i][1]);
    for (let i = 4; i > 0; i--) put(hw, by + side * i / 5);
    for (let i = STEPS; i >= 0; i--) put(hw - bx + bx * t[i][1], by - by * t[i][0]);
    for (let i = 4; i > 0; i--) put(-hw + bx + base * i / 5, 0);
    if (abs(RX[N - 1] - RX[0]) + abs(RY[N - 1] - RY[0]) < .6) N--;
  }
  /** Joins X, Y into one closed smooth line. */
  function curve(ctx) {
    for (let i = 0; i < N; i++) { const j = i + 1 === N ? 0 : i + 1; D[i] = Math.hypot(X[j] - X[i], Y[j] - Y[i]) || .001; }
    for (let i = 0; i < N; i++) {
      const p = i ? i - 1 : N - 1, n = i + 1 === N ? 0 : i + 1, a = D[p], b = D[i];
      let x = (X[i] - X[p]) / a * b + (X[n] - X[i]) / b * a, y = (Y[i] - Y[p]) / a * b + (Y[n] - Y[i]) / b * a; const l = Math.hypot(x, y) || 1;
      TX[i] = x / l; TY[i] = y / l;
    }
    ctx.moveTo(X[0], Y[0]);
    for (let i = 0; i < N; i++) { const j = i + 1 === N ? 0 : i + 1, d = D[i] / 3; ctx.bezierCurveTo(X[i] + TX[i] * d, Y[i] + TY[i] * d, X[j] - TX[j] * d, Y[j] - TY[j] * d, X[j], Y[j]); }
    ctx.closePath();
  }

  /* ---- one creature ---- */
  let serial = 1;
  C.Critter = class {
    constructor(o = {}) {
      this.id = serial++; const rnd = this.rnd = K.random((o.seed || this.id * 7919) | 0);
      Object.assign(this, { form: 'egg', x: 0, y: 0, w: 100, h: 100, color: '#FF5A2B', shade: '#D63E12', pale: null, fold: 7, light: -1, feet: null, eyes: null, face: null, mouthAt: null, temper: 1, sleep: 0, mood: 'calm', alpha: 1 }, o);
      this.eyes = { r: 13, ratio: 1.1, gap: .2, y: .66, off: 0, uneven: .06, pupil: .5, tilt: 0, lid: .12, slope: 0, socket: 0, ...o.eyes };
      const big = clamp(Math.max(this.w, this.h) / 140, .4, 2.6), k = 260 / Math.pow(big, .75);
      this.st = new Spring(0, k, 2 * Math.sqrt(k) * .34);        // stretch: above 0 taller, below 0 flatter
      this.ln = new Spring(0, k * .55, 2 * Math.sqrt(k * .55) * .3); // lean, in parts of the height
      this.by = new Spring(0, k * .8, 2 * Math.sqrt(k * .8) * .4);  // belly
      this.rot = new Spring(0, 70, 5);
      this.gx = new Spring(0, 1500, 62); this.gy = new Spring(0, 1500, 62);   // where it looks, -1 to 1
      this.lid = new Spring(this.eyes.lid, 340, 30); this.low = new Spring(0, 420, 32); this.slope = new Spring(this.eyes.slope, 200, 24);
      this.pop = new Spring(1, 420, 17); this.pup = new Spring(1, 260, 24); this.joy = new Spring(0, 520, 36);
      this.mo = new Spring(0, 380, 22); this.sm = new Spring(.35, 200, 20); this.mw = new Spring(1, 300, 20); // mouth: open, smile, width
      this.dent = { x: 0, y: 0, d: new Spring(0, 520, 26) };
      this.air = 0; this.va = 0; this.held = null; this.hx = new Spring(0, 300, 22); this.hy = new Spring(0, 300, 22);
      this.phase = rnd() * TAU; this.breath = o.breath ?? .016; this.rate = (o.rate || .27) * (.85 + rnd() * .3);
      this.blinkIn = 1 + rnd() * 4; this.blinkT = -1; this.twice = false; this.lookIn = rnd() * 2; this.lookX = 0; this.lookY = 0; this.focus = null; this.focusT = 0;
      this.habitIn = 3 + rnd() * 9; this.pleasedT = 0; this.scaredT = 0; this.dazedT = 0; this.yawnT = 0; this.wob = 0; this.shiver = 0; this.sx = this.sy = 1; this.shX = this.wobA = 0;
      this.acting = 0;
    }

    /* ---- what can happen to it ---- */
    /** Looks at a point on the screen for a while. */
    lookAt(x, y, secs = .8) { this.focus = { x, y }; this.focusT = secs; return this; }
    poke(power = 1) { this.st.kick(-3.2 * power); this.by.kick(1.2 * power); this.acting = .3; return this; }
    hop(v = 1, sound = true) { if (this.air > 0 || this.held) return this; this.st.kick(-2.6 * v); this.hopIn = .085; this.hopV = 240 * v * Math.sqrt(clamp(this.h / 90, .5, 2.2)); this.acting = .8; return this; }
    gulp() { this.mo.to = 0; this.mo.kick(-6); this.st.kick(3.4); this.by.kick(5); this.pop.kick(2); this.acting = .5; return this; }
    please(secs = 1) { this.pleasedT = secs; this.pop.kick(2.4); return this; }
    startle(power = 1) { this.scaredT = .55 * power + .2; this.pop.kick(5 * power); this.st.kick(2.6 * power); this.blinkIn = .7 + this.rnd(); this.acting = .4; return this; }
    yawn() { this.yawnT = 1.5; this.acting = 1.5; return this; }
    shuffle() { this.ln.kick(this.rnd() < .5 ? 1.5 : -1.5); this.st.kick(-.8); this.acting = .6; return this; }
    blink(twice = false) { this.blinkT = 0; this.twice = twice; return this; }
    wake() { this.sleep = 0; this.startle(.6); return this; }
    /** Its own small habit when nothing else goes on. */
    habit(neighbour) {
      const r = this.rnd(); this.habitIn = 6 + this.rnd() * 8; this.acting = .6;
      if (this.sleep > .8) { this.st.kick(.5); this.by.kick(.4); return 'sigh'; }
      if (neighbour && r < .34) { const p = neighbour.eyeSpot(); this.lookAt(p.x, p.y, 1.1); this.ln.kick(clamp((p.x - this.x) / 200, -.5, .5)); return 'look'; }
      if (r < .5) { this.yawn(); return 'yawn'; }
      if (r < .74) { this.shuffle(); return 'shuffle'; }
      this.hop(.45 * this.temper); return 'hop';
    }
    grab(x, y) { this.held = { x, y, dx: this.x - x, dy: this.y - y }; this.hx.set(0); this.hy.set(0); this.startle(.7); return this; }
    carry(x, y) { if (this.held) { this.hx.to = x - this.held.x; this.hy.to = y - this.held.y; } }
    drop() { if (!this.held) return; this.air = Math.max(0, -this.hy.x); this.va = clamp(-this.hy.v, -600, 600); this.held = null; this.falling = true; this.hy.set(0); this.hx.to = 0; }

    /* ---- time ---- */
    step(dt, near) {
      const rnd = this.rnd, calm = K.calm, asleep = this.sleep;
      this.phase += dt * TAU * this.rate * (asleep > .5 ? .55 : 1) * (1 + .25 * Math.sin(this.phase * .37 + this.id));
      if (this.phase > 1e4) this.phase -= TAU * 1000;
      if (this.acting > 0) this.acting -= dt;
      /* jumping and falling */
      if (this.hopIn > 0 && (this.hopIn -= dt) <= 0) { this.va = this.hopV; this.air = .01; this.st.kick(4.4); this.falling = false; }
      if (this.held) {
        this.hx.step(dt); this.hy.step(dt); this.rot.to = this.heavy ? 0 : clamp(-this.hx.v / 1500, -.5, .5); this.ln.to = this.heavy ? clamp(this.hx.x / 700, -.2, .2) : 0; this.air = 0; this.st.to = .1 + clamp(abs(this.hy.v) / 5000, 0, .1);
      } else {
        this.rot.to = 0; this.st.to = 0; this.ln.to = 0; if (!this.hx.still) this.hx.step(dt);
        if (this.air > 0) {
          this.va -= 2100 * dt; this.air += this.va * dt; this.st.x = lerp(this.st.x, clamp(abs(this.va) / 2600, 0, .16), 1 - Math.exp(-dt * 14));
          if (this.air <= 0) { const v = -this.va; this.air = 0; this.va = 0; this.st.kick(-clamp(v / 110, .8, 9)); this.by.kick(clamp(v / 260, .2, 3)); if (this.falling) { this.dazedT = .9; this.blink(true); } this.landed?.(v, this.falling); this.falling = false; }
        }
      }
      this.st.step(dt); this.ln.step(dt); this.by.step(dt); this.rot.step(dt); this.dent.d.step(dt);
      this.st.x = clamp(this.st.x, -.5, .6);
      /* where it looks */
      if (this.focusT > 0 && (this.focusT -= dt) <= 0) this.focus = null;
      const p = C.finger, watch = asleep > .8 ? null : p && p.down && !this.blind ? p : this.focus || (near && !this.blind ? near : null);
      if (this.dazedT > 0) { this.dazedT -= dt; const a = this.dazedT * 15; this.gx.to = Math.cos(a) * .7; this.gy.to = Math.sin(a) * .7; this.aim = null; }
      else if (watch) { this.aim = watch; this.lookIn = .5 + rnd(); }
      else {
        this.aim = null;
        if ((this.lookIn -= dt) <= 0) {
          this.lookIn = rnd() < .3 ? .25 + rnd() * .5 : .8 + rnd() * 2.4 / this.temper;
          if (rnd() < .4) { this.lookX = rnd() * .2 - .1; this.lookY = .1; } else { const a = rnd() * TAU; this.lookX = Math.cos(a) * (.4 + rnd() * .5); this.lookY = Math.sin(a) * .42 + .08; if (abs(this.lookX) > .6 && rnd() < .35) this.blinkIn = Math.min(this.blinkIn, .02); }
        }
        this.gx.to = this.lookX; this.gy.to = this.lookY;
      }
      this.gx.step(dt); this.gy.step(dt);
      /* lids and mood */
      const base = C.drowsy && !watch && this.scaredT <= 0 ? this.eyes.lid + (1 - this.eyes.lid) * C.drowsy : this.eyes.lid; let lid = lerp(base, 1, asleep), low = 0, slope = this.eyes.slope, joy = 0, pup = 1, mo = this.wantMouth || 0;
      if (this.tired) { lid = Math.max(lid, lerp(this.eyes.lid, .62, this.tired)); slope -= .3 * this.tired; }
      if (this.scaredT > 0) { this.scaredT -= dt; lid = Math.min(lid, asleep > .8 ? .5 : 0); pup = .62; }
      if (this.pleasedT > 0) { this.pleasedT -= dt; joy = 1; low = .5; }
      if (this.yawnT > 0) { this.yawnT -= dt; const u = 1 - this.yawnT / 1.5, y = Math.sin(clamp(u * 1.15) * Math.PI); lid = Math.max(lid, y * .96); mo = Math.max(mo, y); this.st.to = y * .09; if (this.yawnT <= 0) this.st.to = 0; }
      if (this.strain) { lid = Math.max(lid, .34 * this.strain); low = Math.max(low, .3 * this.strain); slope += .35 * this.strain; }
      this.lid.to = lid; this.low.to = low; this.slope.to = slope; this.joy.to = joy; this.pup.to = pup * (this.pupBase || 1); this.mo.to = mo; this.pop.to = this.popTo || 1;
      this.lid.step(dt); this.low.step(dt); this.slope.step(dt); this.joy.step(dt); this.pup.step(dt); this.pop.step(dt); this.mo.step(dt); this.sm.step(dt); this.mw.step(dt);
      if (this.blinkT >= 0) { this.blinkT += dt; if (this.blinkT > .25) { if (this.twice) { this.twice = false; this.blinkT = 0; } else { this.blinkT = -1; this.blinkIn = (1.2 + rnd() * 4.6) / this.temper; } } }
      else if ((this.blinkIn -= dt) <= 0 && asleep < .8) this.blink(rnd() < 1 / 7);
      /* the shape for this frame */
      const br = calm ? 0 : Math.sin(this.phase) * this.breath * (asleep > .5 ? 1.7 : 1);
      this.sy = clamp((1 + this.st.x) * (1 + br), .4, 1.7); this.sx = Math.pow(this.sy, -.78);
      this.shX = this.shiver && !calm ? Math.sin(this.phase * 61) * this.shiver : 0;
      if (this.wob && !calm) this.wobA = Math.sin(this.phase * 9.5) * this.wob; else this.wobA = 0;
    }
    get busy() { return this.acting > 0 || this.held || this.air > 0 || !this.st.still && abs(this.st.v) > .05 || abs(this.ln.v) > .05 || abs(this.by.v) > .05 || this.pleasedT > 0 || abs(this.pop.v) > .1 || this.wob > 0 || this.shiver > 0; }

    /* ---- from body to screen ---- */
    at(x, y) {
      const u = y / this.h, k = clamp(u, 0, 1.4), f = FORMS[this.form] || this.form;
      let q = x * this.sx * (1 + (this.by.x + (this.full || 0)) * 3.4 * k * Math.max(0, 1 - k) * .3);
      if (f.taper) q *= 1 - f.taper * k * k * (3 - 2 * Math.min(1, k)) * .7;
      q += (this.ln.x + this.wobA + (this.leanTo || 0)) * this.h * Math.pow(k, 1.45) + this.shX;
      if (f.bend) q += Math.sin(k * Math.PI) * f.bend * this.w * (this.light < 0 ? 1 : -1);
      let r = y * this.sy; const d = this.dent.d.x;
      if (d > .01 || d < -.01) { const a = x - this.dent.x, b = y - this.dent.y, g = Math.exp(-(a * a + b * b) / (2 * 34 * 34)) * d, l = Math.hypot(x, y - this.h * .4) || 1; q -= x / l * g; r -= (y - this.h * .4) / l * g; }
      if (this.rot.x) { const s = Math.sin(this.rot.x), c = Math.cos(this.rot.x), top = this.h, yy = r - top; [q, r] = [q * c - yy * s, top + q * s + yy * c]; }
      this.ox = this.x + this.hx.x + q; this.oy = this.y + this.hy.x - this.air - r;
      return this;
    }
    path(ctx, inset = 0) {
      const f = FORMS[this.form] || this.form, w = this.w, h = this.h; outline(f, w, h);
      if (inset) { const kx = 1 - inset / w, ky = 1 - inset * .9 / h, ax = this.light * .45 * w, ay = h * .99; for (let i = 0; i < N; i++) { const x = ax + (RX[i] - ax) * kx, y = ay + (RY[i] - ay) * ky; this.at(x, y); X[i] = this.ox; Y[i] = this.oy; } }
      else for (let i = 0; i < N; i++) { this.at(RX[i], RY[i]); X[i] = this.ox; Y[i] = this.oy; }
      curve(ctx);
    }
    /** Middle between the eyes, on the screen. */
    eyeSpot() { const e = this.eyes; this.at((e.off || 0) * this.w, e.y * this.h); return { x: this.ox, y: this.oy }; }
    /** Puts the drawing pen into the body at a height (0 to 1) so that figures lean and squash a little with it. */
    pen(ctx, u, x = 0) {
      this.at(x, u * this.h); const X0 = this.ox, Y0 = this.oy; this.at(x, u * this.h + 10); const shear = clamp((this.ox - X0) / 10, -.3, .3);
      ctx.transform(1 + (this.sx - 1) * .5, 0, -shear * .6, 1 + (this.sy - 1) * .5, X0, Y0);
    }

    /* ---- drawing ---- */
    shadow(ctx, color) {
      const lift = this.air + Math.max(0, -this.hy.x), k = clamp(1 - lift / 260, .35, 1), w = this.w * this.sx * .5 * k;
      ctx.fillStyle = color; ctx.beginPath(); ctx.ellipse(this.x + this.hx.x + w * .16 * -this.light, this.y + (this.floor || 0), w * 1.08, Math.max(3, Math.min(this.w * .055, 15)) * k, 0, 0, TAU); ctx.fill();
    }
    drawFeet(ctx) {
      const f = this.feet; if (!f) return;
      const r = f.r || this.w * .1, g = (f.gap || .2) * this.w * this.sx; ctx.fillStyle = f.color || this.shade; ctx.beginPath();
      for (const s of [-1, 1]) { const tap = f.tap && s === 1 ? Math.max(0, Math.sin(this.phase * 11)) * r * .7 : 0, y = this.y + this.hy.x - this.air; ctx.moveTo(this.x + this.hx.x + s * g + r * 1.35, y); ctx.ellipse(this.x + this.hx.x + s * g + r * .15 * -this.light, y - r * .3 - tap, r * 1.3, r * .85, tap ? -.25 : 0, 0, TAU); }
      ctx.fill();
    }
    draw(ctx, skin) {
      if (this.alpha <= 0) return; if (this.alpha < 1) ctx.globalAlpha = this.alpha;
      if (this.feet) this.drawFeet(ctx);
      if (this.eyes.socket) this.sockets(ctx);
      if (this.fold) { ctx.fillStyle = this.shade; ctx.beginPath(); this.path(ctx); ctx.fill(); ctx.fillStyle = this.color; ctx.beginPath(); this.path(ctx, this.fold); ctx.fill(); }
      else { ctx.fillStyle = this.color; ctx.beginPath(); this.path(ctx); ctx.fill(); }
      if (skin) skin(ctx, this);
      if (this.mouthAt) this.drawMouth(ctx);
      if (!this.noEyes) this.drawEyes(ctx);
      if (this.alpha < 1) ctx.globalAlpha = 1;
    }
    eyeXY(s) {
      const e = this.eyes, r = e.r * (1 + s * e.uneven); this.at(((e.off || 0) + s * e.gap) * this.w, e.y * this.h + s * e.tilt * e.r);
      return r;
    }
    sockets(ctx) {
      ctx.fillStyle = this.color; const e = this.eyes; ctx.beginPath();
      for (const s of [-1, 1]) { const r = this.eyeXY(s) * this.pop.x * (1 + e.socket); ctx.moveTo(this.ox + r, this.oy); ctx.ellipse(this.ox, this.oy + r * .1, r, r * e.ratio, 0, 0, TAU); }
      ctx.fill();
    }
    drawEyes(ctx) {
      const e = this.eyes, b = this.blinkT, bl = b < 0 ? 0 : b < .08 ? b / .08 : b < .11 ? 1 : 1 - clamp((b - .11) / .13), lid = clamp(Math.max(this.lid.x, bl * .98), 0, 1), lidColor = e.lidColor || mix(this.color, this.shade, .42), line = e.line || this.shade;
      const sq = clamp(1 + (this.sy - 1) * .45, .8, 1.25);
      for (const s of [-1, 1]) {
        const r = this.eyeXY(s) * clamp(this.pop.x, .6, 1.5), x = this.ox, y = this.oy; let gx = this.gx.x, gy = this.gy.x;
        if (this.aim) { const dx = this.aim.x - x, dy = this.aim.y - y, d = Math.hypot(dx, dy) || 1, m = Math.min(1, d / (r * 2.2)); if (s < 0) { this.gx.to = dx / d * m; this.gy.to = dy / d * m; } else { gx += (dx / d * m - this.gx.to) * .8; gy += (dy / d * m - this.gy.to) * .8; } }
        C.eye(ctx, x, y, r * (2 - sq), r * e.ratio * sq, { lid, low: this.low.x, slope: this.slope.x * s, gx, gy, pr: e.pupil * r * this.pup.x, joy: this.joy.x, lidColor, line, white: e.white || '#FFFFFF', ink: C.INK, dizzy: this.dizzy, t: this.phase });
      }
    }
    drawMouth(ctx) {
      const m = this.mouthAt; this.at((m.x || 0) * this.w, m.y * this.h);
      C.mouth(ctx, this.ox, this.oy, m.w * this.w * this.mw.x, clamp(this.mo.x, 0, 1.3) * (m.h || .3) * this.w, this.sm.x, m);
    }
  };

  /* ---- an eye ---- */
  C.eye = (ctx, x, y, rx, ry, o) => {
    if (rx < .5) return;
    const joy = clamp(o.joy, 0, 1);
    ctx.save(); ctx.translate(x, y);
    if (joy > .55) {
      const k = (joy - .55) / .45, up = ry * lerp(.2, .72, k);
      ctx.strokeStyle = o.ink; ctx.lineWidth = Math.max(2.2, rx * .36); ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(-rx * .74, ry * .22); ctx.bezierCurveTo(-rx * .6, -up, rx * .6, -up, rx * .74, ry * .22); ctx.stroke(); ctx.restore(); return;
    }
    const low = Math.max(o.low, joy * .9), lid = o.lid;
    if (lid > .93 || lid + low > 1.02) { // closed: the lid and the line where it meets
      ctx.fillStyle = o.lidColor; ctx.beginPath(); ctx.ellipse(0, 0, rx, ry, 0, 0, TAU); ctx.fill();
      ctx.strokeStyle = o.ink; ctx.lineWidth = Math.max(1.8, rx * .15); ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(-rx * .84, ry * (.26 + o.slope * .3)); ctx.bezierCurveTo(-rx * .5, ry * .86, rx * .5, ry * .86, rx * .84, ry * (.26 - o.slope * .3)); ctx.stroke(); ctx.restore(); return;
    }
    const covered = lid > .005 || low > .005, m = -ry + 2 * ry * lid, a = m + o.slope * rx * .8, b = m - o.slope * rx * .8, bow = (lid - .32) * ry * .8, n = ry - 2 * ry * low * .8;
    ctx.beginPath(); ctx.ellipse(0, 0, rx, ry, 0, 0, TAU); ctx.fillStyle = covered ? o.lidColor : o.white; ctx.fill(); ctx.clip();
    if (covered) { // only the open part is white, so no light rim shows along the lid
      ctx.fillStyle = o.white; ctx.beginPath(); ctx.moveTo(-rx - 2, a - bow * .5); ctx.quadraticCurveTo(0, (a + b) / 2 + bow, rx + 2, b - bow * .5); ctx.lineTo(rx + 2, n + (low > .005 ? ry * .5 : 3)); ctx.quadraticCurveTo(0, n - (low > .005 ? ry * .45 : -9), -rx - 2, n + (low > .005 ? ry * .5 : 3)); ctx.fill();
    }
    const pr = Math.min(o.pr, rx * .92), px = o.gx * Math.max(1, rx - pr * .82), py = o.gy * Math.max(1, ry - pr * .82);
    if (o.dizzy) {
      ctx.strokeStyle = o.ink; ctx.lineWidth = Math.max(1.8, rx * .15); ctx.lineCap = 'round'; ctx.lineJoin = 'round'; ctx.beginPath(); const a0 = o.t * 3;
      for (let i = 0; i <= 44; i++) { const q = a0 + i * .3, r = rx * .05 + i * rx * .0165; i ? ctx.lineTo(Math.cos(q) * r, Math.sin(q) * r) : ctx.moveTo(Math.cos(q) * r, Math.sin(q) * r); } ctx.stroke();
    } else {
      ctx.fillStyle = o.ink; ctx.beginPath(); ctx.arc(px, py, pr, 0, TAU); ctx.fill();
      ctx.fillStyle = '#FFFFFF'; ctx.beginPath(); ctx.arc(px + pr * .36, py - pr * .4, Math.max(1, pr * .23), 0, TAU); ctx.fill();
    }
    if (lid > .005) { ctx.fillStyle = o.lidColor; ctx.beginPath(); ctx.moveTo(-rx - 2, -ry - 3); ctx.lineTo(-rx - 2, a - bow * .5); ctx.quadraticCurveTo(0, (a + b) / 2 + bow, rx + 2, b - bow * .5); ctx.lineTo(rx + 2, -ry - 3); ctx.fill(); }
    if (low > .005) { ctx.fillStyle = o.lidColor; ctx.beginPath(); ctx.moveTo(-rx - 2, ry + 3); ctx.lineTo(-rx - 2, n + ry * .5); ctx.quadraticCurveTo(0, n - ry * .45, rx + 2, n + ry * .5); ctx.lineTo(rx + 2, ry + 3); ctx.fill(); }
    ctx.restore();
  };

  /* ---- a mouth: a line when shut, a dark hole with a tongue when open ---- */
  C.mouth = (ctx, x, y, w, open, smile, m = {}) => {
    const c = smile * w * .2;
    if (open < 2) { ctx.strokeStyle = m.line || C.INK; ctx.lineWidth = m.thick || Math.max(2, w * .09); ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(x - w / 2, y - c * .5); ctx.quadraticCurveTo(x, y + c * 1.5, x + w / 2, y - c * .5); ctx.stroke(); return; }
    const top = y - open * (m.up ?? .28), bottom = y + open * .72;
    ctx.save(); ctx.fillStyle = m.inside || C.INK; ctx.beginPath(); ctx.moveTo(x - w / 2, y - c * .5);
    ctx.bezierCurveTo(x - w * .46, top - c * .1, x + w * .46, top - c * .1, x + w / 2, y - c * .5);
    ctx.bezierCurveTo(x + w * .52, bottom + c * .4, x - w * .52, bottom + c * .4, x - w / 2, y - c * .5); ctx.fill();
    if (m.tongue && open > 6) { ctx.clip(); ctx.fillStyle = m.tongue; ctx.beginPath(); ctx.ellipse(x + w * .04, bottom + open * .1, w * .36, open * .42, 0, 0, TAU); ctx.fill(); }
    ctx.restore();
  };
})();
