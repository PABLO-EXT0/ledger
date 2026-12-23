/* Jelly: ringing. The number boils and the ground beats. Hold it and it is squeezed flat until it gives up; tap and it melts away for a while. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, esc } = J, { clamp, Spring } = K, acts = J.acts, N = J.N, HOLD = 1.2;
  let root, r0 = null, back = 'home', hold = 0, held = false, beat = 0, last = -1, going = '', since = 0; const press = new Spring(0, 260, 13), drops = [], beatEl = $('#beat');
  // one round drop of gel, used for everything that flies off
  const DROP = new Float32Array(N * 3).map((_, i) => i % 3 === 2 ? 1 / N : 0);
  const spit = (x, y, vx, vy, R) => { if (drops.length < 14) drops.push({ x, y, vx, vy, R, age: 0 }); };

  J.scene('ring', {
    area: () => r0?.kind === 'timer' ? 'timer' : 'alarms', notice: 'later', escape() {},
    up(el) {
      root = el; el.innerHTML = `<button class="stop plain" data-do="stop"><span class="who"></span><span class="hold"></span><b class="how">Hold to stop</b></button><button class="snooze plain" data-do="snooze"><span class="pill"></span></button>`;
      const s = $('.stop', el), z = $('.snooze', el); J.gummy($('.pill', el), 'mild', { r: 40, bevel: 27, seed: 3 }); $('.pill', el).append(J.make('<b></b>'));
      let t0 = 0; K.drag(s, { down(q) { if (going) return; held = true; t0 = performance.now(); const [x, y] = A.rect(s); A.runs.x.grab(x + q.x, y + q.y, 0.3); A.runs.x.touch.press = 1; J.sound?.touch(); K.buzz(10); }, move(q) { const [x, y] = A.rect(s); A.runs.x.pull(x + q.x, y + q.y, 0.25); }, up(q) { if (!held) return; held = false; A.runs.x.letGo(0, 0); if (going) return; if (!q.lost && performance.now() - t0 < 250) return acts.snooze(); if (hold > 0.05) { press.kick(-7); J.sound?.release(120); } } });
      s.addEventListener('keydown', e => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); if (!e.repeat) stop(); } }); z.addEventListener('click', () => {});
    },
    leave() { beatEl.style.opacity = 0; },
    enter() { hold = 0; held = false; press.set(0); going = ''; drops.length = 0; last = -1; beat = 0; since = 0; },
    show(el, d, enter) {
      if (!r0) return; const x = A.runs.x; if (enter) x.set(r0.kind === 'timer' ? '0:00' : r0.time.h, true); $('.who', el).innerHTML = `<b>${esc(r0.title)}</b><span>${r0.kind === 'timer' ? 'Time is up' : `${r0.time.text}, ${esc(r0.group)}`}</span>`; J.fitText($('.who b', el), A.W - 40);
      $('.pill b', el).textContent = `Tap to snooze ${r0.snooze} min`; $('.stop', el).setAttribute('aria-label', `Hold to stop ${r0.title}`); const l = A.look; beatEl.style.background = l.night ? K.mix(l.ground, l.hue, 0.34) : l.dark ? K.mix(l.ground, l.hue, 0.45) : K.mix(l.ground, l.hue, 0.42);
    },
    place() { const [x, y, w, h] = A.still($('.hold', root)), top = Math.min(h - 40, 256); return { x: [x + 14, y + (h - top) / 2, w - 28, top, { max: 0.8, tall: 1.28, breath: 0, skin: J.skinOn('gel', A.look.area), from: [A.W * 0.2, A.H * 0.4, A.W * 0.6, 60] }] }; },
    tick(dt) {
      const x = A.runs.x, calm = K.calm; beat += dt; since += dt; const pulse = Math.pow(0.5 + 0.5 * Math.sin(beat * 5.2 - 1.4), 1.6); beatEl.style.opacity = going ? 0 : (calm ? 0.35 : 0.12 + 0.88 * pulse) * (1 - hold * 0.8);
      if (!going) { hold = clamp(hold + (held ? dt / HOLD : -dt * 3.4)); press.to = held ? Math.min(1, 0.16 + hold * 0.86) : 0; if (hold >= 1) stop(); }
      press.step(dt); const s = press.x; x.foot = 0.5; x.sy = clamp(1 - s * 0.79, 0.17, 1.4); x.sx = 1 - s * 0.2; const boil = going || calm ? 0 : (0.45 + 0.55 * pulse) * (0.55 + s * 1.3); for (const f of x.figs) f.heat = boil;
      $('.how', root).textContent = hold > 0.5 ? 'Nearly' : 'Hold to stop'; $('.how', root).style.transform = `scale(${1 + s * 0.12})`;
      const n = Math.floor(beat / 1.208); if (n !== last && !going) { last = n; x.figs.forEach((f, i) => J.later(() => f.kick(-3.2 - Math.random() * 1.6, (Math.random() - 0.5) * 4), calm ? 0 : i * 40)); J.sound?.ring(r0?.kind === 'timer', n); K.buzz([60, 70, 60]); }
      if (!going && !calm && Math.random() < dt * (5 + s * 26) && x.figs.length) { const f = x.figs[Math.floor(Math.random() * x.figs.length)], j = Math.floor(Math.random() * N) * 3, px = f.x + f.m[0] * f.p[j], py = f.y + f.m[3] * f.p[j + 1]; spit(px, py, (Math.random() - 0.5) * 220 * (1 + s * 2), -160 - Math.random() * 260 * (1 - s * 0.6), 4 + Math.random() * 8); if (Math.random() < 0.4) J.sound?.pop(0.9 + Math.random() * 0.6, 0.16); }
      return true;
    }
  });
  // drops go on falling after the screen has gone
  A.fly = dt => { if (!drops.length) return false; fly(dt); return true; };
  function fly(dt) { for (const d of drops) { d.age += dt; d.vy += 1100 * dt; d.x += d.vx * dt; d.y += d.vy * dt; } for (let i = drops.length; i--;) if (drops[i].y > A.H + 30 || drops[i].age > 1.6) drops.splice(i, 1); }
  A.after = p => { if (!drops.length) return; const skin = A.runs.x.skin; for (const part of ['shade', 'body']) for (const d of drops) { const S = d.R * 10, v = clamp(Math.abs(d.vy) / 2600, 0, 0.35); p.draw({ pts: DROP, r: 0.1, m: [S * (1 - v * 0.6), 0, 0, S * (1 + v)], x: d.x, y: d.y, skin }, part); } };

  /* coming and going */
  L.on('ring', r => { r0 = r; if (A.scene !== 'ring') { back = A.scene; A.data0 = A.data; } J.unnote(); A.go('ring', { x: A.W / 2, y: A.H * 0.42 }); if (back === 'ring') back = 'home'; });
  function leave(ms) { J.later(() => { const x = A.runs.x; x.sy = x.sx = 1; x.foot = 1; for (const f of x.figs) f.heat = 0; if (L.ringing) { going = ''; return; } if (A.scene === 'ring') { A.runs.x.pours = true; A.go(back, { data: A.data0, x: A.W / 2, y: A.H * 0.45, keep: true }); } }, K.calm ? 0 : ms); }
  function stop() { // it gives up: flat, then everywhere
    if (going) return; going = 'stop'; held = false; const x = A.runs.x, [ , y, , h] = A.rect($('.hold', root)); x.touch = null; if (!K.calm) for (let i = 0; i < 14; i++) spit(A.W * (0.12 + 0.76 * (i / 13)), y + h / 2, (i - 6.5) * 46 + (Math.random() - 0.5) * 90, -220 - Math.random() * 420, 5 + Math.random() * 10); x.pour(A.W / 2, A.H + 60); J.sound?.splat(); K.buzz([20, 40, 60]); L.stop(); leave(300);
  }
  acts.stop = () => {}; // a press alone does nothing: it wants holding
  acts.snooze = () => { if (going || !L.ringing) return; going = 'snooze'; held = false; const x = A.runs.x; x.touch = null; press.to = 0.5; x.pour(A.W / 2, A.H + 40); J.sound?.melt(); K.buzz(20); const s = r0; L.snooze(); leave(330); if (!L.ringing) A.owed = null; void s; };
  L.on('stop', () => { if (A.scene === 'ring' && !going) leave(0); });
  A.ringing = () => r0; void icon;
})();
