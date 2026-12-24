/* Critters: paying. The frog's mouth opens until it is the whole screen: the amount lies on the tongue,
   its spots are the number pad, and six relatives on the lower lip wait to be fed. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, L = window.Ledger, S = C.stage, { clamp, lerp, mix, Spring } = K, TAU = Math.PI * 2;

  /* ---- the six who eat ---- */
  const FOLK = {
    Food: { form: 'pear', wide: .98, tall: 1.12, color: '#C8F05A', shade: '#93BE22', eyes: { r: .185, gap: .175, y: .74, pupil: .48, lid: .12, uneven: .16 }, mouthAt: { y: .4, w: .4, h: .5 } },
    Transport: { form: 'loaf', wide: 1.4, tall: .78, color: '#8FE6DA', shade: '#4DB7AB', eyes: { r: .15, gap: .26, y: .68, pupil: .5, lid: .3 }, mouthAt: { y: .34, w: .24, h: .3 }, feet: { gap: .32, r: .12 } },
    Bills: { form: 'block', wide: .94, tall: 1, color: '#FFE27A', shade: '#DDB233', eyes: { r: .16, gap: .19, y: .7, pupil: .56, lid: .34, slope: .3 }, mouthAt: { y: .33, w: .36, h: .34 }, feet: { gap: .22, r: .12 } },
    Health: { form: 'egg', wide: .92, tall: 1.14, color: '#D9F9C6', shade: '#9BCD80', eyes: { r: .2, gap: .2, y: .64, pupil: .42, lid: 0, uneven: .04 }, mouthAt: { y: .32, w: .26, h: .4 } },
    Shopping: { form: 'drop', wide: 1.2, tall: 1.16, color: '#A9E878', shade: '#6DB23E', eyes: { r: .15, gap: .13, y: .66, pupil: .55, lid: .22, uneven: .2, tilt: .2 }, mouthAt: { y: .34, w: .36, h: .36 } },
    Other: { form: 'ball', wide: .86, tall: .84, color: '#7FD8A4', shade: '#3F9E69', eyes: { r: .21, gap: .19, y: .6, pupil: .5, lid: .16, uneven: -.12 }, mouthAt: { y: .3, w: .26, h: .34 }, feet: { gap: .2, r: .12 } }
  };
  C.OVER = ['#FF8A73', '#DB4A36']; const PUFF = '#FFC04D';
  /** One of the six at a size: u is about its width in pixels. */
  C.folk = (name, u) => {
    const f = FOLK[name], w = u * f.wide, h = u * f.tall, c = new C.Critter({ seed: name.length * 97 + name.charCodeAt(1), form: f.form, w, h, color: f.color, shade: f.shade, fold: Math.max(3.5, u * .07), breath: .02, eyes: { ...f.eyes, r: f.eyes.r * u }, mouthAt: { ...f.mouthAt, tongue: '#FF7C97' }, feet: f.feet ? { gap: f.feet.gap, r: f.feet.r * u } : { gap: .2, r: u * .12 } });
    c.name = name; c.fill = new Spring(0, 60, 8); c.base = f; return c;
  };
  /** Lets a creature show how it stands with its limit: calm, puffed when near, red and dizzy when over. */
  C.fed = (c, lim, jump) => { const f = c.base; c.fill.to = lim.limit ? clamp(lim.part, 0, 1) : clamp(lim.spent / 2000, 0, .5); if (jump) c.fill.set(c.fill.to); c.color = lim.over ? C.OVER[0] : f.color; c.shade = lim.over ? C.OVER[1] : f.shade; c.dizzy = lim.over ? 1 : 0; c.puff = lim.near || lim.over ? 1 : 0; c.full = c.puff ? .5 : 0; c.lim = lim; };
  /** The belly, filled from the ground up. */
  C.belly = (ctx, c) => {
    const f = clamp(c.fill.x, 0, 1.05); if (f > .015) { ctx.save(); ctx.beginPath(); c.path(ctx, c.fold); ctx.clip(); const x = c.x + c.hx.x, y0 = c.y + c.hy.x - c.air, y = y0 - c.h * c.sy * f, k = c.ln.v * 1.5 + c.fill.v * 3; ctx.fillStyle = mix(c.color, c.shade, .55); ctx.beginPath(); ctx.moveTo(x - c.w, y0 + 9); ctx.lineTo(x - c.w, y + k); ctx.quadraticCurveTo(x, y - k - 3, x + c.w, y + 2); ctx.lineTo(x + c.w, y0 + 9); ctx.fill(); ctx.restore(); }
    if (c.puff) for (const s of [-1, 1]) { c.at(s * c.w * .36, c.h * (c.mouthAt.y + .02)); C.dot(ctx, c.ox, c.oy, c.w * .1, mix(c.color, c.shade, .75)); }
  };

  const E = C.spend = {
    title: 'Add an expense', digits: '', z: new Spring(0, 200, 24), folk: null, pops: [], from: 'home', acc: 0, keys: {}, nudge: new Spring(0, 420, 9),
    enter(from) { E.digits = ''; E.pops = []; E.from = from; E.phase = 'open'; E.z.k = 200; E.z.d = 24; if (!E.z.x) E.z.set(0); E.z.to = 1; if (K.calm) E.z.set(1); E.folk ||= L.CATS.map(c => C.folk(c, 52)); E.layout(); const m = L.money(); E.quick = m.quick.slice(0, 3); E.folk.forEach((c, i) => { C.fed(c, m.categories[i], true); c.pleasedT = 0; c.wantMouth = 0; c.mo.set(0); c.sleep = 0; }); E.fly = null; E.age = 0; },
    leave(at) { E.phase = 'shut'; E.z.to = 0; E.z.k = 260; E.z.d = 31; if (at === true || K.calm) { E.z.set(0); E.fly = null; } },
    layout() {
      const W = C.W, H = C.H, v = clamp((H - 600) / 244, 0, 1.36), l = E.l = { v }; l.band = lerp(54, 68, v); l.eye = lerp(17, 23, v); l.pad = lerp(292, 474, v); l.row = (H - l.pad - lerp(6, 14, v)) / 4; l.feet = l.pad - lerp(33, 38, v); l.lip = l.feet - 10; l.amount = lerp(136, 226, v); l.size = lerp(82, 132, v); l.quick = lerp(150, 262, v);
      const size = l.lab = 15, tw = L.CATS.map(c => C.width(c, size, 700)), min = 46, base = tw.map(t => Math.max(min, t + 7)), room = W - 12, sum = base.reduce((a, b) => a + b, 0), k = (room - sum) / 6; let x = 6; l.cols = base.map(w => { const q = { x, w: w + k }; x += w + k; return q; }); if (sum > room) { let y = 6; l.cols = base.map(w => { const q = { x: y, w: w * room / sum }; y += q.w; return q; }); }
      const u = lerp(46, 60, v); E.folk?.forEach((c, i) => { const f = c.base, q = l.cols[i], s = Math.min(u, (q.w + 8) / f.wide); c.w = s * f.wide; c.h = s * f.tall; c.fold = Math.max(3.5, s * .07); c.eyes.r = f.eyes.r * s; if (c.feet) c.feet.r = s * .12; c.x = q.x + q.w / 2; c.y = l.feet; });
    },
    mouthFrom() { if (S.page === C.home || E.from === 'home') { const l = C.home.l; return { x: C.W / 2, y: l.mouth, w: l.mouthW, h: l.mouthH }; } return C.pages.money.mouthAt(); },
    get value() { return +E.digits || 0; },
    key(k) {
      const p = E.keys[k]; if (p) p.kick(-5); if (k === 'del') { if (E.digits) { E.digits = E.digits.slice(0, -1); E.pops.pop(); C.voice.click(.7); } } else if (E.digits.length < 6 && !(k === '0' && !E.digits)) { E.digits += k; const s = new Spring(.4, 420, 17); s.to = 1; E.pops.push(s); C.voice.click(1 + E.digits.length * .12); }
      K.buzz(6); const n = E.value, open = n ? clamp(.3 + Math.log10(n) * .26) : 0; E.folk.forEach((c, i) => { c.wantMouth = open; c.st.kick(.5 + Math.random() * .5); }); S.sync();
    },
    pay(cat, amount, note) {
      const n = amount || E.value, i = L.CATS.indexOf(cat), c = E.folk[i]; if (!c) return;
      if (!n) { c.ln.kick(3); c.lookAt(C.W / 2, E.l.amount - 30, 1); E.nudge.kick(5); C.voice.down(1.2); return; }
      E.fly = { t: 0, text: L.fmt.num(n), c, x0: C.W / 2, y0: E.l.amount - E.l.size * .3, done: false }; const acc = E.acc; S.shut(); E.phase = 'feed'; E.z.to = 1; c.wantMouth = 1.1; E.folk.forEach(o => { if (o !== c) { o.wantMouth = 0; o.lookAt(c.x, c.y - c.h * .5, 1); } });
      L.spend({ amount: n, category: cat, note: note || '', account: acc });
    },
    act(k, v) { if (k === 'quick') { const q = E.quick[+v]; if (q) { E.digits = String(q.amount); E.pops = [...E.digits].map(() => new Spring(1, 420, 17)); E.pay(q.category, q.amount, q.note); } return true; } if (k === 'account') { const a = L.money().accounts; E.acc = (E.acc + 1) % a.length; C.voice.chirp(.7); S.sync(); return true; } return false; },
    press(k) { if (k.startsWith('key:')) (E.keys[k.slice(4)] ||= new Spring(0, 380, 14)).to = -1; else if (k === 'account') (E.keys.acc ||= new Spring(0, 380, 14)).to = -1; else if (k.startsWith('cat:')) E.folk[L.CATS.indexOf(k.slice(4))]?.poke(1); },
    release() { for (const k in E.keys) E.keys[k].to = 0; },
    keyAt(i) { const l = E.l, W = C.W, cw = (W - 24) / 3; return { x: 12 + cw * (i % 3 + .5), y: l.pad + l.row * ((i / 3 | 0) + .5), w: cw, h: l.row }; },
    hits(b) {
      const l = E.l, W = C.W; b.hit('close', 4, 4, 52, 50, 'Close'); b.say('amount', 60, l.amount - 40, W - 120, 24, E.digits ? `Amount ${L.fmt.num(E.value)}` : 'Type an amount');
      if (!E.digits) E.quick.forEach((q, i) => { const r = E.chip(i); b.hit('quick:' + i, r.x, l.quick - 2, r.w, 46, `${L.fmt.num(q.amount)} ${q.note || q.category} again`); });
      L.CATS.forEach((c, i) => { const q = l.cols[i]; b.hit('cat:' + c, q.x, l.feet - 66, q.w, 92, c); });
      ['1', '2', '3', '4', '5', '6', '7', '8', '9', 'acc', '0', 'del'].forEach((k, i) => { const q = E.keyAt(i); if (k === 'acc') b.hit('account', q.x - q.w / 2 + 3, q.y - q.h / 2 + 2, q.w - 6, q.h - 4, `Pay from ${L.money().accounts[E.acc].name}`); else b.hit('key:' + k, q.x - q.w / 2 + 3, q.y - q.h / 2 + 2, q.w - 6, q.h - 4, k === 'del' ? 'Delete' : k); });
    },
    chip(i) { const W = C.W, w = E.quick.map(q => C.width(`${L.fmt.num(q.amount)} ${q.note || q.category}`, 15.5, 600) + 24), sum = w.reduce((a, b) => a + b, 0) + 8 * (w.length - 1), k = Math.min(1, (W - 20) / sum); let x = (W - sum * k) / 2; for (let j = 0; j < i; j++) x += (w[j] + 8) * k; return { x, w: w[i] * k, k }; },
    step(dt) {
      E.age += dt; const fast = C.finger.down && E.phase === 'feed' ? 3 : 1; E.z.step(dt); E.nudge.step(dt); for (const k in E.keys) E.keys[k].step(dt); E.pops.forEach(p => p.step(dt));
      const spot = { x: C.W / 2, y: E.l.amount - E.l.size * .35 }; for (const c of E.folk) { c.fill.step(dt); c.step(dt, spot); }
      const f = E.fly; if (f) { f.t += dt * fast; if (f.t > .26 && !f.done) { f.done = true; f.c.wantMouth = 0; f.c.gulp(); f.c.pleasedT = .8; const lim = L.money().categories[L.CATS.indexOf(f.c.name)]; C.fed(f.c, lim); if (lim.over) f.c.pleasedT = 0; } if (f.t > .2 && f.t < .62) f.c.mw.to = 1 + Math.sin(f.t * 40) * .25; else f.c.mw.to = 1; if (f.t > .58 && E.phase === 'feed') { E.phase = 'shut'; E.z.to = 0; E.z.k = 260; E.z.d = 31; } }
      if (E.phase === 'shut' && E.z.x < .02 && S.sheet !== E) { E.z.set(0); E.fly = null; if (S.home) { C.home.lipF.kick(1.6); C.home.frog.st.kick(-2); } return false; }
    },
    draw(ctx) {
      const p = C.pal(), l = E.l, W = C.W, H = C.H, z = clamp(E.z.x, 0, 1.06), o = E.mouthFrom(); if (z <= .01) return;
      const a = z * z * (3 - 2 * Math.min(1, z)), cx = lerp(o.x, W / 2, a), top = lerp(o.y - o.h * .4, -H * .1, a), bot = lerp(o.y + o.h * .5, H * 1.1, a), hw = lerp(o.w / 2, W * .86, a);
      ctx.save(); ctx.beginPath(); C.gape(ctx, cx, top, bot, hw); if (z < .995) { ctx.lineWidth = 13; ctx.strokeStyle = p.frogFold; ctx.stroke(); ctx.fillStyle = C.INK; ctx.fill(); ctx.clip(); }
      else { ctx.fillStyle = C.INK; ctx.fillRect(0, 0, W, H); }
      ctx.globalAlpha = 1; if (a > .22) E.inside(ctx, p, l, W, H, z); const dark = clamp((.62 - a) / .4); if (dark > 0) { ctx.globalAlpha = dark; ctx.fillStyle = C.INK; ctx.fillRect(0, 0, W, H); ctx.globalAlpha = 1; } ctx.restore();
    },
    inside(ctx, p, l, W, H, z) {
      const push = (1 - Math.min(1, z)) * 60, n = E.digits ? L.fmt.num(E.value) : '0';
      /* the tongue with the amount */
      const ty = l.band + lerp(24, 40, l.v) + push * .4, tw = W * .95; const dim = L.part === 'night', TG = dim ? '#E2667F' : '#FF7C97'; ctx.fillStyle = dim ? '#A83250' : '#D9466B'; C.blob(ctx, W / 2 + 4, ty + 306, tw, 612, tw * .44); ctx.fill(); ctx.fillStyle = TG; C.blob(ctx, W / 2 - 3, ty + 300, tw - 8, 600, tw * .44); ctx.fill();
      ctx.strokeStyle = dim ? '#C44C68' : '#E95D7F'; ctx.lineWidth = 5; ctx.lineCap = 'round'; ctx.beginPath(); ctx.moveTo(W / 2, l.amount + lerp(16, 30, l.v)); ctx.lineTo(W / 2, l.lip); if (E.digits && !E.fly) ctx.stroke();
      if (!E.fly) {
        const size = C.fit(n, l.size, 800, W * .74), wT = C.width(n, size, 800); let x = W / 2 - wT / 2 + E.nudge.x * 6, d = 0; ctx.globalAlpha = E.digits ? 1 : .5;
        for (const ch of n) { const w = C.width(ch, size, 800), s = /\d/.test(ch) && E.digits ? clamp(E.pops[d++]?.x ?? 1, .3, 1.3) : 1; ctx.save(); ctx.translate(x + w / 2, l.amount); ctx.scale(s, s); C.text(ctx, ch, 0, 0, size, 800, C.INK, 'center'); ctx.restore(); x += w; } ctx.globalAlpha = 1;
        if (!E.digits) E.quick.forEach((q, i) => { const r = E.chip(i), s = 15.5 * r.k; C.blob(ctx, r.x + r.w / 2, l.quick + 21, r.w, 38, 19); ctx.fillStyle = dim ? '#F2A9B8' : '#FFC1CE'; ctx.fill(); const t1 = L.fmt.num(q.amount), t2 = q.note || q.category, w1 = C.width(t1, s, 800), w2 = C.width(t2, s, 600), x0 = r.x + (r.w - w1 - w2 - 5) / 2; C.text(ctx, t1, x0, l.quick + 26.5, s, 800, C.INK); C.text(ctx, t2, x0 + w1 + 5, l.quick + 26.5, s, 600, C.INK); });
      }
      /* the lower lip, its spots, and those who wait on it */
      const lip = l.lip + push; ctx.fillStyle = p.frogFold; ctx.beginPath(); ctx.moveTo(-9, lip - 14); ctx.quadraticCurveTo(W / 2, lip + 12, W + 9, lip - 14); ctx.lineTo(W + 9, H + 9); ctx.lineTo(-9, H + 9); ctx.fill(); ctx.fillStyle = p.frog; ctx.beginPath(); ctx.moveTo(-9, lip - 5); ctx.quadraticCurveTo(W / 2, lip + 21, W + 9, lip - 5); ctx.lineTo(W + 9, H + 9); ctx.lineTo(-9, H + 9); ctx.fill();
      ['1', '2', '3', '4', '5', '6', '7', '8', '9', 'acc', '0', 'del'].forEach((k, i) => {
        const q = E.keyAt(i), s = 1 + (E.keys[k]?.x || 0) * .09, down = (E.keys[k]?.x || 0) < -.3, r = K.random(i * 31 + 7), w = Math.min(q.w - 12, 118) * (.94 + r() * .1), h = (q.h - 9) * (.94 + r() * .06), y = q.y + push * 1.5; ctx.save(); ctx.translate(q.x + (r() - .5) * 5, y); ctx.rotate((r() - .5) * .1); ctx.scale(s * (down ? 1.04 : 1), s);
        ctx.fillStyle = down ? p.gold : p.frogFold; ctx.beginPath(); ctx.ellipse(0, 0, w / 2, h / 2, 0, 0, TAU); ctx.fill(); ctx.restore(); const ink = down ? C.INK : '#FFFFFF';
        if (k === 'acc') { const a = L.money().accounts[E.acc]; C.text(ctx, 'from', q.x, y - 5, 14, 600, ink, 'center'); C.text(ctx, a.name, q.x, y + 14, 18, 700, ink, 'center'); } else if (k === 'del') { ctx.fillStyle = ink; ctx.beginPath(); ctx.moveTo(q.x - 19, y); ctx.lineTo(q.x - 7, y - 12); ctx.lineTo(q.x + 15, y - 12); ctx.lineTo(q.x + 15, y + 12); ctx.lineTo(q.x - 7, y + 12); ctx.closePath(); ctx.lineJoin = 'round'; ctx.lineWidth = 4; ctx.strokeStyle = ink; ctx.stroke(); ctx.fill(); C.icon.cross(ctx, q.x + 4, y, 17, down ? p.gold : p.frogFold); } else { const z2 = lerp(34, 42, l.v); C.text(ctx, k, q.x, y + z2 * .35, z2, 700, ink, 'center'); }
      });
      E.folk.forEach((c, i) => { c.y = l.feet + push - (i % 2 ? 0 : 0); C.oval(ctx, c.x + 3, c.y + 1, c.w * .5, 4.5, p.frogFold); c.draw(ctx, C.belly); C.text(ctx, c.name, c.x, l.feet + 20 + push, C.fit(c.name, l.lab, 700, l.cols[i].w - 2), 700, p.onFrog, 'center'); });
      const f = E.fly; if (f && f.t < .3) { const u = clamp(f.t / .27), c = f.c; c.at((c.mouthAt.x || 0) * c.w, c.mouthAt.y * c.h); const x = lerp(f.x0, c.ox, u * u), y = lerp(f.y0, c.oy, u * u) - Math.sin(u * Math.PI) * 60, s = lerp(l.size * .7, 11, u); C.text(ctx, f.text, x, y + s * .35, C.fit(f.text, s, 800, W * .74), 800, C.INK, 'center'); }
      /* the upper lip with the frog's own eyes, watching */
      const b = l.band - push; ctx.fillStyle = p.frog; ctx.beginPath(); ctx.moveTo(-9, -99); ctx.lineTo(W + 9, -99); ctx.lineTo(W + 9, b + 16); ctx.quadraticCurveTo(W / 2, b - 16, -9, b + 16); ctx.fill(); ctx.lineWidth = 7; ctx.strokeStyle = p.gold; ctx.beginPath(); ctx.moveTo(-9, b + 17); ctx.quadraticCurveTo(W / 2, b - 15, W + 9, b + 17); ctx.stroke();
      const fr = C.home.frog, bt = fr.blinkT, bl = bt < 0 ? 0 : bt < .08 ? bt / .08 : bt < .11 ? 1 : 1 - clamp((bt - .11) / .13), look = C.finger.down ? clamp((C.finger.x - W / 2) / W * 2, -1, 1) : 0; if (!S.home) fr.step(.016);
      for (const s of [-1, 1]) C.eye(ctx, W / 2 + s * l.eye * 1.9, b - l.eye * 1.24, l.eye * (s > 0 ? 1.06 : 1), l.eye * 1.1, { lid: Math.max(E.fly ? .0 : .2, bl), low: 0, slope: 0, gx: look * .8, gy: .8, pr: l.eye * .52, joy: 0, lidColor: mix(p.frog, p.frogFold, .5), line: p.frogFold, white: '#FFFFFF', ink: C.INK });
      C.icon.cross(ctx, 30, 29 - push, 25, p.onFrog);
    }
  };
  /** An open mouth between two heights. */
  C.gape = (ctx, x, top, bot, hw) => { const m = lerp(top, bot, .3); ctx.moveTo(x - hw, m); ctx.bezierCurveTo(x - hw * .8, top - (m - top) * .2, x + hw * .8, top - (m - top) * .2, x + hw, m); ctx.bezierCurveTo(x + hw * .98, bot + (bot - m) * .16, x - hw * .98, bot + (bot - m) * .16, x - hw, m); ctx.closePath(); };
})();
