/* Room: a small block-built room. Every object is a real reading: the clock, the bottles still to use, the coins, the hourglass, the light outside. */
const Room = (() => {
  const U = 19, C = 0.866 * U, H = 0.5 * U, P = (x, y, z) => [195 + (x - y) * C, 168 + (x + y) * H - z * U];
  const pt = a => a.map(p => P(...p).map(n => n.toFixed(1)).join(',')).join(' ');
  const tone = (c, k) => { const n = parseInt(c.slice(1), 16), f = v => Math.max(0, Math.min(255, Math.round(k > 0 ? v + (255 - v) * k : v * (1 + k)))); return `rgb(${f(n >> 16)},${f(n >> 8 & 255)},${f(n & 255)})`; };
  const box = (x, y, z, w, d, h, c, o = 1) => `<g${o < 1 ? ` opacity="${o}"` : ''}><polygon points="${pt([[x, y, z + h], [x + w, y, z + h], [x + w, y + d, z + h], [x, y + d, z + h]])}" fill="${tone(c, 0.18)}"/><polygon points="${pt([[x, y + d, z + h], [x + w, y + d, z + h], [x + w, y + d, z], [x, y + d, z]])}" fill="${c}"/><polygon points="${pt([[x + w, y, z + h], [x + w, y + d, z + h], [x + w, y + d, z], [x + w, y, z]])}" fill="${tone(c, -0.24)}"/></g>`;
  const quad = (a, f, o = 1) => `<polygon points="${pt(a)}" fill="${f}" opacity="${o}"/>`;
  const shade = (x, y, w, d, z = 0.01) => quad([[x, y, z], [x + w + 0.5, y, z], [x + w + 0.5, y + d + 0.4, z], [x, y + d + 0.4, z]], '#2a1030', 0.2);
  const onY = (x, y, z, t, size, f) => { const [a, b] = P(x, y, z); return `<text transform="matrix(.866 .5 0 1 ${a.toFixed(1)} ${b.toFixed(1)})" font-size="${size}" fill="${f}" text-anchor="middle">${t}</text>`; };
  const LOOK = {
    dawn: { sky: '#ff9d7a', low: '#ffd0a0', wall: '#f3a27c', side: '#d97b66', floor: '#c98255', base: '#8a4b3c', beam: '#ffe0a8', orb: '#fff0c0' }, day: { sky: '#46b3e6', low: '#a6e2f5', wall: '#ffc06e', side: '#ef9d58', floor: '#d9985c', base: '#a0603a', beam: '#fff3c4', orb: '#fff6c9' }, night: { sky: '#1b1546', low: '#4a2f7a', wall: '#5a3f86', side: '#432c6e', floor: '#4d3568', base: '#33204c', beam: '', orb: '#f4ecff' }
  };
  const hourOf = () => { const T = clock.T() % 1440; return T >= 1140 || T < 330 ? 'night' : T < 600 ? 'dawn' : 'day'; };
  function scene(app) {
    const k = hourOf(), L = LOOK[k], night = k === 'night', nx = app.upcoming()[0], [a] = hm(app.ring ? app.ring.min : nx ? nx.min : clock.T()), t = app.s.timers[0], T = clock.T() % 1440;
    const its = SLOTS.flatMap(([s]) => app.items(s).filter(p => !p.opt).map(p => app.log(p, s))), HUE = ['#35b8a6', '#f25f5c', '#ffe066', '#5b8def', '#f08cc0', '#8ad05a', '#ff9f43', '#b48cf2'];
    const coins = app.s.accounts.map(x => Math.max(1, Math.min(9, Math.round(Math.sqrt(Math.max(0, app.bal(x.id))) / 11)))), f = t ? Math.max(0, Math.min(1, app.left(t) / t.total)) : 1;
    let s = '';
    s += box(-0.5, -0.5, -0.9, 11, 11, 0.85, L.base);
    s += quad([[0, 0, 0], [10.5, 0, 0], [10.5, 10.5, 0], [0, 10.5, 0]], L.floor); for (let i = 1; i < 7; i++) s += quad([[0, i * 1.5, 0], [10.5, i * 1.5, 0], [10.5, i * 1.5 + 0.07, 0], [0, i * 1.5 + 0.07, 0]], '#30122a', 0.16);
    s += quad([[0, 0, 0], [0, 10.5, 0], [0, 10.5, 7.4], [0, 0, 7.4]], L.wall) + quad([[0, 0, 0], [10.5, 0, 0], [10.5, 0, 7.4], [0, 0, 7.4]], L.side);
    s += quad([[-0.5, -0.5, 7.7], [10.5, -0.5, 7.7], [10.5, 0, 7.7], [-0.5, 0, 7.7]], '#fff4e4') + quad([[0, 0, 7.7], [10.5, 0, 7.7], [10.5, 0, 7.4], [0, 0, 7.4]], '#d9c4c0') + quad([[0, 0, 7.7], [0, 10.5, 7.7], [0, 10.5, 7.4], [0, 0, 7.4]], '#f0dccd') + quad([[-0.5, 10.5, 7.7], [0, 10.5, 7.7], [0, 10.5, -0.05], [-0.5, 10.5, -0.05]], '#f3e2d2') + quad([[10.5, -0.5, 7.7], [10.5, 0, 7.7], [10.5, 0, -0.05], [10.5, -0.5, -0.05]], '#c9b3b8');
    /* window: the sky of this hour */
    s += quad([[4.9, 0, 6.6], [8.9, 0, 6.6], [8.9, 0, 3], [4.9, 0, 3]], '#fff4e4') + quad([[5.2, 0, 6.3], [8.6, 0, 6.3], [8.6, 0, 3.3], [5.2, 0, 3.3]], L.sky) + quad([[5.2, 0, 4.3], [8.6, 0, 4.3], [8.6, 0, 3.3], [5.2, 0, 3.3]], L.low);
    const ox = 5.7 + ((T + 1440 - (night ? 1140 : 330)) % 1440) / (night ? 630 : 810) * 2.1; s += quad([[ox, 0, 5.8], [ox + 0.7, 0, 5.8], [ox + 0.7, 0, 5.1], [ox, 0, 5.1]], L.orb);
    if (night) s += [[5.5, 4.8], [6.4, 6], [7.9, 5.2], [8.2, 4.6], [7.1, 4.700]].map(([x, z]) => quad([[x, 0, z], [x + 0.14, 0, z], [x + 0.14, 0, z - 0.14], [x, 0, z - 0.14]], '#fff')).join('');
    s += quad([[6.82, 0, 6.3], [6.98, 0, 6.3], [6.98, 0, 3.3], [6.82, 0, 3.3]], '#fff4e4') + box(4.7, 0, 2.8, 4.4, 0.45, 0.2, '#fff4e4');
    if (L.beam) s += quad([[3.6, 3.4, 0.02], [7, 3.4, 0.02], [5.4, 7.4, 0.02], [2, 7.4, 0.02]], L.beam, 0.55);
    /* rug */
    s += box(3.4, 5.2, 0, 4.4, 4, 0.1, '#e5484d') + quad([[3.9, 5.7, 0.11], [7.3, 5.7, 0.11], [7.3, 8.7, 0.11], [3.9, 8.7, 0.11]], '#ffd9a8') + quad([[4.4, 6.2, 0.12], [6.8, 6.2, 0.12], [6.8, 8.2, 0.12], [4.4, 8.2, 0.12]], '#e5484d');
    /* shelf with one bottle for each thing in today's routine */
    s += box(0, 0.8, 3.7, 1, 5.6, 0.22, '#8a4b32');
    its.forEach((st, i) => { const y = 1 + i * (5.1 / Math.max(6, its.length)), h = [1.05, 0.8, 1.2, 0.9][i % 4], c = st === 'done' ? '#fff4e4' : st ? '#a08a90' : HUE[i % 8]; s += box(0.25, y, 3.92, 0.55, 0.55, h, c) + box(0.36, y + 0.11, 3.92 + h, 0.33, 0.33, 0.24, st === 'done' ? '#3cc48d' : '#fff4e4'); if (st === 'done') s += `<path d="M${P(0.8, y + 0.42, 4.35).join(' ')}l3 4 6 -7" fill="none" stroke="#17905f" stroke-width="2.600"/>`; });
    /* bed with a cat */
    s += shade(6.3, 0.3, 3.8, 5) + box(6.3, 0.2, 0, 3.8, 0.4, 2.3, '#8a4b32') + box(6.3, 0.6, 0.2, 3.8, 5, 0.7, '#a85c3c') + box(6.4, 0.7, 0.9, 3.6, 4.8, 0.5, '#fff4e4') + box(6.8, 0.9, 1.4, 2.8, 1.1, 0.35, '#ffffff') + box(6.35, 2.4, 0.95, 3.7, 3.2, 0.62, '#2f8f9d') + box(6.35, 2.4, 1.57, 3.7, 0.7, 0.08, '#bfeae6');
    const cat = '#f08a3c', V = 1.62; s += box(6.75, 3.5, V, 0.3, 0.3, 0.2, cat) + box(7, 3.3, V, 1.7, 0.95, 0.62, cat) + box(7.35, 3.3, V + 0.62, 0.22, 0.95, 0.02, '#c85f1e') + box(7.8, 3.3, V + 0.62, 0.22, 0.95, 0.02, '#c85f1e') + box(8.45, 3.55, V, 0.95, 0.95, 0.85, '#ff9c4d') + box(8.5, 3.7, V + 0.85, 0.24, 0.2, 0.26, cat) + box(9.1, 3.7, V + 0.85, 0.24, 0.2, 0.26, cat) + quad([[8.6, 4.51, V + 0.5], [8.82, 4.51, V + 0.5], [8.82, 4.51, V + 0.42], [8.6, 4.51, V + 0.42]], '#2a1433') + quad([[9.03, 4.51, V + 0.5], [9.25, 4.51, V + 0.5], [9.25, 4.51, V + 0.42], [9.03, 4.51, V + 0.42]], '#2a1433') + quad([[8.84, 4.51, V + 0.32], [9.01, 4.51, V + 0.32], [9.01, 4.51, V + 0.2], [8.84, 4.51, V + 0.2]], '#fff4e4');
    if (night) s += `<circle cx="${P(4, 1.900, 2.2)[0]}" cy="${P(4, 1.9, 2.2)[1]}" r="78" fill="url(#rm-glow)"/>`;
    /* the clock on its stand */
    s += shade(2.9, 1.1, 2.6, 1.3) + box(2.6, 0.7, 0, 3, 1.500, 1.500, '#a85c3c') + quad([[2.9, 2.21, 1.2], [5.3, 2.21, 1.2], [5.3, 2.21, 0.4], [2.9, 2.21, 0.4]], '#8a4b32') + `<g class="clock">${box(2.55, 1, 1.5, 3.1, 0.9, 1.6, '#2c1a33')}${quad([[2.7, 1.91, 2.95], [5.5, 1.91, 2.95], [5.5, 1.91, 1.65], [2.7, 1.91, 1.65]], '#160b1c')}${onY(4.1, 1.92, 1.88, a, 27, app.ring ? '#fff' : '#ffb02e')}${box(2.9, 1.2, 3.1, 0.6, 0.5, 0.25, '#e5484d')}</g>`;
    /* desk with a pile of coins for each account */
    s += shade(0.3, 6.9, 2.6, 3.2) + [[0.4, 7], [2.5, 7], [0.4, 9.8], [2.5, 9.8]].map(([x, y]) => box(x, y, 0, 0.3, 0.3, 1.9, '#6d3826')).join('') + box(0.2, 6.8, 1.9, 2.8, 3.5, 0.3, '#a85c3c');
    coins.forEach((n, i) => { for (let j = 0; j < n; j++) s += box(0.7 + (i % 2) * 0.9, 7.1 + i * 1.02, 2.2 + j * 0.25, 0.8, 0.8, 0.21, j % 2 ? '#ffc52e' : '#f2a516'); });
    /* hourglass on the rug */
    s += shade(4.9, 6.700, 1.4, 1.4, 0.13) + box(4.8, 6.6, 0.12, 1.6, 1.6, 0.25, '#8a4b32') + (f < 1 ? box(5.05, 6.85, 0.37, 1.1, 1.1, 0.95 * (1 - f) + 0.02, '#ffc52e') : '') + box(5, 6.8, 0.37, 1.2, 1.2, 1.05, '#d8f4f7', 0.42) + box(5.4, 7.2, 1.42, 0.4, 0.4, 0.2, '#d8f4f7') + (f > 0.01 ? box(5.05, 6.85, 1.62, 1.1, 1.1, 0.95 * f, '#ffc52e') : '') + box(5, 6.8, 1.62, 1.2, 1.2, 1.05, '#d8f4f7', 0.42) + box(4.8, 6.6, 2.67, 1.6, 1.6, 0.25, '#8a4b32');
    /* plant */
    s += shade(8.8, 8.2, 1.1, 1.1) + box(8.8, 8.2, 0, 1.1, 1.1, 0.9, '#e5484d') + box(9.2, 8.6, 0.9, 0.3, 0.3, 0.7, '#6d3826') + box(8.7, 8.1, 1.5, 1.3, 1.3, 0.8, '#3aa65a') + box(9, 8.4, 2.3, 0.75, 0.75, 0.6, '#55c274');
    return s;
  }
  const VIEW = { '': [0, 0, 1], alarms: [-34, -52, 1.62], routine: [128, -8, 1.72], money: [190, -150, 1.7], timer: [6, -178, 1.7] };
  const SPOT = { alarms: [4.1, 1.2, 3.7], routine: [0.6, 3.5, 5.7], money: [1.6, 8.4, 4.9], timer: [5.6, 7.4, 3.4] };
  return {
    ui: () => ({ open: '' }),
    act(app, a, v) {
      if (a === 'go') { app.do_tab(v); app.ui.open = v; return true; }
      if (a === 'home') { app.ui.open = ''; app.stack = []; return true; }
      follow(app, a);
    },
    holding(app, p) { app.root.querySelector('.stop')?.style.setProperty('--p', p); },
    render(app) {
      const L = live(app), o = app.ring ? 'alarms' : app.ui.open, [x, y, z] = VIEW[o], h = hourOf(), r = app.ring;
      const tag = k => { const [a, b] = P(...SPOT[k]); return `<button type="button" class="tag g-${k}" data-k="t${k}" data-a="go" data-v="${k}" aria-label="${NAME[k]}, ${L[k].f}" style="left:${(a / 3.9).toFixed(1)}%;top:${(b / 4.1).toFixed(1)}%"><b>${k === 'timer' && !L.timer.n ? 'Timer' : L[k].f}</b></button>`; };
      let s = `<div class="air ${h}" data-k="air"></div><div class="view ${r ? 'shake' : ''}" data-k="view" style="transform:translate(${x / 3.9}cqw,${y / 3.9}cqw) scale(${z})"><svg viewBox="0 0 390 410" data-k="svg" aria-hidden="true"><defs><radialGradient id="rm-glow"><stop offset="0" stop-color="#ffb02e" stop-opacity=".55"/><stop offset="1" stop-color="#ffb02e" stop-opacity="0"/></radialGradient></defs><g data-k="sc">${scene(app)}</g></svg>${o ? '' : AREAS.map(tag).join('')}</div>`;
      if (r) { const [a, b] = hm(r.min); return s + `<button type="button" class="flash" data-k="fl" data-a="snooze" aria-label="Snooze"></button><div class="stop" data-k="stop" data-live="1"><button type="button" class="snz2" data-a="snooze">${fig(a, b)}<b>${esc(r.title)}</b><small>${esc(r.sub)}</small><span>${r.kind === 'timer' ? 'Tap for one more minute' : `Tap to snooze ${r.snooze} min`}</span></button><button type="button" class="hold" data-hold="1"><i></i><b>Hold to stop</b></button></div>`; }
      if (!o) { const n = L.alarms.n, q = L.routine.n, t = L.timer.n;
        s += `<div class="sheet low" data-k="low">${[['alarms', n ? `${L.alarms.t} at ${L.alarms.f} ${L.alarms.u}` : 'No alarm coming up', n ? L.alarms.l : 'Set one for today or any day', n ? btn('skip', n.key, 'Skip', 'do') : btn('newAlarm', '', 'New', 'do')], ['routine', L.routine.t, q ? `Next, ${L.routine.f} done` : 'for today', q ? btn('tick', q.p.id + ':' + q.k, 'Done', 'do', 'Tick ' + q.p.name) : ''], ['money', `${L.money.t} left to spend`, `${L.money.f} in all accounts`, btn('newEntry', 'pay', 'Spend', 'do')], ['timer', t ? `${L.timer.t}, ${L.timer.f}` : 'Start a timer', t ? L.timer.l : 'Minutes', t ? btn('pause', t.id, t.paused != null ? 'Resume' : 'Pause', 'do') : [5, 10, 25].map(m => btn('timer', m * 60, m, 'do n', `Start ${m} minutes`)).join('')]].map(([k, b, m, act]) => `<div class="card g-${k}" data-k="c${k}"><button type="button" class="main" data-a="go" data-v="${k}"><b>${b}</b><small>${m}</small></button>${act}</div>`).join('')}</div>${btn('open', 'settings', ic('gear'), 'arrow gear', 'Settings')}`;
      } else s += `<div class="sheet high g-${o}" data-k="hi"><div class="tabs">${AREAS.map(k => `<button type="button" data-a="go" data-v="${k}" aria-pressed="${k === o}">${NAME[k]}</button>`).join('')}</div><div class="scroll" data-k="s${o}"><div class="top">${fig(L[o].f, L[o].u)}<p>${o === 'money' ? `${app.m(app.total() - app.coming())} free after bills` : o === 'routine' ? (L.routine.n ? `Next: ${L.routine.t}` : 'All done today') : `${L[o].t}, ${L[o].l}`}</p></div>${BODY[o](app)}</div></div>${btn('home', '', ic('x'), 'arrow out', 'Back to the whole room')}`;
      return s + over(app).replace('class="over"', `class="over g-${app.tab}"`);
    }
  };
})();
