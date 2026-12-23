/* Critters, part 4: the frame around the scenes. Which one is in front, how a creature swells into its page and back,
   the header with the big eyes, the row of heads at the bottom, and the note with Undo that hangs from the top edge. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2, $ = s => document.querySelector(s);
  C.finger = { x: 0, y: 0, down: false };
  C.pages = {}; C.NAV = 66;

  /* ---- a page: a colour, big eyes at the top, inhabitants that scroll ---- */
  C.Page = class {
    constructor(name, o) {
      this.name = name; Object.assign(this, o); C.pages[name] = this; this.scroll = 0; this.height = 0; this.age = 9; this.squeeze = 0;
      this.face = new C.Critter({ seed: 91 + name.length * 13, form: 'ball', eyes: { r: 30, gap: 0, y: .5, pupil: .5, lid: .14, uneven: .05, ...o.eyes } });
      this.pop = new Spring(1, 300, 20);
    }
    get th() { return C.theme(this.name); } get color() { return this.th.color; } get deep() { return this.th.deep; } get ink() { return this.th.ink; }
    /** Where the two big eyes are: beside each other at the left, smaller and higher once the page is scrolled. */
    eyesAt() { const s = this.squeeze, r = lerp(this.eyeR || 29, 17, s), x = lerp(20, 18, s) + r, y = lerp(this.eyeY || 98, 31, s); return [{ x, y, r }, { x: x + r * 2 * 1.06, y: y - lerp(3, 1, s), r: r * 1.05 }]; }
    enter() { this.scroll = 0; this.age = 0; this.update(true); }
    /** How far in the i-th inhabitant is, 0 to 1 and a little over: they come up one after another. */
    rise(i) { const t = clamp((this.age - .05 - Math.min(i, 11) * .022) / .3); return K.calm ? 1 : t >= 1 ? 1 : 1 - Math.pow(1 - t, 3) * Math.cos(t * 5.2); }
    seen(y, h) { const q = y - this.scroll; return q + h > -30 && q - h < C.H + 30; }
    step(dt) {
      this.age += dt; const f = this.face, e = this.eyesAt(); this.squeeze = clamp(this.scroll / 74); f.x = -999; f.color = this.color; f.shade = this.deep; f.step(dt, null); this.pop.step(dt);
      if (f.aim) { const mx = (e[0].x + e[1].x) / 2, my = (e[0].y + e[1].y) / 2, dx = f.aim.x - mx, dy = f.aim.y - my, d = Math.hypot(dx, dy) || 1, m = Math.min(1, d / 60); f.gx.to = dx / d * m; f.gy.to = dy / d * m; }
      this.live?.(dt);
    }
    drawEyes(ctx, a) {
      const f = this.face, b = f.blinkT, bl = b < 0 ? 0 : b < .08 ? b / .08 : b < .11 ? 1 : 1 - clamp((b - .11) / .13), lid = clamp(Math.max(f.lid.x, bl * .98)), k = clamp(f.pop.x, .6, 1.4);
      a.forEach((e, i) => C.eye(ctx, e.x, e.y, e.r * k, e.r * k * 1.1, { lid, low: f.low.x, slope: f.slope.x * (i ? 1 : -1), gx: f.gx.x, gy: f.gy.x, pr: e.r * f.eyes.pupil * f.pup.x, joy: f.joy.x, lidColor: this.lidColor || mix(this.color, this.deep, .4), line: this.deep, white: '#FFFFFF', ink: C.INK }));
    }
    draw(ctx, eyes = true) {
      ctx.fillStyle = this.color; ctx.fillRect(0, 0, C.W, C.H); C.heaven(ctx, this);
      this.body(ctx);
      const s = this.squeeze, edge = lerp(0, 62, clamp(this.scroll / 40));
      if (this.scroll > 2) { ctx.fillStyle = this.deep; ctx.fillRect(0, 0, C.W, edge + 4); ctx.fillStyle = this.color; ctx.fillRect(0, 0, C.W, edge); }
      if (s < 1) { ctx.globalAlpha = 1 - s; C.text(ctx, this.title, 20, 36, 17, 700, this.ink); ctx.globalAlpha = 1; }
      this.head(ctx, s); if (eyes && !this.noFace) this.drawEyes(ctx, this.eyesAt());
      C.nav.draw(ctx, this);
    }
    head() {} body() {} update() {} layout() {} hits() {} act() { return false; } actors() { return []; }
  };

  /** The hour on a page: a low sun by day that sinks towards evening, a moon and a few stars at night. Goes away with the scroll. */
  const STARS = [[.07, 58, 1.6], [.4, 20, 1.3], [.5, 52, 1.9], [.62, 16, 1.4], [.46, 184, 1.5], [.95, 206, 1.8], [.04, 196, 1.3], [.7, 192, 1.2]];
  C.heaven = (ctx, pg) => {
    const part = L.part, W = C.W, s = pg.scroll * .6; if (s > 260) return; const lit = pg.name === 'timer' ? '#FFFFFF' : '#FFE9A8';
    if (part === 'night') { C.dot(ctx, W - 34, 40 - s, 132, mix(pg.color, '#C9B8FF', .1)); C.dot(ctx, W - 34, 40 - s, 86, mix(pg.color, '#C9B8FF', .19)); for (const [x, y, r] of STARS) C.dot(ctx, x * W, y - s, r, mix(pg.color, '#FFFFFF', .55)); return; }
    if (pg.name === 'timer') return; const [x, y, r] = part === 'morning' ? [W - 20, 172, 120] : part === 'day' ? [W * .7, 6, 150] : [W - 70, 236, 150]; C.dot(ctx, x, y - s, r, mix(pg.color, lit, .14));
  };

  /* ---- the row of heads at the bottom ---- */
  const HEADS = {
    alarms: { form: 'dome', w: 66, h: 46, eyes: { r: 8.5, gap: .2, y: .46, pupil: .5, lid: .3 }, k: 'dome' },
    routine: { form: 'egg', w: 50, h: 50, eyes: { r: 9.5, gap: .19, y: .6, pupil: .52, lid: .12 }, k: 'pink' },
    money: { form: 'toad', w: 76, h: 36, eyes: { r: 9, gap: .24, y: .98, pupil: .5, lid: .2, socket: .32 }, k: 'frog' },
    timer: { form: 'tube', w: 38, h: 56, eyes: { r: 8, gap: .2, y: .76, pupil: .54, lid: .18, tilt: .15 }, k: 'blue' }
  };
  C.nav = {
    heads: {}, home: null, down: new Spring(0, 260, 22),
    init() { for (const k in HEADS) { const h = HEADS[k]; this.heads[k] = new C.Critter({ seed: 51 + h.w, fold: 4, breath: .02, ...h }); } this.home = {}; for (const k in HEADS) { const h = HEADS[k]; this.home[k] = new C.Critter({ seed: 71 + h.w, fold: 2, breath: .02, form: h.form, w: h.w * .5, h: h.h * .5, eyes: { ...h.eyes, r: h.eyes.r * .5 } }); } },
    list(page) { return ['alarms', 'routine', 'money', 'timer'].filter(k => k !== (page.lead || page.name)); },
    place(page) { const W = C.W, H = C.H, l = this.list(page), cw = (W - 104) / 3; return l.map((k, i) => ({ k, x: 104 + cw * (i + .5), y: H + 5 })); },
    step(dt) { for (const k in HEADS) { this.heads[k].step(dt); this.home[k].step(dt); } },
    draw(ctx, page) {
      const W = C.W, H = C.H, p = C.pal(), top = H - C.NAV + 14; ctx.fillStyle = page.deep; ctx.beginPath(); ctx.moveTo(0, top + 6); ctx.bezierCurveTo(W * .3, top - 7, W * .66, top + 1, W, top + 9); ctx.lineTo(W, H); ctx.lineTo(0, H); ctx.fill();
      const g = this.home, gx = 52; const put = (k, x, y, s) => { const c = g[k]; c.x = gx + x; c.y = H + y; c.color = p[HEADS[k].k]; c.shade = p[HEADS[k].k + 'Fold']; c.draw(ctx); };
      put('alarms', -7, -17); put('timer', 17, -9); put('routine', -18, -6); put('money', 5, 2);
      for (const q of this.place(page)) { const c = this.heads[q.k]; c.x = q.x; c.y = q.y; c.color = p[HEADS[q.k].k]; c.shade = p[HEADS[q.k].k + 'Fold']; c.draw(ctx); }
    },
    hits(layer, page) {
      const H = C.H, W = C.W, cw = (W - 104) / 3; layer.hit('home', 4, H - 62, 98, 62, 'Home');
      this.list(page).forEach((k, i) => layer.hit('open:' + k, 104 + cw * i, H - 62, cw, 62, C.pages[k].title));
    },
    source(k, page) { const q = this.place(page).find(x => x.k === k), c = this.heads[k]; return c && q ? { form: c.form, x: q.x, y: q.y, w: c.w, h: c.h, eyes: c.eyes } : null; }
  };

  /* ---- what lies on what ---- */
  const S = C.stage = {
    stack: [], sheet: null, ringing: null, layers: {},
    init() { for (const k of ['base', 'inner', 'fixed', 'sheet', 'ring', 'note']) S.layers[k] = new C.Layer($('#' + k)); S.scroller = $('#scroll'); S.sw = new C.Critter({ form: 'dome', fold: 12, breath: 0 }); S.sw.noEyes = true; C.nav.init(); S.stack = [{ page: C.home, z: new Spring(1, 200, 27) }]; },
    get top() { return S.stack.at(-1); }, get page() { return S.top.page; }, get home() { return S.page === C.home; },
    /** Opens a page out of a creature: from is { form, x, y, w, h, eyes } on the screen, or a function that gives it. */
    open(page, from, data) {
      if (S.page === page && S.top.z.to === 1) { page.enter(data); S.sync(); return; }
      S.top.page.scroll = S.top.page === C.home ? 0 : S.scroller.scrollTop;
      const e = { page, from, z: new Spring(0, 190, 25) }; e.z.to = 1; if (K.calm) e.z.set(1);
      S.stack.push(e); page.enter(data); S.sync(); S.scroller.scrollTop = 0; S.awake(1.5);
    },
    /** Shrinks the front page back into where it came from. to: go down to that page at once. */
    back(to) {
      if (S.stack.length < 2) return false;
      const e = S.top; let under = S.stack.at(-2);
      if (to) { const i = S.stack.findIndex(q => q.page === to); if (i >= 0) { S.stack.splice(i + 1, S.stack.length - i - 2); under = S.stack[i]; } if (to === C.home) e.from = () => C.home.source(e.page.lead || e.page.name); }
      e.z.to = 0; e.z.k = 230; e.z.d = 29; if (K.calm) e.z.set(0); e.gone = true; under.page.update(true); if (under.page !== C.home) under.page.age = 9;
      S.stack.splice(S.stack.indexOf(e), 1); S.leaving = e; S.sync(); if (under.page !== C.home) S.scroller.scrollTop = under.page.scroll; S.awake(1.5); return true;
    },
    reset() { S.stack = [{ page: C.home, z: new Spring(1, 200, 27) }]; S.leaving = null; S.shut(true); C.note.hide(true); S.scroller.scrollTop = 0; C.home.layout(); C.home.data(true); S.sync(); S.awake(1); },
    /** Sheets lie over the page: the mouth to pay into, the balls that set a time. */
    show(sheet, data) { S.sheet = sheet; sheet.enter(data); $('#sheet').classList.add('open'); S.sync(); S.awake(1.5); },
    shut(at) { const q = S.sheet; if (!q) return false; S.sheet = null; q.leave(at); if (!at) S.sheetOut = q; S.layers.sheet.clear(); $('#sheet').classList.remove('open'); S.sync(); S.awake(1.5); return true; },
    /** Puts the buttons where the front page has them now. */
    sync() {
      const pg = S.page, home = pg === C.home, l = S.layers, ring = !!S.ringing, sheet = !!S.sheet;
      l.base.begin(); if (home) pg.hits(l.base); l.base.end();
      l.inner.begin(); l.fixed.begin(); if (!home) { pg.hits(l.inner, l.fixed); C.nav.hits(l.fixed, pg); $('#inner').style.height = Math.round(pg.height) + 'px'; } l.inner.end(); l.fixed.end();
      S.scroller.classList.toggle('open', !home); S.scroller.style.bottom = C.NAV + 'px';
      if (sheet) { l.sheet.begin(); S.sheet.hits(l.sheet); l.sheet.end(); }
      for (const k of ['#base', '#scroll', '#fixed']) $(k).inert = sheet || ring; $('#sheet').inert = ring; $('#note').inert = ring;
    },
    update(jump) { S.page.update(jump); S.sync(); },
    layout() { C.home.layout(); for (const e of S.stack) if (e.page !== C.home) e.page.update(true); S.sheet?.layout?.(); S.sync(); },
    awake(s) { S.until = Math.max(S.until || 0, performance.now() / 1000 + s); },
    step(dt) {
      if (!S.home && !S.leaving) S.page.scroll = S.scroller.scrollTop; else if (!S.home) S.page.scroll = S.scroller.scrollTop;
      const list = S.stack.slice(-2); for (const e of list) { e.z.step(dt); }
      if (S.leaving) { S.leaving.z.step(dt); if (S.leaving.z.x < .012) { const q = S.leaving; S.leaving = null; C.home.landed(q.page.lead || q.page.name); } }
      const need = new Set([S.page]); if (S.leaving) need.add(S.leaving.page); if (S.stack.length > 1 && S.top.z.x < .995) need.add(S.stack.at(-2).page);
      for (const p of need) p.step(dt); if (!S.home || S.leaving) C.nav.step(dt);
      S.sheet?.step(dt); if (S.sheetOut) { if (S.sheetOut.step(dt) === false) S.sheetOut = null; }
      S.director(dt);
    },
    /** One or two act at a time, the rest just breathe. */
    director(dt) {
      if (K.calm || S.sheet || S.ringing || C.finger.down) return; S.wait = (S.wait ?? 3) - dt; if (S.wait > 0) return; S.wait = 2.2 + Math.random() * 3.4;
      const a = S.page.actors().filter(c => c && !c.busy && c.x > -40 && c.y > 0 && c.y - c.h < C.H); if (!a.length) return;
      a.sort((x, y) => (x.lastAct || 0) - (y.lastAct || 0)); const c = a[Math.floor(Math.random() * Math.min(3, a.length))], o = a.filter(q => q !== c); c.lastAct = performance.now(); const what = c.habit(o[Math.floor(Math.random() * o.length)]); S.awake(1.6); C.voice?.idle(c, what);
    },
    draw(ctx) {
      const t = S.top, covered = S.stack.length > 1 && t.z.x < .995; if (covered) S.stack.at(-2).page.draw(ctx);
      if (covered) S.swell(ctx, t); else t.page.draw(ctx);
      if (S.leaving) S.swell(ctx, S.leaving);
      if (S.sheetOut) S.sheetOut.draw(ctx); if (S.sheet) S.sheet.draw(ctx);
    },
    /** The creature on its way to being the whole screen. */
    swell(ctx, e) {
      const from = typeof e.from === 'function' ? e.from() : e.from, z = clamp(e.z.x, 0, 1.1), W = C.W, H = C.H, p = e.page, s = S.sw; if (!from) { if (z > .5) p.draw(ctx); return; }
      const a = clamp(z), g = a * a * (3 - 2 * a); s.form = from.form; s.fold = lerp(8, 16, a); s.x = lerp(from.x, W / 2, g); s.y = lerp(from.y, H + H * .16, g); s.w = lerp(from.w, W * 1.9, g); s.h = lerp(from.h, H * 1.42, g); s.color = mix(from.color || p.color, p.color, a * 2); s.shade = p.deep; s.st.x = clamp(-e.z.v * .012, -.08, .08); s.sy = 1 + s.st.x; s.sx = 1 / s.sy;
      const near = clamp(z / .16); s.alpha = near; s.draw(ctx); const show = clamp((z - .46) / .4); ctx.save(); ctx.beginPath(); s.path(ctx); ctx.clip(); if (show > 0) { ctx.globalAlpha = 1; p.draw(ctx, false); if (show < 1) { ctx.globalAlpha = 1 - show; ctx.fillStyle = p.color; ctx.fillRect(0, 0, W, H); ctx.globalAlpha = 1; } } ctx.restore(); p.over?.(ctx);
      if (p.noFace) return; const to = p.eyesAt(), fe = from.eyes, w = from.w, h = from.h; ctx.globalAlpha = near; p.drawEyes(ctx, [-1, 1].map((q, i) => ({ x: lerp(from.x + ((fe.off || 0) + q * fe.gap) * w, to[i].x, g), y: lerp(from.y - fe.y * h, to[i].y, g), r: lerp(fe.r, to[i].r, g) }))); ctx.globalAlpha = 1;
    }
  };

  /* ---- the note with Undo: an ink-coloured one that hangs in from the top ---- */
  C.note = {
    y: new Spring(-80, 230, 19), t: 0, text: '', on: false, eye: null, undo: true, bump: new Spring(1, 420, 18),
    show(text, undo = true) { const n = C.note; n.text = text; n.undo = undo; n.t = undo ? 5.2 : 3; if (!n.on && n.y.x < -60) n.y.set(-80); n.y.to = 8; n.on = true; n.bump.kick(2.4); n.hits(); S.awake(1.2); },
    hide(now) { const n = C.note; n.on = false; n.t = 0; n.y.to = -80; if (now) n.y.set(-80); n.hits(); S.awake(1); },
    hits() { const n = C.note, l = S.layers.note, w = C.W - 20; l.begin(); if (n.on) { if (n.undo) l.hit('undo', C.W - 10 - 84, 6, 84, 54, 'Undo'); l.say('note', 64, 20, w - 150, 20, n.text); } l.end(); },
    step(dt) { const n = C.note; n.y.step(dt); n.bump.step(dt); if (n.on && !C.finger.down && (n.t -= dt) <= 0) n.hide(); n.eye ||= new C.Critter({ seed: 5, eyes: { r: 10, gap: 0, lid: .16 } }); n.eye.x = -999; n.eye.step(dt); },
    draw(ctx) {
      const n = C.note; if (n.y.x < -70) return; const p = C.pal(), W = C.W, y = n.y.x, h = 50, night = p === C.PALS.night && S.sheet !== C.clock2, bg = night ? '#FFFFFF' : C.INK, fg = night ? C.INK : '#FFFFFF', k = n.bump.x, cx = W / 2, sag = clamp(n.y.v / 260, -8, 10);
      ctx.fillStyle = bg; C.blob(ctx, cx, y + h / 2 + sag * .4, (W - 20) * (2 - k) * .5 + (W - 20) * .5, h * k + sag, 25); ctx.fill();
      const e = n.eye, b = e.blinkT, bl = b < 0 ? 0 : b < .08 ? b / .08 : b < .11 ? 1 : 1 - clamp((b - .11) / .13), my = y + h / 2 + 1, gx = n.undo && !C.finger.down ? .75 : C.finger.down ? clamp((C.finger.x - 34) / 90, -1, 1) : e.gx.x, gy = C.finger.down ? clamp((C.finger.y - 30) / 90, -1, 1) : 0;
      if (night) { C.dot(ctx, 27, my, 10.5, C.INK); C.dot(ctx, 48, my - 1, 11.5, C.INK); }
      for (const [x, r] of [[27, 9], [48, 10]]) C.eye(ctx, x, my, r, r * 1.08, { lid: Math.max(.16, bl), low: 0, slope: 0, gx, gy, pr: r * .52, joy: 0, lidColor: night ? '#D9CBEF' : '#4A3B66', line: fg, white: '#FFFFFF', ink: C.INK });
      const size = C.fit(n.text, 16.5, 600, W - 20 - 56 - (n.undo ? 88 : 20)); C.text(ctx, n.text, 68, my + size * .34, size, 600, fg);
      if (n.undo) { C.blob(ctx, W - 10 - 42, my - 1, 70, 36, 18); ctx.fillStyle = p.gold; ctx.fill(); C.text(ctx, 'Undo', W - 52, my + 5, 16.5, 700, C.INK, 'center'); }
    }
  };
})();
