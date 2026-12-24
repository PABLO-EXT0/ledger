/* Machine: ringing. Two bells and a hammer, a beacon, the snooze bar and the red mushroom button that has to be held. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, Spring, frames } = Kit, S = M.sound, { el, move } = M, { px, field, cover, shade, edge, sm, MAT, recipes: r } = M, TAU = Math.PI * 2, HOLD = 1.2, N = 12;

  addEventListener('keydown', e => { if (e.key === 'Tab') document.documentElement.classList.add('kb'); }); addEventListener('pointerdown', () => document.documentElement.classList.remove('kb'));
  /* a bell seen from the front: a nickel dome with a turned rim, held by one nut */
  r.bell = (g, w, h, o, pad) => {
    const c = w / 2, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -3) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 1.5); });
    M.ground([0.02, 0.04, 0.033], 0.8); field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - c); if (!a) return 0; const t = q / c, s = 0.12 + 0.95 * t ** 1.5 * (1 - sm(0.84, 0.90, t)) + sm(0.88, 0.93, t) * (0.15 + 2.6 * sm(0.93, 1.03, t)) - 0.7 * sm(0.85, 0.88, t) * (1 - sm(0.88, 0.91, t)); px.lit(MAT.nickel, x / q * s, y / q * s, 1); if (M.L.glow === 1) { px.mul(1.9); px.add([1, 0.45, 0.12], 0.03); } return a; }); M.ground(null);
    const hub = c * 0.17; field(g, c - hub - 1, c - hub - 1, 2 * hub + 2, 2 * hub + 2, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - hub); if (!a) return 0; const t = q / hub; px.lit(MAT.brass, x / q * (0.3 * t + 2 * sm(0.7, 1, t)), y / q * (0.3 * t + 2 * sm(0.7, 1, t)), 1); return a; }); g.save(); g.translate(c, c); r.screwAt(g, hub * 0.6, 0.6); g.restore();
  };
  /* the hammer: a flat steel arm with a brass head, standing up; it turns about its foot */
  r.hammer = (g, w, h, o, pad) => {
    const c = w / 2, R = o.R; g.fillStyle = `rgba(0,10,6,${M.L.shadow})`; g.beginPath(); g.roundRect(c - 1, R, 7, h - R, 3); g.fill(); g.beginPath(); g.arc(c + 3.5, R + 5, R, 0, TAU); g.fill();
    field(g, c - 4, R, 8, h - R, (X, Y) => { const d = Math.abs(X - c) - 3; if (d > 0.5) return 0; px.lit(MAT.nickel, (X - c) * 0.35, 0.1, 1); return cover(d); }); field(g, c - R, 0, 2 * R, 2 * R, (X, Y) => { const x = X - c, y = Y - R, q = Math.hypot(x, y), a = cover(q - R); if (!a) return 0; const t = Math.min(0.99, q / R), k = 1 / Math.max(0.08, Math.sqrt(1 - t * t)); px.lit(MAT.brass, x / R * k, y / R * k, 1); return a; });
    g.save(); g.translate(c, h - 9); r.screwAt(g, 8, 1); g.restore();
  };
  /* the well of the big button, with holes for its lamps */
  r.collar = (g, w, h, o, pad) => {
    const c = w / 2, f = (x, y) => Math.hypot(x, y) - c, ri = o.ri; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -3) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.9); });
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - c); if (!a) return 0; if (q < ri) { px.set(0.002, 0.002, 0.002); return a; } const s = 2.4 * sm(c - 6, c + 0.5, q) - 1.6 * (1 - sm(ri, ri + 5, q)); px.lit(MAT.bakelite, x / q * s, y / q * s, 1); return a; });
  };
  r.mushroom = (g, w, h, o, pad) => {
    const c = w / 2, m = { ...MAT.red, soft: 0.16 }, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -3) return 0; px.set(0, 0, 0); return shade(f, x, y, 1.6, 1.3); });
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - c); if (!a) return 0; const t = q / c, s = 0.55 * t ** 1.2 + 2.3 * sm(0.80, 1.02, t) ** 1.7; px.lit(m, x / q * s, y / q * s, 1); if (M.L.glow) px.add(M.hex('#ff3b28'), 0.16 * M.L.glow * (1 - t * t)); return a; });
  };

  class Ring {
    build(W, H) {
      this.off?.(); this.off = null; this.el = null; this.W = W; this.H = H; this.up = false; this.free();
      M.later(() => { if (!this.el) this.make(true); }); if (L.ringing) this.show(L.ringing);
    }
    make(lazy) {
      const was = M.lazy; M.lazy = lazy; try {
        const { W, H } = this, e = this.el = el('div', 'ringing'), p = this.panel = el('div', 'rpanel'), m = W >= 380 ? 14 : 12, CW = W - 2 * m; e.setAttribute('role', 'alertdialog'); this.sp = new Spring(0, 230, 24); e.append(p); this.beam = el('div', 'beam'); const bw = el('div', 'beamw'); this.beam.style.cssText = `width:${H * 2.1}px;height:${H * 2.1}px;margin:${-H * 1.05}px`; bw.append(this.beam); p.append(bw);
        const t = clamp((H - 600) / 230), D = Math.round(94 + 44 * t), ty = Math.round(10 + 14 * t), gap = Math.round(D * 0.30), ch = Math.round(66 + 28 * t), nh = Math.round(24 + 6 * t), sh = Math.round(66 + 10 * t), g1 = 12 + 10 * t; let y = ty; this.D = D;
        this.bells = [W / 2 - gap / 2 - D, W / 2 + gap / 2].map(x => { const b = el('div', 'abs bellb'); b.style.cssText = `left:${x}px;top:${y}px;width:${D}px;height:${D}px`; b.append(M.put('bell', D, D, { pad: 22 }).el); p.append(b); return b; });
        const R = Math.round(gap * 0.36), hl = Math.round(D * 0.80); this.ham = el('div', 'abs'); this.ham.style.cssText = `left:${W / 2 - R - 8}px;top:${y + D * 0.36}px;width:${2 * R + 16}px;height:${hl}px;transform-origin:50% ${hl - 9}px`; this.ham.append(M.put('hammer', 2 * R + 16, hl, { R }).el); p.append(this.ham); y += D + g1 + 12;
        const inner = CW - 12, g = 2.5, cd = 13, ap = Math.round(inner * 0.14), dw = Math.floor((inner - cd - ap - 5 * g) / 4 * 2) / 2, FIG = M.FIGURES; this.clock = new M.Flaps({ cells: [{ w: dw, set: FIG }, { w: dw, set: FIG }, { w: cd, dots: 1 }, { w: dw, set: FIG }, { w: dw, set: FIG }, { w: ap, low: 1, set: [' ', 'AM', 'PM'], fs: Math.round(ap * 0.74) }], h: ch, gap: g, fs: Math.round(ch * 1.06), split: 2, notch: 4 });
        p.append(M.put('frame', CW, ch + 12, { pad: 14, f: 6, r: 9 }).at(m, y).el, move(this.clock.el, m + (CW - this.clock.w) / 2, y + 6)); y += ch + 12 + 8;
        const nw = Math.floor((CW - 10 - 15 * 1.6) / 16 * 2) / 2; this.names = new M.Flaps({ cells: Array.from({ length: 16 }, () => ({ w: nw })), h: nh, gap: 1.6, fs: Math.round(nh * 0.94), split: 1, notch: 1.5 }); p.append(M.put('frame', CW, nh + 10, { pad: 12, f: 5, r: 7 }).at(m, y).el, move(this.names.el, m + (CW - this.names.w) / 2, y + 5)); y += nh + 10 + g1;
        this.snz = M.keyAt(p, m, y, { w: CW, h: sh, c: 'ivory', html: '', cls: 'ivory snz', r: 9, wall: 8, bevel: 6, hook: 'snooze' }, () => L.snooze()); y += sh;
        const room = H - y - 14, B = Math.round(Math.min(room - 40, CW * 0.68, 256)), bx = (W - B) / 2, by = y + (room - B - 26) / 2 + 4, ri = B / 2 - 25, K = 2 * ri - 8; this.K = K; p.append(M.put('collar', B, B, { pad: 16, ri }).at(bx, by).el); this.lamps = Array.from({ length: N }, (_, i) => { const a = i / N * TAU, l = new M.Lamp('red', 14, { halo: 3.2 }); move(l.el, W / 2 + Math.sin(a) * (B / 2 - 13) - 7, by + B / 2 - Math.cos(a) * (B / 2 - 13) - 7); p.append(l.el); return l; });
        const s = this.stop = el('button', 'abs mush'); s.type = 'button'; s.dataset.do = 'stop'; s.setAttribute('aria-label', 'Hold to stop'); s.style.cssText = `left:${(W - K) / 2}px;top:${by + (B - K) / 2}px;width:${K}px;height:${K}px`; this.cap = el('span', 'abs mcap'); this.cap.append(M.put('mushroom', K, K, { pad: 22 }).el, el('b', '', 'Stop')); s.append(this.cap); p.append(s); const lg = el('span', 'abs hold', 'Hold to stop'); lg.style.cssText = `left:0;right:0;text-align:center;top:${by + B + 12}px`; p.append(lg);
        s.addEventListener('contextmenu', q => q.preventDefault()); s.addEventListener('pointerdown', q => { if (q.button > 0 || !this.up) return; this.held = q.pointerId; S.key(1.4); Kit.buzz(20); }); const end = q => { if (q.pointerId === this.held) { this.held = null; S.keyUp(); } }; addEventListener('pointerup', end); addEventListener('pointercancel', end); s.addEventListener('keydown', q => { if (q.key === 'Enter' || q.key === ' ') { q.preventDefault(); if (this.up && !q.repeat) L.stop(); } });
        this.press = new Spring(0, 420, 24); this.fill = 0; this.lit = 0; M.stage.append(e); this.draw();
      } finally { M.lazy = was; }
    }
    free() { for (const e of this.shut || []) e.inert = false; this.shut = null; }
    show(q) {
      if (!this.el) this.make(false); M.fresh(this.el); M.hush?.(); M.stage.append(this.el); this.up = true; this.quiet = false; this.held = null; this.fill = 0; this.q = q; const tm = this.tm = q.kind === 'timer'; this.el.style.setProperty('--beam', tm ? '88,170,255' : '255,150,50'); this.el.style.pointerEvents = 'auto'; this.el.inert = false; this.el.setAttribute('aria-label', `${q.title} is ringing`);
      this.shut ||= [...M.stage.children].filter(e => e !== this.el && !e.inert); for (const e of this.shut) e.inert = true;
      this.clock.set(tm ? [' ', '0', '0', '0', ' '] : [...q.time.h.replace(':', '').padStart(4, ' '), q.time.ap]); this.names.set([...M.cut(q.title, 16).padEnd(16)]); this.snz.label.innerHTML = '<b>Snooze</b><span></span>'; this.snz.label.lastChild.textContent = `${q.snooze} min`; this.snz.el.setAttribute('aria-label', `Snooze ${q.snooze} min`);
      this.sp.to = 1; this.sp.d = 24; this.wait = 0; this.t = 0; this.next = 0.15; this.side = 0; this.hit = [0, 0]; if (Kit.calm) this.sp.set(1); else S.slide(); this.draw(); this.off ||= frames(dt => this.step(dt)); this.stop.focus({ preventScroll: true });
    }
    hide(stopped) { if (!this.up) return; this.up = false; this.quiet = true; this.held = null; this.el.style.pointerEvents = 'none'; this.el.inert = true; this.free(); this.wait = stopped ? 0.34 : 0.08; if (stopped) { S.ringOut(); Kit.buzz(40); } this.stop.blur(); }
    step(dt) {
      this.t += dt; const s = this.sp;
      if (!this.up) { this.wait -= dt; if (this.wait <= 0) { s.to = 0; s.d = 30; if (Kit.calm) s.set(0); } }
      s.step(dt); if (s.to === 1 && s.x > 1 && s.v > 0) { if (s.v > 1.2) { S.thud(1); s.x = 1; s.v *= -0.16; } else s.set(1); }
      if (this.up && this.t > this.next) { // the hammer: a run of strokes, a short breath, again; a timer rings in short pairs
        this.side = 1 - this.side; this.hit[this.side] = 1; S.bell(this.side, 0.5, 0.8); const beat = this.tm ? 0.13 : 0.085, run = this.tm ? 0.55 : 1.5, all = this.tm ? 1.25 : 2.1; if (this.side) Kit.buzz(this.tm ? 40 : 60); this.next = this.t + beat; if ((this.t % all) > run) this.next = (Math.floor(this.t / all) + 1) * all;
      }
      if (this.held != null && this.up) { this.fill = Math.min(1, this.fill + dt / HOLD); if (this.fill >= 1) { this.show1(); L.stop(); } } else if (this.up) this.fill = Math.max(0, this.fill - dt / 0.35);
      this.press.to = this.held != null ? 1 : 0; this.press.step(dt); for (const i of [0, 1]) this.hit[i] *= Math.exp(-dt / 0.09); this.draw();
      if (!this.up && s.to === 0 && s.x < 0.004) { this.off = null; this.el.style.visibility = 'hidden'; for (const l of this.lamps) l.set(false, true); this.lit = 0; this.fill = 0; return false; }
    }
    show1() { const n = Math.floor(this.fill * N + 0.001); if (n === this.lit) return; if (n > this.lit) { S.tick(1.2); Kit.buzz(8); } this.lit = n; this.lamps.forEach((l, i) => l.set(i < n)); }
    draw() {
      const x = this.sp.x, k = this.up && !Kit.calm ? 1 : 0, h = this.hit || [0, 0], a = Math.max(h[0], h[1]) * k * (1 - this.fill * 0.5), sx = (Math.random() - 0.5) * 1.5 * a, sy = (Math.random() - 0.5) * 1.1 * a; this.el.style.visibility = x < 0.004 && !this.up ? 'hidden' : 'visible';
      this.el.style.transform = `translateY(${((x - 1) * (this.H + 10)).toFixed(1)}px)`; this.panel.style.transform = `translate(${sx.toFixed(2)}px,${sy.toFixed(2)}px)`; this.bells.forEach((b, i) => { b.style.transform = `translate(${((i ? 1 : -1) * h[i] * 3.5).toFixed(2)}px,${(-h[i] * 1.2).toFixed(2)}px) rotate(${((i ? 1 : -1) * h[i] * 1.6).toFixed(2)}deg)`; });
      this.ham.style.transform = `rotate(${this.up ? ((this.side ? 1 : -1) * (6 + 11 * h[this.side])).toFixed(1) : 0}deg)`; if (!Kit.calm) this.beam.style.transform = `rotate(${((this.t || 0) * 95 % 360).toFixed(1)}deg)`; this.beam.style.opacity = this.up ? 1 : 0.25; const p = clamp(this.press.x, -0.1, 1.05); this.cap.style.transform = `translateY(${(p * 5).toFixed(1)}px) scale(${(1 - p * 0.045).toFixed(4)})`; this.show1();
    }
  }
  const R = M.ring = new Ring(); L.on('ring', q => R.show(q)); L.on('stop', () => R.hide(true)); L.on('snooze', () => R.hide(false));
})();
