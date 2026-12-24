/* Ledger, the "alive" mockups: small tools for movement, touch, sound and buzz. Nothing here draws. */
(() => {
  'use strict';
  const K = window.Kit = {};
  K.clamp = (v, a = 0, b = 1) => v < a ? a : v > b ? b : v;
  K.lerp = (a, b, t) => a + (b - a) * t;
  /** v from the range a..b to the range c..d, held inside it. */
  K.map = (v, a, b, c, d) => c + (d - c) * K.clamp((v - a) / (b - a));
  /** Numbers that look random and are the same every time for one seed. */
  K.random = seed => () => { seed = seed + 0x6D2B79F5 | 0; let t = Math.imul(seed ^ seed >>> 15, 1 | seed); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 4294967296; };
  const rgb = c => { const n = parseInt(c.slice(1), 16); return [n >> 16, n >> 8 & 255, n & 255]; };
  /** A colour t of the way from a to b, both #rrggbb. */
  K.mix = (a, b, t) => { const x = rgb(a), y = rgb(b); return '#' + x.map((v, i) => Math.round(v + (y[i] - v) * K.clamp(t)).toString(16).padStart(2, '0')).join(''); };
  const calm = matchMedia('(prefers-reduced-motion: reduce)');
  /** True when the phone asks for less movement: keep the feedback, drop what moves on its own. */
  Object.defineProperty(K, 'calm', { get: () => calm.matches });

  /* ---- one loop for everything that moves ---- */
  const jobs = new Map(); let raf = 0, last = 0, held = false; const failed = new WeakSet();
  K.stats = { ms: 0 }; // time the page's own code takes per frame, smoothed
  function turn(now) {
    raf = 0;
    const dt = last ? Math.min(0.05, Math.max(0.001, (now - last) / 1000)) : 0.016, t0 = performance.now(); last = now;
    for (const fn of [...jobs.keys()]) try { if (fn(dt, now / 1000) === false) jobs.delete(fn); } catch (e) { if (!failed.has(fn)) { failed.add(fn); console.error(e); } }
    K.stats.ms += (performance.now() - t0 - K.stats.ms) * 0.05;
    wake();
  }
  function wake() { if (!raf && jobs.size && !held && !document.hidden) raf = requestAnimationFrame(turn); else if (held || document.hidden || !jobs.size) last = 0; }
  /** Calls fn(seconds since the last frame, seconds) every frame until it returns false or the returned function is called. */
  K.frames = fn => { jobs.set(fn, 1); wake(); return () => jobs.delete(fn); };
  /** Stands still while on is true (another mockup is in front). */
  K.hold = on => { held = on; if (on) cancelAnimationFrame(raf), raf = 0, last = 0; else wake(); };
  document.addEventListener('visibilitychange', wake);

  /** A value on a spring: k is how stiff, d how damped. d = 2 * sqrt(k) just stops; less than that overshoots. */
  K.Spring = class {
    constructor(x = 0, k = 220, d = 18) { this.x = this.to = x; this.v = 0; this.k = k; this.d = d; }
    step(dt) {
      const n = Math.ceil(dt / 0.006), h = dt / n;
      for (let i = 0; i < n; i++) { this.v += ((this.to - this.x) * this.k - this.v * this.d) * h; this.x += this.v * h; }
      if (Math.abs(this.v) < 1e-3 && Math.abs(this.to - this.x) < 1e-3) { this.x = this.to; this.v = 0; }
      return this.x;
    }
    kick(v) { this.v += v; return this; }
    set(x) { this.x = this.to = x; this.v = 0; return this; }
    get still() { return this.v === 0 && this.x === this.to; }
  };

  /* ---- touch ---- */
  /**
   * Follows one finger on el. Each handler gets { x, y, dx, dy, vx, vy, id, target, event }: x and y inside el in CSS pixels,
   * dx and dy since it went down, vx and vy in pixels a second. tap: lifted without moving. hold: still down after holdMs.
   * axis 'x' or 'y' keeps only that direction for el and leaves the other to scrolling; without it el takes both.
   */
  K.drag = (el, { down, move, up, tap, hold, holdMs = 420, slop = 9, axis } = {}) => {
    el.style.touchAction = axis === 'x' ? 'pan-y' : axis === 'y' ? 'pan-x' : 'none';
    let p = null, timer = 0;
    const read = e => {
      const r = el.getBoundingClientRect(), sx = el.offsetWidth ? r.width / el.offsetWidth : 1, sy = el.offsetHeight ? r.height / el.offsetHeight : 1, t = performance.now();
      const x = (e.clientX - r.left) / (sx || 1), y = (e.clientY - r.top) / (sy || 1), dt = Math.max(1, t - p.t) / 1000;
      if (t > p.t) { p.vx += ((x - p.x) / dt - p.vx) * 0.5; p.vy += ((y - p.y) / dt - p.vy) * 0.5; }
      p.x = x; p.y = y; p.t = t;
      return { x, y, dx: x - p.x0, dy: y - p.y0, vx: p.vx, vy: p.vy, id: e.pointerId, target: p.target, event: e };
    };
    const onDown = e => {
      if (p || e.button > 0) return;
      p = { id: e.pointerId, x: 0, y: 0, vx: 0, vy: 0, t: performance.now(), moved: false, held: false, target: e.target, x0: 0, y0: 0 };
      const q = read(e); p.x0 = q.x; p.y0 = q.y; p.vx = p.vy = 0; q.dx = q.dy = q.vx = q.vy = 0;
      if (down?.(q) === false) { p = null; return; }
      if (hold) timer = setTimeout(() => { if (p && !p.moved) { p.held = true; hold({ ...q, x: p.x, y: p.y }); } }, holdMs);
    };
    const onMove = e => {
      if (!p || e.pointerId !== p.id) return;
      const q = read(e);
      if (!p.moved && Math.hypot(q.dx, q.dy) > slop) { p.moved = true; clearTimeout(timer); try { el.setPointerCapture(p.id); } catch {} }
      if (p.moved || p.held) move?.(q);
    };
    const end = (e, lost) => {
      if (!p || e.pointerId !== p.id) return;
      clearTimeout(timer);
      const q = { ...read(e), moved: p.moved, held: p.held, lost }, was = p;
      if (performance.now() - was.t > 80) q.vx = q.vy = 0;
      p = null; up?.(q); if (!lost && !was.moved && !was.held) tap?.(q);
    };
    const onUp = e => end(e, false), onCancel = e => end(e, true);
    el.addEventListener('pointerdown', onDown); addEventListener('pointermove', onMove); addEventListener('pointerup', onUp); addEventListener('pointercancel', onCancel);
    return () => { clearTimeout(timer); el.removeEventListener('pointerdown', onDown); removeEventListener('pointermove', onMove); removeEventListener('pointerup', onUp); removeEventListener('pointercancel', onCancel); };
  };
  /** A short buzz where the phone has one: milliseconds, or a pattern of on, off, on. */
  K.buzz = p => { if (K.sound.on && navigator.userActivation?.hasBeenActive !== false) try { navigator.vibrate?.(p); } catch {} };

  /* ---- sound, made on the spot ---- */
  let ctx = null, out = null, hiss = null;
  const S = K.sound = { on: true, get ctx() { return ctx; }, get out() { return out; }, get ready() { return !!(ctx && S.on && !held && ctx.state === 'running'); } };
  function open() {
    if (!ctx) {
      const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return;
      ctx = new AC(); const lim = ctx.createDynamicsCompressor(); out = ctx.createGain(); out.gain.value = 0.32; out.connect(lim); lim.connect(ctx.destination);
      hiss = ctx.createBuffer(1, ctx.sampleRate, ctx.sampleRate); const d = hiss.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    }
    if (ctx.state !== 'running') ctx.resume().catch(() => {});
  }
  for (const k of ['pointerdown', 'pointerup', 'keydown']) addEventListener(k, open, { capture: true, passive: true });
  const shape = (g, t, vol, attack, dur) => { g.gain.setValueAtTime(0.0001, t); g.gain.exponentialRampToValueAtTime(Math.max(0.0002, vol), t + attack); g.gain.exponentialRampToValueAtTime(0.0001, t + attack + dur); };
  /** One note from f to `to` hertz. type is a wave shape; at is how many seconds from now. */
  K.blip = ({ f = 440, to = f, dur = 0.12, vol = 0.5, type = 'sine', at = 0, attack = 0.004, cut = 0 } = {}) => {
    if (!S.ready) return; const t = ctx.currentTime + at, o = ctx.createOscillator(), g = ctx.createGain();
    o.type = type; o.frequency.setValueAtTime(f, t); o.frequency.exponentialRampToValueAtTime(Math.max(20, to), t + attack + dur); shape(g, t, vol, attack, dur);
    if (cut) { const l = ctx.createBiquadFilter(); l.type = 'lowpass'; l.frequency.value = cut; o.connect(l); l.connect(g); } else o.connect(g);
    g.connect(out); o.start(t); o.stop(t + attack + dur + 0.02);
  };
  /** A burst of filtered hiss: clicks, clunks, paper, water. */
  K.noise = ({ f = 1800, q = 1, dur = 0.05, vol = 0.5, type = 'bandpass', at = 0, attack = 0.001, to = f } = {}) => {
    if (!S.ready) return; const t = ctx.currentTime + at, n = ctx.createBufferSource(), l = ctx.createBiquadFilter(), g = ctx.createGain();
    n.buffer = hiss; n.loop = true; l.type = type; l.Q.value = q; l.frequency.setValueAtTime(f, t); l.frequency.exponentialRampToValueAtTime(Math.max(30, to), t + attack + dur); shape(g, t, vol, attack, dur);
    n.connect(l); l.connect(g); g.connect(out); n.start(t, Math.random() * 0.8); n.stop(t + attack + dur + 0.02);
  };
})();
