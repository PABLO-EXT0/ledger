/* Jelly: parts that several scenes use. Goo is a small live piece of gel on its own little canvas: 28 masses, one body. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, A = J.app, N = J.N, { clamp } = K, SQ = Math.sqrt(2 * Math.PI);

  /** Keeps the children of box in step with items: make(item) once for a key, tell(el, item, i) every time. */
  J.list = (box, items, key, make, tell) => {
    const old = new Map(); for (const el of [...box.children]) if (el._k !== undefined) old.set(el._k, el);
    let at = [...box.children].find(e => e._k !== undefined) || null; const seen = [];
    items.forEach((it, i) => { const k = String(key(it)); let el = old.get(k); if (el) old.delete(k); else { el = make(it, i); el._k = k; } seen.push(el); tell?.(el, it, i); });
    for (const el of old.values()) { if (at === el) at = null; el.remove(); }
    const now = [...box.children].filter(e => e._k !== undefined); if (now.length !== seen.length || now.some((e, i) => e !== seen[i])) for (const el of seen) box.append(el);
  };
  J.make = (html) => { const t = document.createElement('template'); t.innerHTML = html.trim(); return t.content.firstElementChild; };

  /** A small number of gel as an element. skin is a function; text is said aloud by what it stands beside. */
  J.fig = (el, text, h, o = {}) => {
    const skin = o.skin ? o.skin() : J.skinOn('gel', o.area || A.look.area), c = J.figures({ text, h, w: o.w || 999, skin, max: o.max ?? 0.3 }), d = J.DPR(); if (el._fig === c) return el; const grew = el._fig && el._figText !== text; el._fig = c; el._figText = text;
    let k = el._c; if (!k) { k = el._c = document.createElement('canvas'); k.className = 'fig'; k.setAttribute('aria-hidden', 'true'); el.prepend(k); }
    k.width = c.width; k.height = c.height; k.style.cssText = `width:${c.width / d}px;height:${c.height / d}px;margin:${-c.pad}px`; k.getContext('2d').drawImage(c, 0, 0); if (grew) J.squash(el, 9); return el;
  };

  /* ---- Goo ---- */
  const live = new Set(), H = 1 / 120;
  J.Goo = class {
    /** w, h: room in pixels; R: radius of a strand; pad: extra room round it. */
    constructor(el, { w, h, R, pad = 10, k = 260, d = 17, skin }) {
      Object.assign(this, { w, h, R, pad, k, d, skin, el }); this.p = new Float32Array(N * 3); this.v = new Float32Array(N * 2); this.g = new Float32Array(N * 3); this.wait = new Float32Array(N); this.kk = Float32Array.from({ length: N }, () => 0.8 + Math.random() * 0.4);
      this.blank = true; if (!el) { this.of = true; return; } const c = this.c = document.createElement('canvas'); c.className = 'goo'; c.setAttribute('aria-hidden', 'true'); c.style.cssText = `left:${-pad}px;top:${-pad}px;width:${w + pad * 2}px;height:${h + pad * 2}px`; el.append(c); this.blank = true;
    }
    /** Where the masses belong: fn(i) gives [x, y, weight, wait in ms]; weight 1 / 28 each makes one round drop of radius R. */
    aim(fn, jump) { for (let i = 0; i < N; i++) { const [x, y, w, t = 0] = fn(i, i / (N - 1)); this.g[i * 3] = x; this.g[i * 3 + 1] = y; this.g[i * 3 + 2] = w; this.wait[i] = jump || K.calm ? 0 : t / 1000; } if (jump || K.calm || this.blank) { this.p.set(this.g); this.v.fill(0); this.wait.fill(0); this.blank = false; } this.wake(); }
    kick(vx, vy, near) { for (let i = 0; i < N; i++) { const c = near ? near(this.p[i * 3], this.p[i * 3 + 1]) : 1; this.v[i * 2] += vx * c; this.v[i * 2 + 1] += vy * c; } this.wake(); }
    wake() { this.quiet = 0; if (!this.of) live.add(this); }
    step(dt) {
      const { p, v, g, k, kk } = this, n = Math.max(1, Math.min(6, Math.round(dt / H))), h = dt / n, damp = Math.exp(-this.d * h); let most = 0;
      for (let s = 0; s < n; s++) for (let i = 0; i < N; i++) {
        if (this.wait[i] > 0) { this.wait[i] -= h; most = 9; continue; } const a = i * 3, b = i * 2, ux = g[a] - p[a], uy = g[a + 1] - p[a + 1];
        v[b] = (v[b] + ux * k * kk[i] * h) * damp; v[b + 1] = (v[b + 1] + (uy * k * kk[i] + (this.fall || 0) * (Math.abs(uy) > 2 ? 1 : 0)) * h) * damp; p[a] += v[b] * h; p[a + 1] += v[b + 1] * h; p[a + 2] += (g[a + 2] - p[a + 2]) * Math.min(1, 14 * h);
        most = Math.max(most, Math.abs(ux) + Math.abs(uy) + (Math.abs(v[b]) + Math.abs(v[b + 1])) * 0.03);
      }
      const more = this.under?.step(dt); this.quiet = most < 0.12 ? this.quiet + dt : 0; return this.quiet < 0.1 || !!more;
    }
    /** Comes to rest at once. */
    settle() { this.p.set(this.g); this.v.fill(0); this.wait.fill(0); this.end?.(); this.under?.settle(); }
    /** What there is to draw, or nothing. */
    body() {
      const { w, h, pad, R } = this, W = w + pad * 2, HH = h + pad * 2, S = R * 10, skin = this.skin(); if (!skin || (this.el && !this.el.isConnected)) return null; const P = this.P ||= new Float32Array(N * 3);
      for (let i = 0; i < N; i++) { P[i * 3] = this.p[i * 3] / S; P[i * 3 + 1] = this.p[i * 3 + 1] / S; P[i * 3 + 2] = this.p[i * 3 + 2]; }
      return { goo: this, W, H: HH, g: { pts: P, r: 0.1, m: [S, 0, 0, S], x: pad, y: pad, skin, tight: true, bubbles: this.bubbles }, under: this.under?.body().g };
    }
  };
  /** Draws many small bodies in one go on the workshop canvas and then hands each its picture. */
  function pour(list) {
    if (!list.length) return; const d = J.DPR(), into = b => { const c = b.goo.c, X = Math.ceil(b.W * d), Y = Math.ceil(b.H * d); if (c.width !== X || c.height !== Y) { c.width = X; c.height = Y; } const x = c.getContext('2d'); x.clearRect(0, 0, X, Y); return x; };
    if (!J.workshop()) { for (const b of list) J.onto(b.W, b.H, s => { s.draw(b.g, 'shade'); s.draw(b.g, 'body'); }, into(b)); return; }
    let x = 0, y = 0, row = 0; const wide = 1200 / d; for (const b of list) { if (x + b.W > wide) { x = 0; y += row + 1; row = 0; } b.x = Math.ceil(x * d) / d; b.y = Math.ceil(y * d) / d; x = b.x + b.W + 1; row = Math.max(row, b.H); }
    J.sheet(wide, y + row, (s, gl, H) => { gl.enable(gl.SCISSOR_TEST); for (const b of list) { gl.scissor(Math.round(b.x * d), H - Math.round((b.y + b.H) * d), Math.ceil(b.W * d), Math.ceil(b.H * d)); const all = b.under ? [b.under, b.g] : [b.g]; for (const g of all) { g.x += b.x; g.y += b.y; s.draw(g, 'shade'); } for (const g of all) s.draw(g, 'body'); } gl.disable(gl.SCISSOR_TEST); });
    const from = J.workshop().canvas; for (const b of list) { const X = Math.ceil(b.W * d), Y = Math.ceil(b.H * d); into(b).drawImage(from, Math.round(b.x * d), Math.round(b.y * d), X, Y, 0, 0, X, Y); }
  }
  /** Runs all small gel that is awake. */
  J.runGoo = dt => { if (!live.size) return false; const list = [], now = A.scenes[A.scene]?.root; for (const g of live) { if (!g.el.isConnected) { live.delete(g); continue; } if (!now?.contains(g.el)) continue; const on = g.step(dt), b = g.body(); if (b) list.push(b); if (!on) live.delete(g); } pour(list); return list.length > 0; };
  /** Brings all small gel under root to rest and draws it once, out of sight. */
  J.stillGoo = root => { const list = []; for (const g of live) if (root.contains(g.el)) { g.settle(); const b = g.body(); if (b) list.push(b); live.delete(g); } pour(list); };
  /** Weight for each of n masses strung out over a length, so that they make an even strand of radius R. */
  J.strand = (length, n, R) => length / Math.max(1, n - 1) / (R / J.SOFT * SQ);

  /* ---- the switch: a blob that oozes through a narrow neck ---- */
  const W = 96, Hh = 50;
  J.toggle = (el, on, o = {}) => {
    let t = el._toggle; const area = () => o.area || A.look.area;
    if (!t) {
      el.classList.add('toggle'); el.setAttribute('role', 'switch'); t = el._toggle = { on: null };
      const well = document.createElement('span'); well.className = 'well'; el.append(well); J.dress(well, { kind: 'neck', mode: 'hollow', r: 0.3, bevel: 9, skin: () => { const l = J.look(A.look.area); return l._tray ||= { ...l.gel, shade: l.hollow.shade, lite: l.hollow.lite }; } });
      t.goo = new J.Goo(well, { w: W, h: Hh, R: 17.5, pad: 30, k: 300, d: 17, skin: () => J.blend(J.skinOn('mild', area()), J.skinOn('gel', area()), t.mix) }); t.mix = on ? 1 : 0; t.goo.bubbles = J.bubbles(K.random(o.seed || 3));
      t.goo.end = () => { t.mix = t.on ? 1 : 0; }; const step = t.goo.step.bind(t.goo); t.goo.step = dt => { t.mix += ((t.on ? 1 : 0) - t.mix) * Math.min(1, dt * 9); const more = step(dt); return more || Math.abs((t.on ? 1 : 0) - t.mix) > 0.01; };
    }
    el.setAttribute('aria-checked', on); if (t.on === on) { if (o.redraw) t.goo.wake(); return; } const first = t.on === null; t.on = on;
    const x = on ? W - Hh / 2 : Hh / 2; t.goo.aim((i, f) => [x + 5.5 * Math.sin(i * 2.4) * Math.sqrt(f), Hh / 2 - 1 + 5.5 * Math.cos(i * 2.4) * Math.sqrt(f), 1.16 / N, f * 120], first); if (!first) J.sound?.ooze(on);
  };
  J.redrawToggles = root => { for (const e of root.querySelectorAll('.toggle')) { e._toggle?.goo.wake(); const w = e.querySelector('.well'); if (w) J.redress(w); } };
})();
