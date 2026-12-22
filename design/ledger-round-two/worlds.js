/* Worlds: the four areas are planets in one small system. Tap one and it swings in close; its light, moons or ring show the numbers. */
const Worlds = (() => {
  const hash = (x, y, s) => { let h = Math.imul(x, 374761393) + Math.imul(y, 668265263) + Math.imul(s, 974634777); h = Math.imul(h ^ h >>> 13, 1274126177); return ((h ^ h >>> 16) >>> 0) / 4294967296; };
  const noise = (x, y, w, s) => { const i = Math.floor(x), j = Math.floor(y), f = x - i, g = y - j, u = f * f * (3 - 2 * f), v = g * g * (3 - 2 * g), a = ((i % w) + w) % w, b = (a + 1) % w; const p = hash(a, j, s), q = hash(b, j, s), r = hash(a, j + 1, s), t = hash(b, j + 1, s); return p + (q - p) * u + (r - p) * v + (p - q - r + t) * u * v; };
  const fbm = (x, y, w, s, n = 5) => { let t = 0, a = 0.5; for (let i = 0; i < n; i++) { t += a * noise(x, y, w, s + i); x *= 2; y *= 2; w *= 2; a *= 0.5; } return t; };
  const mix = (a, b, t) => a.map((v, i) => v + (b[i] - v) * t), ramp = (stops, t) => { t = Math.max(0, Math.min(0.9999, t)) * (stops.length - 1); const i = Math.floor(t); return mix(stops[i], stops[i + 1], t - i); };
  const SKIN = {
    alarms: (u, v) => { const w = fbm(u * 6, v * 5, 6, 3), d = fbm(u * 12 + w * 3, v * 14 + w * 4, 12, 9); return ramp([[92, 40, 24], [186, 92, 44], [232, 156, 84], [250, 206, 140], [255, 236, 200]], d * 1.5 - 0.3 + w * 0.25); },
    routine: (u, v) => { const l = fbm(u * 5, v * 4, 5, 21), c = fbm(u * 8 + l * 2, v * 13, 8, 40), sea = ramp([[6, 58, 82], [14, 116, 138], [62, 184, 184]], l * 1.5 - 0.25), k = Math.max(0, Math.min(1, (c - 0.5) * 6)); return mix(l > 0.56 ? mix(sea, [214, 196, 140], Math.min(1, (l - 0.56) * 14)) : sea, [246, 253, 252], k * 0.9); },
    money: (u, v) => { const w = fbm(u * 5, v * 6, 5, 60), b = fbm(3, v * 11 + w * 1.3, 99, 70, 4), e = fbm(u * 9 + w * 2, v * 40, 9, 80, 3); return ramp([[118, 34, 66], [196, 70, 92], [240, 128, 116], [255, 190, 160], [255, 226, 204]], b * 1.35 - 0.18 + (e - 0.5) * 0.35); },
    timer: (u, v) => { const n = fbm(u * 7, v * 6, 7, 90); let c = 150 + n * 95; for (let i = 0; i < 26; i++) { const x = hash(i, 1, 5), y = 0.12 + hash(i, 2, 5) * 0.76, r = 0.012 + hash(i, 3, 5) ** 3 * 0.06; let dx = Math.abs(u - x); dx = Math.min(dx, 1 - dx) * 2 * Math.sin(Math.PI * v); const d = Math.hypot(dx, v - y) / r; if (d < 1.25) c += d < 1 ? -34 * (1 - d * 0.5) : 30 * (1.25 - d) * 4; } return [c, c * 0.97, c * 0.92]; }
  };
  const GLOW = { alarms: [255, 190, 110], routine: [120, 240, 240], money: [255, 150, 150], timer: [200, 200, 210] };
  const base = {}; // colour of every pixel, before light
  function paint(cv, k, light) {
    const S = cv.width, R = S / 2 * (k === 'money' ? 0.6 : 0.96), c = S / 2, g = cv.getContext('2d'), img = g.createImageData(S, S), D = img.data;
    const col = base[k + S] ||= new Float32Array(S * S * 3), first = !col.done, tilt = k === 'money' ? 0.35 : 0.2;
    for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) {
      const X = (x - c) / R, Y = (y - c) / R, q = X * X + Y * Y; if (q > 1.02) continue;
      const Z = Math.sqrt(Math.max(0, 1 - q)), i = y * S + x;
      if (first) { const a = X * Math.cos(tilt) + Y * Math.sin(tilt), b = Y * Math.cos(tilt) - X * Math.sin(tilt); const rgb = SKIN[k](Math.atan2(a, Z) / 6.2832 + 0.5, Math.acos(Math.max(-1, Math.min(1, -b))) / Math.PI); col.set(rgb, i * 3); }
      const l = X * light[0] + Y * light[1] + Z * light[2], lit = Math.max(0, Math.min(1, l * 1.25 + 0.06)), rim = (1 - Z) ** 3 * Math.max(0, l + 0.35) * (k === 'timer' ? 0.25 : k === 'alarms' ? 0.5 : 0.95), al = Math.min(1, (1 - Math.sqrt(q)) * R + 0.5);
      for (let n = 0; n < 3; n++) D[i * 4 + n] = col[i * 3 + n] * (0.035 + lit) + GLOW[k][n] * rim;
      D[i * 4 + 3] = 255 * Math.max(0, al);
    }
    col.done = true; g.putImageData(img, 0, 0);
    return { g, c, R };
  }
  function ring(cv, left) { // the part of the month's budget still left stays bright
    const { g, c, R } = paint(cv, 'money', [0.62, -0.42, 0.66]), T = -0.32;
    const arc = (a, b) => [[1.32, 0.05], [1.42, 0.1], [1.55, 0.05]].forEach(([r, w], n) => { for (const [f, t, col] of [[0, left, ['#ffb39a', '#ffd9c4', '#ff9c94'][n]], [left, 1, '#6b3a48']]) { const s = Math.max(a, f), e = Math.min(b, t); if (s < e) { g.beginPath(); g.ellipse(c, c, R * r, R * r * 0.26, T, s * 6.2832, e * 6.2832); g.lineWidth = R * w; g.strokeStyle = col; g.stroke(); } } });
    g.globalCompositeOperation = 'destination-over'; arc(0.5, 1); g.globalCompositeOperation = 'source-over'; arc(0, 0.5);
  }
  const HOME = { alarms: [80, 15.5, 96, 0], routine: [19, 46.5, 38, 0], money: [77, 65, 60, 0], timer: [19, 84.5, 27, 0] };
  const FULL = { alarms: [50, -4, 128, 132], routine: [50, -4, 128, 132], money: [50, 3, 150, 118], timer: [50, 0, 104, 0] };
  const stars = Array.from({ length: 90 }, (_, i) => `<circle cx="${(hash(i, 7, 1) * 390).toFixed(1)}" cy="${(hash(i, 8, 1) * 844).toFixed(1)}" r="${(0.4 + hash(i, 9, 1) ** 4 * 1.3).toFixed(2)}" opacity="${(0.25 + hash(i, 4, 1) * 0.6).toFixed(2)}"/>`).join('');
  /* a point on the arc of light under the close planet */
  const on = (p, r = 74) => { const a = Math.PI * (0.7 - 0.4 * p); return `left:calc(50% + ${(Math.cos(a) * r).toFixed(2)}cqw);top:calc(-4cqh + ${(Math.sin(a) * r).toFixed(2)}cqw)`; };
  const moons = app => {
    if (app.tab === 'alarms') { const l = app.ringsOn(0), T = clock.T(), at = m => Math.max(0, Math.min(1, (m - 300) / 1290)); return `<i class="now" style="${on(at(T))}"></i>` + l.map(r => `<i class="dot ${r.min < T ? 'past' : r.skip ? 'skip' : ''} ${r.a.g ? '' : 'only'}" style="${on(at(r.min))}"></i>`).join(''); }
    if (app.tab === 'routine') { const l = SLOTS.flatMap(([k]) => app.items(k).filter(p => !p.opt).map(p => [p, k])); return l.map(([p, k], i) => { const st = app.log(p, k), key = p.id + ':' + k; return `<button type="button" class="moon ${st || ''}" data-k="mo${key}" data-a="tick" data-v="${key}" aria-label="${esc(p.name)}, ${st === 'done' ? 'done' : 'not done'}" style="${on((i + 0.5) / l.length)}"></button>`; }).join(''); }
    return '';
  };
  const say = (app, L) => ({
    alarms: L.alarms.n ? `${L.alarms.t}, ${L.alarms.l}` : 'No alarm coming up',
    routine: L.routine.n ? `Next: ${L.routine.t}` : 'All done today',
    money: `${app.m(app.total() - app.coming())} free after bills`,
    timer: L.timer.n ? `${L.timer.t}, ${L.timer.l}` : 'Tap a length and it starts'
  })[app.tab];
  return {
    ui: () => ({ open: false }),
    act(app, a, v) {
      if (a === 'go') { app.do_tab(v); app.ui.open = true; return true; }
      if (a === 'home') { app.ui.open = false; app.stack = []; return true; }
      follow(app, a);
    },
    holding(app, p) { app.root.querySelector('.eclipse')?.style.setProperty('--p', p); },
    render(app) {
      const L = live(app), open = app.ui.open; let j = 1;
      const worlds = AREAS.map(k => { const [x, y, s, r] = !open ? HOME[k] : k === app.tab ? FULL[k] : [12.5 + 25 * j++, 93.6, k === 'money' ? 20 : 12, 0]; return `<canvas class="world" data-k="w${k}" data-w="${k}" width="${k === 'money' ? 560 : k === 'timer' ? 260 : 420}" height="${k === 'money' ? 560 : k === 'timer' ? 260 : 420}" style="left:${x}%;top:${y}%;width:${open ? `${s}cqw` : `min(${s}cqw,${(s * 0.47).toFixed(1)}cqh)`};transform:translate(-50%,-50%) rotate(${r}deg)" aria-hidden="true"></canvas>`; }).join('');
      let h = `<svg class="stars" data-k="st" viewBox="0 0 390 844" preserveAspectRatio="xMidYMid slice" aria-hidden="true">${stars}${open ? '' : '<g class="orbits"><ellipse cx="312" cy="130" rx="330" ry="275"/><ellipse cx="312" cy="130" rx="450" ry="440"/><ellipse cx="312" cy="130" rx="520" ry="620"/></g>'}</svg>${worlds}`;
      if (app.ring) { const r = app.ring, [a, b] = hm(r.min); return h + `<div class="eclipse" data-k="ecl" data-live="1"><button type="button" class="snz" data-a="snooze"><span class="corona"></span><span class="disc">${fig(a, b)}<b>${esc(r.title)}</b><small>${esc(r.sub)}</small></span><span class="tap">${r.kind === 'timer' ? 'Tap for one more minute' : `Tap to snooze ${r.snooze} min`}</span></button><button type="button" class="hold" data-hold="1"><i></i><b>Hold to stop</b></button></div>`; }
      if (!open) h += AREAS.map(k => { const x = L[k], act = k === 'alarms' ? (x.n ? btn('skip', x.n.key, 'Skip', 'pill') : '') + btn('newAlarm', '', ic('plus'), 'pill sq', 'New alarm') : k === 'routine' ? x.n ? btn('tick', x.n.p.id + ':' + x.n.k, ic('check') + 'Done', 'pill', 'Tick ' + x.n.p.name) : '' : k === 'money' ? btn('newEntry', 'pay', ic('plus') + 'Expense', 'pill') : x.n ? btn('pause', x.n.id, ic(x.n.paused != null ? 'play' : 'pause'), 'pill sq', 'Pause or resume') : [5, 10, 25].map(m => btn('timer', m * 60, m, 'pill sq', `Start ${m} minutes`)).join(''); return `<div class="spot s-${k}" data-k="s${k}"><button type="button" class="face" data-a="go" data-v="${k}" aria-label="Open ${NAME[k]}">${fig(x.f, x.u)}<b>${x.t}</b><small>${x.l}</small></button><div class="acts">${act}</div></div>`; }).join('');
      else h += `<div class="close" data-k="cl${app.tab}"><div class="scroll"><div class="room"></div><div class="inner"><div class="top">${fig(L[app.tab].f, L[app.tab].u)}<p>${say(app, L)}</p></div>${BODY[app.tab](app)}</div></div></div><div class="moons t-${app.tab}" data-k="moons">${moons(app)}</div><div class="bar-top" data-k="bt"><h2>${NAME[app.tab]}</h2>${btn('open', 'settings', ic('gear'), 'arrow', 'Settings')}</div>
        <nav class="dock" data-k="dock">${btn('home', '', '<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><circle cx="8" cy="9" r="4.500"/><circle cx="17.500" cy="16" r="2.500"/><circle cx="18" cy="6" r="1.200"/></svg><small>All</small>', '', 'Show all four')}${AREAS.filter(k => k !== app.tab).map(k => btn('go', k, `<small>${NAME[k]}</small>`, '', NAME[k])).join('')}</nav>`;
      return h + over(app);
    },
    after(app) {
      for (const cv of app.root.querySelectorAll('[data-w]')) {
        const k = cv.dataset.w, t = app.s.timers[0], left = Math.max(0, 1 - app.spent() / app.s.limits['']), key = k === 'timer' ? (t ? Math.round(app.left(t) / t.total * 60) : 45) : k === 'money' ? Math.round(left * 200) : 1;
        if (cv.seen === key) continue; cv.seen = key;
        if (k === 'money') ring(cv, left); else { const a = k === 'timer' ? Math.PI * (1 - key / 60) : 0; paint(cv, k, k === 'timer' ? [Math.sin(a) * 0.96, -0.2, Math.cos(a)] : [0.62, -0.42, 0.66]); }
      }
    }
  };
})();
