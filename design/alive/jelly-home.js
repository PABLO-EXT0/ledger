/* Jelly: the start screen. One enormous number with its words and its action, and a tray with the other three. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, esc } = J, { clamp } = K;

  /* ---- what each area says about itself ---- */
  const when = r => { const h = Math.floor(r.min / 60) % 24, p = h < 5 ? 'night' : h < 12 ? 'morning' : h < 17 ? 'afternoon' : h < 21 ? 'evening' : 'night'; return r.day === 'Today' ? (p === 'night' ? 'tonight' : `this ${p}`) : r.day === 'Tomorrow' ? (p === 'night' && h < 5 ? 'tonight' : `tomorrow ${p}`) : `${r.day} ${p}`; };
  const low = s => s ? s[0].toLowerCase() + s.slice(1) : '';
  const SAY = {
    alarms() { const n = L.alarms().next; return n ? { title: n.title, line: `${n.until}, ${when(n)}`, small: n.until, act: ['skip', 'Skip once', 'Skip', 'next'], more: 'All alarms' } : { title: 'No alarm set', line: 'Nothing will ring', small: 'None set', act: ['open:alarms', 'Set one', 'Set', 'plus'], more: 'All alarms' }; },
    routine() { const r = L.routine(), n = r.next; return n ? { title: n.name, line: `${n.slotName}, ${r.left === 1 ? 'the last one' : `${r.left} to go`}`, small: n.name, act: ['tick-next', 'Done', 'Done', 'check'], more: 'All steps' } : { title: 'All done', line: `${r.streak} days in a row`, small: 'All done', act: null, more: 'All steps' }; },
    money() { const m = L.money(), f = v => L.fmt.masked(v); return { title: `${f(m.perDay)} a day left`, line: `${f(m.free)} free after bills`, small: `${f(m.perDay)} a day`, act: ['spend', 'Add expense', 'Spend', 'plus'], more: 'Budget' }; },
    timer() { const t = L.timers().main; return t ? { title: t.name, line: t.paused ? 'Paused' : t.ends[0].toUpperCase() + t.ends.slice(1), small: t.paused ? 'Paused' : t.name, act: t.paused ? ['timer-toggle', 'Resume', 'Resume', 'play'] : ['timer-toggle', 'Pause', 'Pause', 'pause'], more: 'All timers' } : { title: 'No timer', line: 'Start one when you need it', small: 'No timer', act: ['open:timer', 'Set a timer', 'Set', 'plus'], more: 'All timers' }; }
  };
  J.say = area => SAY[area](); J.whenText = when; J.lower = low;
  const NAME = { alarms: 'Alarms', routine: 'Routine', money: 'Money', timer: 'Timers' };

  /** The number that matters most now. */
  J.front = () => {
    const n = L.alarms().next, t = L.timers().main, h = L.hour, r = L.routine();
    if (t && !t.paused && t.left < 180) return 'timer'; if (n && n.mins <= 60) return 'alarms';
    if (r.left && (h < 10 && h >= 4 || h >= 21 || h < 2)) return 'routine'; return 'alarms';
  };

  /* ---- words ---- */
  const fit = (el, max) => { el.style.fontStretch = ''; el.style.fontSize = ''; let s = 100; while (el.scrollWidth > max + 0.5 && s > 78) { s -= 4; el.style.fontStretch = s + '%'; } let z = parseFloat(getComputedStyle(el).fontSize); while (el.scrollWidth > max + 0.5 && z > 14) { z -= 1; el.style.fontSize = z + 'px'; } };
  J.fitText = fit;
  let root, shown = '';
  function words(fresh) {
    const s = SAY[A.front](), w = $('.words', root), acts = $('.acts', root), key = [A.front, s.title, s.line, s.act?.join(), L.part].join('|'); if (key === shown && !fresh) return;
    const moved = shown.split('|')[0] !== A.front || shown.split('|')[1] !== s.title; shown = key;
    w.innerHTML = `<h1${moved ? ' class="plop"' : ''}>${esc(s.title)}</h1><p class="line${moved ? ' plop' : ''}" style="--i:1">${esc(s.line)}</p>`; fit($('h1', w), A.W - 36);
    const was = acts.dataset.is, now = [A.front, s.act?.[0], s.act?.[1], L.part].join(); if (was === now) return; acts.dataset.is = now;
    acts.innerHTML = (s.act ? `<button data-do="${s.act[0]}">${icon(s.act[3])}<span>${s.act[1]}</span></button>` : '') + `<button data-do="open:${A.front}">${s.more}</button>`;
    [...acts.children].forEach((b, i, l) => J.gummy(b, i === l.length - 1 ? 'mild' : 'strong', { r: 30, bevel: 24, seed: i + 1 }));
  }
  function trayNow() {
    A.tray.forEach((area, i) => {
      const el = root.querySelectorAll('.slot')[i], s = SAY[area](), key = [area, s.small, s.act?.join(), L.part, A.front].join('|'); if (el._key === key) return; el._key = key;
      const [num, what] = el.children; num.dataset.swap = area; num.setAttribute('aria-label', `${NAME[area]}: show large`);
      what.dataset.do = 'open:' + area; what.setAttribute('aria-label', `${s.small}, open ${NAME[area].toLowerCase()}`); what.innerHTML = `<span>${esc(s.small)}</span>${icon('right')}`; const sp = what.firstChild; sp.style.cssText = ''; let z = 100; while (what.scrollWidth > what.clientWidth && z > 76) { z -= 4; sp.style.fontStretch = z + '%'; }
      const a = s.act || ['open:' + area, '', 'Open']; let b = el.children[2]; if (!b || b.dataset.do !== a[0] || b._area !== area) { b?.remove(); b = document.createElement('button'); b._area = area; b.dataset.do = a[0]; el.append(b); J.gummy(b, 'strong', { area, r: 26, bevel: 20, seed: i + 3 }); }
      let t = b.querySelector('span'); if (!t) { t = document.createElement('span'); b.append(t); } t.textContent = a[2]; b.setAttribute('aria-label', `${a[1] || 'Open'}, ${NAME[area].toLowerCase()}`); b._ink();
    });
  }

  J.scene('home', {
    area: () => A.front, notice: 'top',
    up(r) {
      root = r;
      r.innerHTML = `<p class="date"></p><div class="hold" role="img"></div><div class="words"></div><div class="acts"></div>
        <div class="tray">${'<div class="slot"><button class="num plain"></button><button class="what plain"></button></div>'.repeat(3)}</div>`;
      J.dress($('.tray', r), { mode: 'hollow', r: 34, bevel: 13, skin: () => { const l = A.look; return l._tray ||= { ...l.gel, shade: l.hollow.shade, lite: l.hollow.lite }; } });
      const hold = $('.hold', r); let gone = false;
      const at = q => { const [x, y] = A.rect(hold); return [x + q.x, y + q.y]; }, run = () => A.runs[A.front];
      K.drag(hold, {
        down(q) { gone = false; run().grab(...at(q)); J.sound?.touch(); K.buzz(5); },
        move(q) {
          if (gone) return; const S = run().S; run().pull(...at(q));
          if (q.dy < -Math.min(120, S * 0.6) && -q.dy > Math.abs(q.dx)) { gone = true; run().letGo(0, 0); J.act('open:' + A.front); }
          else if (Math.abs(q.dx) > 96 && Math.abs(q.dx) > Math.abs(q.dy) * 1.2) { gone = true; run().letGo(q.vx, 0); turn(q.dx < 0 ? 1 : -1); }
        },
        up(q) {
          if (gone) return; run().letGo(q.vx, q.vy); J.sound?.release(Math.hypot(q.dx, q.dy));
          if (q.moved && q.vy < -650 && q.dy < -30 && -q.vy > Math.abs(q.vx)) J.act('open:' + A.front);
          else if (q.moved && Math.abs(q.vx) > 520 && Math.abs(q.dx) > 36 && Math.abs(q.vx) > Math.abs(q.vy)) turn(q.dx < 0 ? 1 : -1);
        }
      });
      $('.tray', r).addEventListener('click', e => { const n = e.target.closest('[data-swap]'); if (n) swap(n.dataset.swap, A.mid(n)); });
      for (const n of r.querySelectorAll('.num')) n.addEventListener('pointerdown', e => { const a = app(); A.runs[n.dataset.swap].figs.forEach(f => f.kick(-3)); void a; void e; });
    },
    show(r, d, enter) {
      $('.date', r).textContent = L.dateText; $('.hold', r).setAttribute('aria-label', `${NAME[A.front]}, ${A.textOf(A.front) === 'oooo' ? 'hidden' : A.textOf(A.front)}`);
      words(enter); trayNow(); if (enter) { ['.date', '.words', '.acts', '.tray'].forEach((s, i) => { const el = $(s, r); el.classList.remove('up'); void el.offsetWidth; el.classList.add('up'); el.style.setProperty('--i', i); }); }
    },
    place() {
      const [x, y, w, h] = A.rect($('.hold', root)), b = { }, top = Math.min(h - 14, 236), tray = [...root.querySelectorAll('.slot')];
      b[A.front] = [x + 4, y + (h - top) / 2, w - 8, top, { max: 0.85, tall: 1.24, skin: J.skinOn('gel', A.front) }];
      A.tray.forEach((a, i) => { const [u, v, p, q] = still(tray[i].firstElementChild); b[a] = [u + 8, v + 3, p - 16, q - 6, { max: 0.3 }]; }); return b;
    }
  });
  const app = () => $('#app');
  // where an element will come to rest: its box without the movement it is still making
  function still(el) { let x = 0, y = 0, e = el; while (e && e.id !== 'app') { x += e.offsetLeft; y += e.offsetTop; e = e.offsetParent; } return [x, y, el.offsetWidth, el.offsetHeight]; }
  A.still = still;

  /** Trades places: one swells up out of the tray, the big one squeezes down into its place, the ground floods over. */
  function swap(area, from) {
    if (area === A.front || A.scene !== 'home') return; const i = A.tray.indexOf(area), was = A.front; if (i < 0) return;
    A.tray[i] = was; A.front = area; A.runs[area].knock(5); A.runs[was].knock(6); J.sound?.swap(); K.buzz(12);
    A.go('home', { ...from }); J.squash(root.querySelectorAll('.slot')[i].lastElementChild, 8);
  }
  function turn(dir) { const area = dir > 0 ? A.tray.shift() : A.tray.pop(), was = A.front; if (dir > 0) A.tray.push(was); else A.tray.unshift(was); A.front = area; A.runs[area].knock(5); A.runs[was].knock(6); J.sound?.swap(); K.buzz(12); A.go('home', { x: dir > 0 ? A.W : 0, y: A.H * 0.4 }); }
  J.swap = swap;
  /** Puts an area in front without any movement of its own. */
  A.setFront = area => { if (area === A.front) return; const i = A.tray.indexOf(area); A.tray[i] = A.front; A.front = area; };
})();
