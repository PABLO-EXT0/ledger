/* Critters: ringing. The dome (or, for a timer, the blue one) bursts up and fills the screen, shouting.
   A tap: it yawns and sinks back to sleep. A hand held over its mouth: it is pressed down, flatter and flatter,
   the shout goes dull, the eyes close, and it slides away. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2, $ = s => document.querySelector(s);
  const R = C.ring = {
    e: null, on: false, up: new Spring(0, 150, 15), jaw: new Spring(.8, 340, 13), jolt: new Spring(0, 520, 9), calmT: 0, held: false, t: 0, out: '', beat: 0, covers: false,
    start(e) {
      R.e = e; R.on = true; R.out = ''; R.t = 0; R.last = -1; R.calmT = 0; R.held = false; R.beat = 0; R.who = e.kind === 'timer' ? 'tube' : 'dome'; S.ringing = R;
      R.c = new C.Critter(R.who === 'dome' ? { seed: 41, form: 'dome', fold: 18, breath: 0, eyes: { r: 60, gap: .16, y: .6, pupil: .3, lid: 0, uneven: .1 } } : { seed: 43, form: 'tube', fold: 16, breath: 0, eyes: { r: 52, gap: .19, y: .8, pupil: .3, lid: 0, uneven: .14, tilt: .06 } });
      R.up.set(0); R.up.to = 1; R.up.k = 150; R.up.d = 14; if (K.calm) R.up.set(1); R.layout(); $('#ring').classList.add('open'); S.sync(); R.sync(); S.awake(3); C.note.hide(true);
      const b = $('#ring [data-do=stop]'); b?.focus({ preventScroll: true });
    },
    layout() {
      const W = C.W, H = C.H, c = R.c, v = clamp((H - 600) / 244, 0, 1.36), l = R.l = { v }; if (!c) return; const dome = R.who === 'dome'; l.sink = dome ? 40 : 70; c.w = W * (dome ? 1.34 : .8); c.h = H * lerp(.74, .775, clamp(v)) + l.sink; c.x = W / 2; l.y = H + l.sink;
      l.eyes = H * lerp(.45, .445, v); l.mouth = H * lerp(.665, .645, v); l.mw = W * (dome ? .7 : .62); l.mh = lerp(112, 158, v); l.tap = H * lerp(.9, .875, v); c.eyes.r = lerp(46, 62, v) * (dome ? 1 : .92); c.eyes.gap = lerp(53, 69, v) * (dome ? 1 : .9) / c.w; c.eyes.y = (l.y - l.eyes) / c.h;
    },
    sync() {
      const y = S.layers.ring, W = C.W, H = C.H, l = R.l; y.begin(); if (R.on) {
        const e = R.e, mins = e.snooze || 10; y.hit('snooze', 0, 0, W, H, `${e.time.text}, ${e.title}. Tap to snooze ${mins} min`); const b = y.hit('stop', W / 2 - l.mw / 2, l.mouth - l.mh / 2 - 6, l.mw, l.mh + 14, 'Hold to stop', { z: '2' }); b.classList.add('bare');
        if (!b.wired) { b.wired = true; K.drag(b, { down: () => { R.held = true; R.c.st.kick(-2); R.c.blink(); }, up: () => { if (R.held && R.on && R.calmT < .3) R.nudge = 1; R.held = false; }, slop: 9999 }); b.addEventListener('contextmenu', x => x.preventDefault()); }
      } y.end();
    },
    act(k) { if (k === 'snooze') R.snooze(); return true; },
    snooze() { if (R.on) L.snooze(); }, done() { if (R.on) L.stop(); }, press() {}, release() {},
    end(how) {
      if (!R.on) return; R.on = false; R.held = false; R.out = how; S.ringing = null; $('#ring').classList.remove('open'); S.layers.ring.clear(); S.sync(); R.outT = 0;
      if (how === 'reset' || K.calm) { R.up.set(0); R.out = ''; } else if (how === 'snooze') { R.c.yawn(); C.voice.yawn(.8); } else { C.voice.hum(1.1); K.buzz(20); } S.awake(2.5); if (S.home) C.home[R.who].blink(true);
    },
    shout() {
      const n = R.beat++, m = 1 - R.calmT * .85, dome = R.who === 'dome'; if (n % 8 > 5) return; const f = (dome ? [520, 660, 520, 780, 660, 520] : [980, 1240, 1480, 1240, 980, 1480])[n % 8] || 520, cut = lerp(5200, 340, Math.sqrt(R.calmT));
      K.blip({ f: f * .78, to: f * (1.16 - R.calmT * .5), dur: .13, vol: .5 * m, type: dome ? 'triangle' : 'sine', cut }); if (dome) K.blip({ f: f * .4, to: f * .56, dur: .13, vol: .26 * m, type: 'square', cut: Math.min(1500, cut) }); R.jolt.kick(m * 7); R.jaw.kick(9 * m); R.c.st.kick(1.7 * m); if (n % 4 === 0) K.buzz(R.held ? 8 : [60, 40, 60]);
    },
    step(dt) {
      if (!R.on && !R.out) { R.covers = false; return; } R.t += dt; R.up.step(dt); R.jolt.step(dt); const c = R.c; R.nudge = Math.max(0, (R.nudge || 0) - dt);
      if (R.on) {
        R.calmT = clamp(R.calmT + (R.held ? dt / 1.2 : -dt / .3)); const q = R.calmT; c.pupBase = lerp(1, 1.7, q); c.eyes.lid = Math.pow(q, 1.3) * .97; R.jaw.to = lerp(.8, .05, q); if (R.t - R.last > lerp(.24, .42, q)) { R.last = R.t; R.shout(); } if (R.held && q >= 1) R.done();
      } else { R.outT += dt; R.calmT = clamp(R.calmT + dt * 4); c.eyes.lid = 1; c.sleep = 1; R.jaw.to = R.out === 'snooze' && R.outT < .5 ? .7 : 0; const wait = R.out === 'snooze' ? .42 : .1; if (R.outT > wait) { R.up.to = 0; R.up.k = 95; R.up.d = 19.5; } if (R.outT > wait && R.up.x < .02) { R.out = ''; R.up.set(0); } }
      R.jaw.step(dt); c.step(dt, { x: C.W / 2, y: C.H * .78 }); R.covers = R.on && R.t > .7;
    },
    draw(ctx) {
      if (!R.on && !R.out) return; const W = C.W, H = C.H, c = R.c, e = R.e, l = R.l, v = l.v, u = clamp(R.up.x, 0, 1.25), q = R.calmT, dome = R.who === 'dome', p = C.pal(), night = L.part === 'night';
      const sky = mix(dome ? (night ? '#5E143F' : '#FFD45F') : (night ? '#12216E' : '#C4EBFF'), p.sky, q), ring = mix(dome ? (night ? '#86204F' : '#FFB336') : (night ? '#1F3AA6' : '#8ECBFF'), p.sky, q);
      const out = !R.on, cx = W / 2, cy = H * .56; ctx.save(); if (out) ctx.globalAlpha = clamp(u * 1.7 - .55); if (!out && u < .98) { ctx.beginPath(); ctx.arc(cx, H * 1.05, H * 1.5 * Math.min(1, u * 1.15), 0, TAU); ctx.clip(); } ctx.fillStyle = sky; ctx.fillRect(0, 0, W, H);
      const pulse = K.calm ? .5 : (R.t * 1.7) % 1, m = 1 - q; for (let i = 5; i >= 1; i--) { const r = (i + pulse) * H * .165; ctx.strokeStyle = ring; ctx.lineWidth = H * .07 * m + .5; ctx.beginPath(); ctx.arc(cx, cy, r, 0, TAU); ctx.stroke(); }
      /* pressed at its mouth: the mouth stays under the finger, everything above sinks towards it */
      const sh = K.calm ? 0 : R.jolt.x * 1.6 * m, flat = R.on ? q * q * (3 - 2 * q) * .3 : .3 * clamp(1 - R.outT * 1.2) * (R.out === 'stop' ? 1 : 0); c.color = dome ? p.dome : p.blue; c.shade = dome ? p.domeFold : p.blueFold; c.y = l.y + (1 - u) * H * 1.05; ctx.globalAlpha = 1; const sy = c.sy, sx = c.sx, ey = c.eyes.y; c.sy = Math.max(.4, sy * (1 - flat)) + (R.held ? Math.sin(R.t * 47) * .006 * m : 0); c.sx = sx * (1 + flat * .5); c.ln.x = sh * .012;
      const want = lerp(l.eyes, l.mouth - c.eyes.r * 1.34, flat / .3); c.eyes.y = lerp((l.y - l.eyes) / c.h, (l.y - want) / (c.h * c.sy), flat / .3); const keep = R.settle(c, l, clamp(u), out); R.eyeY = c.eyes.y; c.draw(ctx, (k, b) => R.face(k, b, l, q, sh, flat / .3)); c.sy = sy; c.sx = sx; c.eyes.y = ey; keep?.();
      const ink = mix(night ? '#FFFFFF' : C.INK, p.skyText, q), top = lerp(14, 34, v), big = lerp(74, 108, v), tx = W / 2 + sh * 2.4, t = e.time.h, z = C.fit(t, big, 800, W * .66), wT = C.width(t, z, 800), wA = C.width(e.time.ap, z * .28, 700), x0 = tx - (wT + wA + 6) / 2, y = top + z * .72; ctx.globalAlpha = clamp(u * 2.2 - .4) * (R.on ? 1 : clamp(1 - R.outT * 4));
      C.text(ctx, t, x0, y, z, 800, ink); C.text(ctx, e.time.ap, x0 + wT + 6, y - z * .46, z * .28, 700, ink); C.text(ctx, e.title, W / 2, y + lerp(27, 36, v), lerp(21, 26, v), 700, ink, 'center'); ctx.globalAlpha = 1; ctx.restore();
    },
    /** On its way out it shrinks to its own place in the group, if the group is what lies behind; else it sinks below the edge. */
    settle(c, l, u, out) {
      const o = out && S.home && C.home[R.who]; c.alpha = 1; R.kx = R.ky = 1; if (!o) return null; const g = u * u * (3 - 2 * u), e = c.eyes, was = [c.x, c.w, c.h, e.r, e.gap, e.y];
      c.x = lerp(o.x, c.x, g); c.y = lerp(o.y, l.y, g); c.w = lerp(o.w, c.w, g); c.h = lerp(o.h, c.h, g); e.r = lerp(o.eyes.r, e.r, g); e.gap = lerp(o.eyes.gap, e.gap, g); e.y = lerp(o.eyes.y, e.y, g); c.alpha = clamp(u / .22); R.kx = c.w / was[1]; R.ky = c.h / was[2];
      return () => { [c.x, c.w, c.h, e.r, e.gap, e.y] = was; c.alpha = 1; };
    },
    /** The mouth is the button: it shouts its own instruction until a hand is held over it. */
    face(ctx, b, l, q, sh, k) {
      const W = C.W, e = R.e, j = clamp(R.jaw.x, 0, 1.25); b.at(0, lerp(l.y - l.mouth, (l.y - l.mouth) / b.sy, k) * R.ky); const x = b.x + sh, y = b.oy, w = R.kx * l.mw * lerp(1.04 - (j - .8) * .16, .3, q), h = Math.max(0, R.ky * l.mh * lerp(.82 + (j - .8) * .5, 0, q * q)), dome = R.who === 'dome';
      if (h > 9) {
        ctx.fillStyle = C.INK; ctx.beginPath(); ctx.moveTo(x - w / 2, y - h * .12); ctx.bezierCurveTo(x - w * .5, y - h * .68, x + w * .5, y - h * .68, x + w / 2, y - h * .12); ctx.bezierCurveTo(x + w * .52, y + h * .72, x - w * .52, y + h * .72, x - w / 2, y - h * .12); ctx.fill();
        ctx.save(); ctx.clip(); C.oval(ctx, x + sh * 2, y + h * .62, w * .33, h * .3, '#FF7C97'); const word = R.held || R.nudge > 0 ? 'Keep holding' : 'Hold to stop'; ctx.globalAlpha = clamp(1.4 - q * 1.5); C.text(ctx, word, x, y + 3, C.fit(word, Math.min(32, l.mw * .118), 700, w * .8), 700, '#FFFFFF', 'center'); ctx.globalAlpha = 1; ctx.restore();
      } else { ctx.strokeStyle = C.INK; ctx.lineWidth = 9 * R.kx; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(x - w / 2, y); ctx.quadraticCurveTo(x, y + 22 * R.kx, x + w / 2, y); ctx.stroke(); }
      if (!R.on) return; ctx.globalAlpha = clamp(1 - q * 3); C.text(ctx, `Tap to snooze ${e.snooze || 10} min`, W / 2, l.tap, lerp(20, 23, l.v), 700, dome ? C.pal().onDome : '#FFFFFF', 'center'); ctx.globalAlpha = 1;
    }
  };
})();
