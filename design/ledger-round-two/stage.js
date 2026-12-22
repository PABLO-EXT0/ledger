/* The page around the phones: which direction is shown, the time of day, a button that rings the next alarm, and the icons. */
{
  const DIRS = [['worlds', 'Worlds', 'worlds', Worlds, 'Your day as a small solar system. Tap a planet and it swings in close.', ['planet', 'eclipse']],
    ['words', 'Words', 'words', Words, 'One page that reads like a sentence. Type anything at the bottom.', ['full-stop', 'lines']],
    ['room', 'Room', 'roomy', Room, 'A little room where every object is a real reading. Tap one to use it.', ['clock', 'corner']]];
  const TIMES = [['6:12 AM', 372], ['2:20 PM', 860], ['10:40 PM', 1360]], $ = id => document.getElementById(id);
  let pick = 'all', at = 372;
  const app1 = (d, i, s) => `<img class="${s}" src="icons/${d[0]}-${d[5][i]}.svg" alt="${d[1]} icon, option ${i + 1}">`;
  $('main').innerHTML = DIRS.map(d => `<figure id="fig-${d[0]}"><div class="phone ${d[2]}" id="phone-${d[0]}" role="region" aria-label="${d[1]}"></div><figcaption>${app1(d, 0, 'sq')}<span><b>${d[1]}.</b> ${d[4]}</span></figcaption></figure>`).join('') + `<div id="icons" hidden>${DIRS.map(d => `<section><h2>${d[1]}</h2>${[0, 1].map(i => `<div class="opt"><b>${'AB'[i]}</b>${app1(d, i, 'big')}<div class="home">${app1(d, i, 'round')}${app1(d, i, 'sq')}<span>Ledger</span></div></div>`).join('')}</section>`).join('')}</div>`;
  const apps = DIRS.map(d => new App($('phone-' + d[0]), d[3]));
  window.ledger = Object.fromEntries(DIRS.map((d, i) => [d[0], apps[i]]));
  const fit = () => {
    const w = innerWidth, wide = w >= 1100, solo = w < 560 || innerHeight < 520;
    if (!wide && pick === 'all') pick = DIRS[0][0];
    const icons = pick === 'icons'; document.body.classList.toggle('solo', solo); document.body.classList.toggle('show-icons', icons); $('icons').hidden = !icons;
    const n = pick === 'all' ? 3 : 1, h = innerHeight - document.querySelector('body>header').offsetHeight - 104, z = Math.min(1.1, Math.max(0.6, h / 844), (w - 40 - (n - 1) * 56) / n / 390);
    document.documentElement.style.setProperty('--z', z.toFixed(3)); document.documentElement.style.setProperty('--ph', Math.max(640, Math.min(844, h / z)) + 'px');
    DIRS.forEach(d => $('fig-' + d[0]).hidden = pick !== 'all' && pick !== d[0]);
    $('pick').innerHTML = (wide ? [['all', 'All three']] : []).concat(DIRS, [['icons', 'Icons']]).map(d => `<button type="button" id="p-${d[0]}" data-p="${d[0]}" aria-pressed="${pick === d[0]}">${d[1]}</button>`).join('');
    const ring = `<button type="button" id="t-ring" data-ring="1">${solo ? 'Ring' : 'Ring the alarm'}</button>`;
    $('clock').innerHTML = icons ? '' : (solo ? ring : '') + TIMES.map(([l, m]) => `<button type="button" id="t-${m}" data-t="${m}" aria-pressed="${at === m}">${solo ? l.replace(/:\d+/, '') : l}</button>`).join('') + (solo ? '' : ring) + '<button type="button" id="t-reset" data-reset="1">Reset</button>';
  };
  const fromHash = () => { const h = location.hash.slice(1); if (h === 'all' || h === 'icons' || DIRS.some(d => d[0] === h)) pick = h; fit(); };
  $('pick').onclick = e => { const p = e.target.dataset.p; if (p) { pick = p; try { history.replaceState(null, '', '#' + p); } catch {} fit(); } };
  $('clock').onclick = e => {
    const d = e.target.dataset, shown = apps.filter((a, i) => pick === 'all' || pick === DIRS[i][0]);
    if (d.t) { at = +d.t; clock.set(at); apps.forEach(a => { a.ring = null; a.s.timers = []; if (at > 372 && !Object.keys(a.s.logs).length) a.items('m').forEach(p => a.s.logs[p.id + ':m'] = 'done'); }); }
    if (d.ring) shown.forEach(a => a.do_ring());
    if (d.reset) { at = 372; clock.set(at); apps.forEach(a => a.reset()); }
    fit(); apps.forEach(a => a.render());
  };
  addEventListener('resize', fit); addEventListener('hashchange', fromHash);
  fromHash(); apps.forEach(a => a.render()); setInterval(() => apps.forEach(a => a.tick()), 250);
}
