/* Critters, part 5: the start screen, one group portrait of the four leads. Every mouth in it is a button. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2;
  /* The blue one's height is its time: every minute up to 20, then fives to an hour, then quarters to two hours. */
  const place = min => min <= 20 ? Math.max(0, min) : min <= 60 ? 20 + (min - 20) / 5 : 28 + Math.min(4, (min - 60) / 15);
  C.reach = min => place(min) / 28;
  C.minutesAt = r => { const i = clamp(r * 28, 0, 32); return i <= 20.4 ? Math.max(1, Math.round(i)) : i <= 28.4 ? Math.round(i - 20) * 5 + 20 : 60 + Math.round(i - 28) * 15; };
  /** A name for a length of an hour or more; shorter ones are named by the app. */
  C.lengthName = m => m < 60 ? '' : m % 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m / 60} h`;
  C.minText = m => m < 60 ? [String(m), 'min'] : [m % 60 ? `${Math.floor(m / 60)}:${String(m % 60).padStart(2, '0')}` : String(m / 60), m === 60 ? 'hour' : 'hours'];

  /** How tall the blue one can get before it pulls back: just under the top edge. */
  const l0 = q => q.tube.y - 26;

  const Home = class {
    constructor() {
      this.scroll = 0; this.title = 'Home';
      this.dome = new C.Critter({ seed: 21, form: 'dome', fold: 13, breath: .012, rate: .2, eyes: { r: 28, gap: .25, y: .24, pupil: .5, lid: .4, uneven: .05 } });
      this.tube = new C.Critter({ seed: 23, form: 'tube', fold: 9, breath: .012, eyes: { r: 17, gap: .2, y: .86, pupil: .54, lid: .2, tilt: .12, uneven: .1 } });
      this.frog = new C.Critter({ seed: 27, form: 'toad', fold: 0, breath: .013, rate: .17, eyes: { r: 25, gap: .235, y: 1.0, pupil: .5, lid: .26, socket: .3, uneven: .05 } });
      this.crawl = new C.Crawler({}); this.dome.heavy = this.frog.heavy = true;
      const s = (k, a, b, c) => this[k] = new Spring(a, b, c); s('tall', 0, 120, 11); s('level', .5, 60, 7); s('tilt', 0, 40, 2.2); s('total', 0, 80, 18); s('lipD', 1, 420, 16); s('lipT', 1, 420, 15); s('lipF', 1, 420, 16); s('jaw', 0, 300, 20); s('cheek', 0, 260, 14); s('swap', 1, 210, 19); s('swapT', 1, 230, 20); s('swapN', 1, 230, 20);
      this.stars = Array.from({ length: 15 }, (_, i) => { const r = K.random(i * 77 + 5); return [r(), r() * .42, .8 + r() * 1.3]; });
      for (const c of [this.dome, this.tube, this.frog, this.crawl.head]) c.landed = (v, fell) => this.thud(c, v, fell);
    }
    layout() {
      const W = C.W, H = C.H, v = clamp((H - 600) / 244, 0, 1.36), u = W / 390, l = this.l = { v, u }, d = this.dome, t = this.tube, f = this.frog;
      l.sky = lerp(250, 392, v); l.deep = 34; d.w = W * 1.06; d.h = l.sky + l.deep - lerp(50, 70, v); d.x = W * .36; d.y = l.sky + l.deep; d.eyes.r = lerp(20, 28, v); d.eyes.gap = lerp(23.5, 32, v) / d.w; l.eyeTop = lerp(35, 50, v); d.eyes.y = 1 - l.eyeTop / d.h;
      l.tubeW = clamp(W * .285, 100, 122); t.w = l.tubeW; t.x = W - t.w * .5 - W * .025; t.y = l.sky + lerp(48, 74, v); l.min = lerp(160, 190, v); l.max = t.y - lerp(48, 66, v); t.eyes.r = lerp(16, 18, v);
      l.ground = l.sky + lerp(140, 178, v); l.unit = lerp(46, 56, v) * Math.min(1, u * 1.02); this.crawl.layout(W * .145, l.ground, W * .765, l.unit); this.crawl.arch = lerp(7, 12, v);
      l.frog = lerp(442, 624, v); f.w = W * 1.13; f.h = H - l.frog + 40; f.x = W / 2; f.y = H + 40; f.eyes.r = lerp(20, 27, v); f.eyes.y = 1 + lerp(1, 2, v) / f.h;
      l.mouth = l.frog + lerp(43, 58, v); l.mouthW = W * .66; l.mouthH = lerp(42, 52, v); l.belly = l.mouth + lerp(29, 38, v); l.skip = d.eyes.r + lerp(23, 31, v); l.skipY = d.y - d.h + l.eyeTop + l.skip; l.skipW = lerp(100, 108, v);
    }
    enter() { this.update(true); }
    update(jump) { this.data(jump); }
    /** Reads the numbers again. jump: without movement. */
    data(jump) {
      const a = L.alarms().next, r = L.routine(), m = L.money(); this.a = a; this.m = m; const name = r.next ? r.next.name : '';
      const time = a ? a.time.h + a.key : ''; if (time !== this.time) { this.time = time; this.swap.set(jump ? 1 : 0); this.swap.to = 1; }
      if (name !== this.nextName) { this.nextName = name; this.swapN.set(jump ? 1 : 0); this.swapN.to = 1; } this.r = r;
      this.wakeful(a ? a.mins : 1e4);
      const steps = r.steps.filter(s => !s.optional && s.state !== 'skip'); this.steps = steps; this.crawl.set(steps.map(s => ({ key: s.key, full: s.state === 'done' ? 1 : 0, next: r.next && s.key === r.next.key })), jump); this.nextAt = steps.findIndex(s => r.next && s.key === r.next.key);
      this.level.to = clamp(1 - m.part); this.total.to = m.total; if (jump) { this.level.set(this.level.to); this.total.set(m.total); } this.frog.shut = m.hidden;
      this.clock(jump);
    }
    clock(jump) {
      const t = L.timers().main; if ((t && t.id) !== (this.t && this.t.id)) { this.swapT.set(jump ? 1 : 0); this.swapT.to = 1; } this.t = t; this.tall.to = t ? Math.min(1, C.reach(t.left / 60)) : -.04; this.cheek.to = t && t.paused ? 1 : 0; if (jump) { this.tall.set(this.tall.to); this.cheek.set(this.cheek.to); } this.tube.sleep = t ? 0 : .72;
    }
    /** The nearer the next alarm, the more awake the dome. */
    wakeful(mins) { const d = this.dome; this.near = mins; d.sleep = mins > 180 ? 1 : 0; d.eyes.lid = mins > 60 ? .66 : mins > 10 ? lerp(.3, .46, (mins - 10) / 50) : 0; d.shiver = mins <= 10 && mins > 0 ? .5 : 0; d.pupBase = mins <= 10 ? .8 : 1; }
    actors() { return [this.dome, this.tube, this.crawl.head, this.frog]; }
    /** Where a lead stands, for the page that grows out of it. */
    source(k) { const c = { alarms: this.dome, routine: this.crawl.head, money: this.frog, timer: this.tube }[k]; return c && { form: c.form, x: c.x, y: c.y, w: c.w, h: c.h, eyes: c.eyes }; }
    landed(k) { const c = { alarms: this.dome, routine: this.crawl.head, money: this.frog, timer: this.tube }[k]; if (c) { c.st.kick(-2.6); c.blink(); } }
    thud(c, v, fell) { if (!fell) return; const p = clamp(v / 700, .2, 1.4); for (const o of this.actors()) if (o !== c) { o.st.kick(-1.5 * p * (o.heavy ? .5 : 1)); const e = c.eyeSpot(); o.lookAt(e.x, e.y, 1); } this.tilt.kick(3 * p); C.voice?.thud(p, c); K.buzz(12 + 16 * p | 0); }

    /* ---- the buttons ---- */
    hits(b) {
      const l = this.l, W = C.W, H = C.H, d = this.dome, t = this.tube, h = this.crawl.head, a = this.a, r = this.r, m = this.m, left = t.x - t.w / 2 - 6, top = t.y - lerp(l.min, l.max, this.tall.to), f = n => L.fmt.masked(n), T = this.t;
      const y0 = l.skipY + 20, y1 = l.sky - 6; b.hit('open:alarms', 8, y0, left - 14, y1 - y0, a ? `Alarms. Next ${a.time.text}, ${a.title}, ${a.until}` : 'Alarms. None coming');
      if (a) b.hit('skip', d.x - l.skipW / 2 - 6, l.skipY - 24, l.skipW + 12, 48, 'Skip once');
      const e = 54; b.hit('open:timer', left + 2, top - 6, t.w + 8, e, T ? `Timer. ${T.name}` : 'Timer. Pull up to set one'); b.hit('timer-toggle', left + 2, top + e - 6, t.w + 8, Math.min(122, t.y - top - e + 6), !T ? 'Start 10 min' : T.paused ? 'Resume the timer' : 'Pause the timer');
      b.hit('open:routine', 6, l.ground - h.h - 14, h.w + 4, h.h + 26, `Routine. ${r.done} of ${r.due} done`);
      if (this.nextAt >= 0) { const q = this.crawl, x = q.x + .52 * l.unit + q.gap * (this.nextAt + .5), w = l.unit * 1.3, lx = q.x + l.unit * .95; b.hit('tick-next', Math.max(x - w / 2, h.x + h.w * .36), l.ground - l.unit * 1.5, w, l.unit * 1.5 + 12, `Tick ${r.next.name}`); const e2 = b.hit('tick-next', lx, l.sky + 8, left - lx - 2, l.ground - l.unit * 1.5 - l.sky - 10, r.next.name, { k: '2' }); e2.tabIndex = -1; e2.setAttribute('aria-hidden', 'true'); }
      b.hit('open:money', W * .1, l.belly + 6, W * .8, H - l.belly - 8, `Money. ${f(m.total)} in total, ${f(m.perDay)} a day left`);
      b.hit('spend', W / 2 - l.mouthW / 2, l.mouth - l.mouthH / 2 - 2, l.mouthW, l.mouthH + 6, 'Add expense');
    }
    press(k) {
      if (k === 'skip') { this.lipD.to = .9; this.dome.poke(.4); } else if (k === 'timer-toggle') { this.lipT.to = .84; this.tube.poke(.7); } else if (k === 'spend') { this.lipF.to = .95; this.jaw.to = .5; this.frog.poke(.35); }
      else if (k === 'tick-next') { const q = this.crawl.segs[this.nextAt]; if (q) q.sq.kick(-3); } else if (k === 'open:alarms') this.dome.poke(.6); else if (k === 'open:timer') this.tube.poke(.8); else if (k === 'open:routine') this.crawl.head.poke(1); else if (k === 'open:money') { this.frog.poke(.6); this.tilt.kick(1.2); }
    }
    release() { this.lipD.to = this.lipT.to = this.lipF.to = 1; this.jaw.to = 0; }

    /* ---- the finger: pull the blue one up, pick the others up ---- */
    grip(x, y) {
      const l = this.l, t = this.tube, top = t.y - t.h; if (Math.abs(x - t.x) < t.w / 2 + 14 && y > top - 24 && y < t.y + 10) return y < top + Math.max(66, t.h * .42) ? 'pull' : t;
      if (y > l.frog - 6) return this.frog; const h = this.crawl.head; if (y > l.ground - l.unit * 1.7) return h; if (y < l.sky && Math.hypot((x - this.dome.x) / (this.dome.w / 2), (this.dome.y - y) / this.dome.h) < 1.05) return this.dome; return null;
    }
    dragStart(x, y) {
      const g = this.grip(x, y); this.held = null; if (!g) return;
      if (g === 'pull') { const l = this.l, t = this.tube; this.pull = { x, y, h0: t.h, r0: this.t ? C.reach(this.t.left / 60) : 0, min: this.t ? Math.max(1, Math.round(this.t.left / 60)) : 1, step: Math.max(6.6, (l.max - l.min) / 28) }; t.startle(.7); t.blind = false; this.tube.sleep = 0; }
      else { this.held = g; g.grab(x, y); C.voice?.lift(g); }
    }
    dragMove(x, y) {
      const p = this.pull; if (this.held) { const c = this.held, k = c.heavy ? .55 : 1; c.carry(c.held ? c.held.x + (x - c.held.x) * k : x, c.held ? c.held.y + Math.min(24, (y - c.held.y) * k) : y); return; }
      if (!p) return; const up = p.y - y; { const over = p.h0 + up - l0(this); p.h = Math.max(96, over > 0 ? l0(this) + over * .35 : p.h0 + up); } this.tube.leanTo = clamp((x - p.x) / 420, -.22, .22) * clamp(1 - Math.abs(p.h - p.h0) / 900, .5, 1); const m = C.minutesAt(p.r0 + up / p.step / 28); if (m !== p.min) { p.dir = m > p.min ? 1 : -1; p.min = m; C.voice?.notch(C.reach(m)); K.buzz(4); this.lipT.kick(1.2); }
      this.tube.strain = clamp((C.reach(p.min) - .55) / .5); const e = this.tube.eyeSpot(); C.focus = { x: e.x, y: e.y };
    }
    dragEnd(lost) {
      if (this.held) { this.held.drop(); this.held = null; return; }
      const p = this.pull, t = this.tube; if (!p) return; this.pull = null; C.focus = null; t.strain = 0; t.ln.x += t.leanTo || 0; t.leanTo = 0; const l = this.l; this.tall.set(((p.h || p.h0) - l.min) / (l.max - l.min)); this.tall.v = 0;
      if (lost || p.h === undefined) { this.clock(); return; } t.st.kick(-3); L.startTimer(p.min * 60, C.lengthName(p.min));
    }

    /* ---- what happened, shown in the bodies ---- */
    on(type, e) {
      const d = this.dome, t = this.tube, f = this.frog, c = this.crawl;
      if (type === 'skip') { d.yawn(); d.lookAt(d.x, C.H, .8); } else if (type === 'unskip') d.startle(.6);
      else if (type === 'tick') { const i = this.steps.findIndex(s => s.key === e.key); if (e.done) { c.joy(i, e.allDone ? 1.5 : 1); for (const o of [d, t, f]) if (Math.random() < .5) { const p = c.head.eyeSpot(); o.lookAt(p.x, p.y, 1.1); } if (e.allDone) { setTimeout(() => { c.head.hop(1.1); }, 500); } } else c.segs[i]?.sq.kick(4); }
      else if (type === 'slotdone') c.run();
      else if (type === 'spend' || type === 'due') { f.gulp(); this.tilt.kick(5); if (e.limit?.over) f.startle(.7); for (const o of [d, c.head]) { const p = f.eyeSpot(); o.lookAt(p.x, p.y, .9); } }
      else if (type === 'income') { f.please(1.2); this.tilt.kick(-5); }
      else if (type === 'timerpause') { t.st.kick(2.4); t.blink(); } else if (type === 'timerresume') { t.st.kick(-3); } else if (type === 'timerstart') { t.please(.9); const p = t.eyeSpot(); for (const o of [d, c.head, f]) o.lookAt(p.x, p.y, 1); } else if (type === 'timeradd') t.st.kick(3);
      else if (type === 'undo') { d.blink(); f.blink(); }
    }

    step(dt) {
      const l = this.l, t = this.tube, p = this.pull; for (const k of ['tall', 'level', 'tilt', 'total', 'lipD', 'lipT', 'lipF', 'jaw', 'cheek', 'swap', 'swapT', 'swapN']) if (!((k === 'total' || k === 'level') && C.stage.sheetOut === C.spend && C.spend.phase === 'feed')) this[k].step(dt);
      t.h = p && p.h !== undefined ? p.h : Math.max(p ? 0 : 118, lerp(l.min, l.max, this.tall.x)); t.w = l.tubeW * (p && p.h !== undefined ? clamp(Math.pow(lerp(l.min, l.max, .45) / t.h, .22), .82, 1.12) : 1); t.eyes.y = 1 - 34 / t.h; t.breath = this.t && this.t.paused ? .002 : .012;
      const f = this.frog; f.eyes.lid = this.m.hidden ? 1 : .26; const near = C.focus; this.dome.step(dt, near); t.step(dt); this.crawl.step(dt, near); f.step(dt, near);
      if (this.t && this.t.paused) t.full = this.cheek.x * .06; else t.full = 0;
    }
    draw(ctx) {
      const p = C.pal(), l = this.l, W = C.W, H = C.H, d = this.dome, t = this.tube, f = this.frog, light = p.light || -1; for (const c of [d, t, f, this.crawl.head]) c.light = light;
      ctx.fillStyle = p.sky; ctx.fillRect(0, 0, W, H); if (p.moon) this.moon(ctx, p);
      C.text(ctx, L.dateText, 20, 34, 16, 600, p.skyText);
      d.color = p.dome; d.shade = p.domeFold; this.lead(ctx, d, 'dome', () => d.draw(ctx, (c, b) => this.domeSkin(c, b, p)));
      ctx.fillStyle = p.ground; ctx.beginPath(); ctx.moveTo(0, l.sky + 5); ctx.bezierCurveTo(W * .3, l.sky - 9, W * .62, l.sky + 2, W, l.sky + 26); ctx.lineTo(W, H); ctx.lineTo(0, H); ctx.fill();
      t.color = p.blue; t.shade = p.blueFold; t.shadow(ctx, p.shade); this.lead(ctx, t, 'tube', () => t.draw(ctx, (c, b) => this.tubeSkin(c, b, p)));
      this.words(ctx, p); this.crawl.shadow(ctx, p.shade); this.crawl.draw(ctx, p);
      f.color = p.frog; f.shade = p.frogFold; f.draw(ctx, (c, b) => this.frogSkin(c, b, p));
    }
    /** While the one that rang is still on its way home, only its empty body waits there. */
    lead(ctx, c, who, full) { const R = C.ring; if (R.out && R.who === who && R.up.x > .2) { c.noEyes = true; c.draw(ctx); c.noEyes = false; } else full(); }
    /** Night: a low moon that hides behind the tall blue one, a few stars that breathe, and a far hill. */
    moon(ctx, p) {
      const W = C.W, l = this.l, t = this.crawl.t; this.stars.forEach(([x, y, r], i) => { ctx.globalAlpha = K.calm ? .8 : .62 + .38 * Math.sin(t * (.35 + r * .2) + i * 2.4); C.dot(ctx, x * W, 14 + y * C.H, r, p.star); }); ctx.globalAlpha = 1;
      const r = lerp(34, 50, l.v), x = W - r * .95 - 8, y = lerp(48, 78, l.v); C.dot(ctx, x, y, r, p.moon); C.dot(ctx, x - r * .42, y - r * .2, r * .84, p.sky);
      ctx.fillStyle = p.hill; ctx.beginPath(); ctx.moveTo(W * .5, l.sky + 20); ctx.bezierCurveTo(W * .66, l.sky - lerp(60, 96, l.v), W * .86, l.sky - lerp(66, 104, l.v), W + 9, l.sky - lerp(34, 60, l.v)); ctx.lineTo(W + 9, l.sky + 60); ctx.lineTo(W * .5, l.sky + 60); ctx.fill();
    }
    domeSkin(ctx, b, p) {
      const l = this.l, a = this.a, v = l.v, max = this.tube.x - l.tubeW / 2 - 40; ctx.save(); b.pen(ctx, b.eyes.y); ctx.translate(-b.x, 0);
      const cx = b.x, two = v > .42, lab = lerp(17, 20.5, v), low = l.sky - lerp(16, 24, v) - (b.y - b.h + l.eyeTop), base2 = low, base1 = two ? base2 - lab * 1.2 : base2, base0 = base1 - lab * 1.2 - lerp(3, 5, v);
      if (a) {
        const big = C.fit(a.time.h, Math.min(lerp(78, 128, v), (base0 - l.skip - lerp(23, 32, v)) / .7), 800, max - 34), wT = C.width(a.time.h, big, 800), wA = C.width(a.time.ap, big * .27, 700), x0 = cx - (wT + wA + 5) / 2, s = clamp(this.swap.x, 0, 1.2);
        ctx.save(); ctx.globalAlpha = clamp(s * 1.6); ctx.translate(0, (1 - s) * -26);
        C.text(ctx, a.time.h, x0, base0, big, 800, p.onDome); C.text(ctx, a.time.ap, x0 + wT + 5, base0 - big * .5, big * .27, 700, p.onDome);
        if (two) { C.text(ctx, a.title, cx, base1, C.fit(a.title, lab, 600, max), 600, p.onDome, 'center'); C.text(ctx, a.until, cx, base2, lab, 800, p.onDome, 'center'); }
        else { const k = Math.min(1, max / (C.width(a.title, lab, 600) + C.width(a.until, lab, 800) + 8)), z = lab * k, w1 = C.width(a.title, z, 600), w2 = C.width(a.until, z, 800), x = cx - (w1 + w2 + 8) / 2; C.text(ctx, a.title, x, base1, z, 600, p.onDome); C.text(ctx, a.until, x + w1 + 8, base1, z, 800, p.onDome); }
        ctx.restore();
      } else { C.text(ctx, 'No alarms', cx, base0, lerp(40, 50, v), 800, p.onDome, 'center'); C.text(ctx, 'It sleeps on', cx, base1, lab, 600, p.onDome, 'center'); }
      ctx.restore();
      if (a) { ctx.save(); b.pen(ctx, b.eyes.y); const s = this.lipD.x, mh = lerp(38, 42, v); ctx.translate(0, l.skip); C.blob(ctx, 0, 0, l.skipW * s, mh * (2 - s), mh * .5); ctx.fillStyle = C.INK; ctx.fill(); C.text(ctx, 'Skip once', 0, 5.6, lerp(16, 17.5, v), 700, '#FFFFFF', 'center'); ctx.restore(); }
    }
    tubeSkin(ctx, b, p) {
      const t = this.t, h = b.h, ink = p.onBlue, pull = this.pull && this.pull.h !== undefined; ctx.strokeStyle = p.blueFold; ctx.lineWidth = 3.6; ctx.lineCap = 'round';
      for (const k of [.24, .15, .07]) { const y = Math.min(k * h, k * 260) + 5; if (h - y < 150 && !pull) continue; b.at(-b.w * .46, y + 5); const x0 = b.ox, y0 = b.oy; b.at(0, y - 5); const x1 = b.ox, y1 = b.oy; b.at(b.w * .46, y + 5); ctx.beginPath(); ctx.moveTo(x0, y0); ctx.quadraticCurveTo(x1, y1 + 4, b.ox, b.oy); ctx.stroke(); }
      ctx.save(); b.pen(ctx, 1 - 34 / h);
      const ch = this.cheek.x; if (ch > .02) for (const s of [-1, 1]) C.dot(ctx, s * b.w * .33, 40, 13 * ch, p.blueFold);
      if (pull) { const [n, unit] = C.minText(this.pull.min), z = Math.min(58, (b.w - 16) / C.width(n, 1, 800)); C.oval(ctx, 0, 36, 10, 8 + 6 * (b.strain || 0), C.INK); C.text(ctx, n, 0, 66 + z * .7, z, 800, ink, 'center'); C.text(ctx, unit, 0, 66 + z * .7 + 24, 19, 700, ink, 'center'); }
      else if (t) {
        const s = this.lipT.x, r = 20; C.blob(ctx, 0, 40, r * 2 * s, r * 2 * (2 - s), r); ctx.fillStyle = C.INK; ctx.fill(); C.icon[t.paused ? 'play' : 'pause'](ctx, 0, 40, 19, '#FFFFFF');
        const q = clamp(this.swapT.x, 0, 1.2); ctx.globalAlpha = clamp(q * 1.5); const size = Math.min(44, (b.w - 16) / C.clockWidth(t.clock, 1)), y = 72 + size * .7 + (1 - q) * 14; C.clock(ctx, t.clock, 0, y, size, ink); C.text(ctx, C.clip(t.name, 16, 600, b.w - 16), 0, y + 22, 16, 600, ink, 'center'); ctx.globalAlpha = 1;
      } else { const s = this.lipT.x, r = 20; C.blob(ctx, 0, 40, r * 2 * s, r * 2 * (2 - s), r); ctx.fillStyle = C.INK; ctx.fill(); C.icon.play(ctx, 0, 40, 19, '#FFFFFF'); C.text(ctx, '10 min', 0, 86, 22, 800, ink, 'center'); }
      ctx.restore();
    }
    words(ctx, p) {
      const l = this.l, v = l.v, r = this.r, x = this.crawl.x + l.unit * .98, size = lerp(38, 52, v), y1 = l.sky + lerp(42, 60, v), y2 = y1 + lerp(23, 28, v), q = clamp(this.swapN.x, 0, 1.2), max = this.tube.x - l.tubeW / 2 - x - 8, s = `${r.done} of ${r.due}`;
      C.text(ctx, s, x, y1, C.fit(s, size, 800, max), 800, p.text); ctx.globalAlpha = clamp(q * 1.5); const n = r.next ? r.next.name : 'All done today'; C.text(ctx, n, x + (1 - q) * 16, y2, C.fit(n, lerp(18, 20.5, v), 600, max), 600, p.text); ctx.globalAlpha = 1;
    }
    frogSkin(ctx, b, p) {
      const l = this.l, W = C.W, H = C.H, v = l.v, m = this.m, oy = (b.sy - 1) * b.h, cx = W / 2, top = l.belly - oy * .8, bot = H + 70, rx = W * .465, ry = (bot - top) / 2 + 24;
      ctx.save(); ctx.translate(b.hx.x, b.hy.x - b.air); ctx.save(); ctx.beginPath(); ctx.ellipse(cx, top + ry, rx, ry, 0, 0, TAU); ctx.fillStyle = p.bellyLow; ctx.fill(); ctx.clip();
      const y = lerp(H + 6, top + 4, clamp(this.level.x, 0, 1)), k = clamp(this.tilt.x, -.8, .8); ctx.fillStyle = p.belly; ctx.beginPath(); ctx.moveTo(0, H + 160); ctx.lineTo(0, y + k * 30); ctx.bezierCurveTo(W * .3, y + k * 52, W * .7, y - k * 52, W, y - k * 30); ctx.lineTo(W, H + 160); ctx.fill(); ctx.restore();
      const s = L.fmt.masked(Math.round(this.total.x)), size = C.fit(s, lerp(60, 84, v), 800, W * .74), yT = top + lerp(9, 13, v) + size * .7;
      C.text(ctx, s, cx, yT, size, 800, p.on, 'center'); C.text(ctx, `${L.fmt.masked(m.perDay)} a day left`, cx, yT + lerp(26, 33, v), lerp(17, 19.5, v), 600, p.on, 'center');
      C.purse(ctx, cx, l.mouth - oy * .9, l.mouthW * this.lipF.x, l.mouthH * (1 + this.jaw.x * .5), p, 'Add expense', lerp(17, 19, v)); ctx.restore();
    }
  };
  /** The frog's mouth: a purse with a gold frame and a clasp of two balls. */
  C.purse = (ctx, x, y, w, h, p, word, size) => {
    const a = w / 2, b = h / 2, up = () => { ctx.moveTo(x - a, y - b * .72); ctx.bezierCurveTo(x - a * .5, y - b * .16, x + a * .5, y - b * .16, x + a, y - b * .72); };
    ctx.beginPath(); up(); ctx.bezierCurveTo(x + a * .96, y + b * 1.4, x - a * .96, y + b * 1.4, x - a, y - b * .72); ctx.closePath();
    ctx.lineJoin = ctx.lineCap = 'round'; ctx.lineWidth = 13; ctx.strokeStyle = p.frogFold; ctx.stroke(); ctx.fillStyle = C.INK; ctx.fill(); ctx.lineWidth = 6.5; ctx.strokeStyle = p.gold; ctx.beginPath(); up(); ctx.stroke();
    if (word) C.text(ctx, word, x, y + b * .38 + size * .12, size, 700, '#FFFFFF', 'center');
    const cy = y - b * .3 - 8; C.dot(ctx, x - 9, cy + 1.5, 11, p.goldFold); C.dot(ctx, x - 10, cy, 9.5, p.gold); C.dot(ctx, x + 10, cy - 1.5, 11, p.goldFold); C.dot(ctx, x + 9, cy - 3, 9.5, p.gold);
  };
  C.home = new Home();
})();
