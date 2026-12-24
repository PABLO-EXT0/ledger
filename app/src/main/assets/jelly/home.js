/* Jelly: the start screen. One enormous number with its words and its action, and a tray with the other three. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon } = J, make = h => J.make(h);

  /* ---- what each area says about itself ---- */
  const when = r => { const h = r.hour, p = h < 5 ? 'night' : h < 12 ? 'morning' : h < 17 ? 'afternoon' : h < 21 ? 'evening' : 'night'; return r.day === 'Today' ? (p === 'night' ? 'tonight' : `this ${p}`) : r.day === 'Tomorrow' ? (p === 'night' && h < 5 ? 'tonight' : `tomorrow ${p}`) : `${r.day} ${p}`; };
  const row = n => n > 0 ? `${J.days(n)} in a row` : 'Nothing left for today';
  const SAY = {
    alarms() {
      const n = L.alarms().next; if (n) return { title: n.title, line: `${n.until}, ${when(n)}`, small: n.until, act: ['skip', 'Skip once', 'Skip', 'next'], more: 'All alarms' };
      return { title: 'No alarm set', line: 'Nothing will ring', small: 'None set', act: ['new-alarm', 'Set one', 'Set', 'plus'], more: 'All alarms' };
    },
    routine() {
      const r = L.routine(), n = r.next; if (n) return { title: n.name, line: `${n.slotName}, ${r.left === 1 ? 'the last one' : `${r.left} to go`}`, small: n.name, act: ['tick-next', 'Done', 'Done', 'check'], more: 'All steps' };
      if (!r.steps.length && !r.stock.length) return { title: 'No steps yet', line: 'Add what you do every day', small: 'No steps yet', act: ['page:product/0', 'Add a step', 'Add', 'plus'], more: 'Routine' };
      return r.due ? { title: 'All done', line: row(r.streak), small: 'All done', act: null, more: 'All steps' } : { title: 'A free day', line: 'No steps today', small: 'Free today', act: null, more: 'All steps' };
    },
    money() {
      const m = L.money(), f = v => L.fmt.masked(v), act = ['spend', 'Add expense', 'Spend', 'plus'], free = m.coming ? `${f(m.free)} free after bills` : m.hidden ? 'Amounts are hidden' : `${f(m.today)} spent today`;
      if (!m.log.length && !m.total) return { title: 'Nothing logged yet', line: 'Start with your next expense', small: 'Nothing yet', act, more: 'Budget' };
      if (!m.limit) return { title: `${f(m.spent)} this month`, line: free, small: `${f(m.today)} today`, act, more: 'Budget' };
      return m.all.over ? { title: `${f(m.spent - m.limit)} over the limit`, line: free, small: `${f(m.spent - m.limit)} over`, act, more: 'Budget' } : { title: `${f(m.perDay)} a day left`, line: free, small: `${f(m.perDay)} a day`, act, more: 'Budget' };
    },
    timer() { const t = L.timers().main; return t ? { title: t.name, line: t.paused ? 'Paused' : t.ends[0].toUpperCase() + t.ends.slice(1), small: t.paused ? 'Paused' : t.name, act: t.paused ? ['timer-toggle', 'Resume', 'Resume', 'play'] : ['timer-toggle', 'Pause', 'Pause', 'pause'], more: 'All timers' } : { title: 'No timer', line: 'Start one when you need it', small: 'No timer', act: ['new-timer', 'Set a timer', 'Set', 'plus'], more: 'All timers' }; }
  };
  J.say = area => SAY[area](); J.whenText = when;
  const NAME = { alarms: 'Alarms', routine: 'Routine', money: 'Money', timer: 'Timers' };
  /** The number of an area as a screen reader should say it. */
  J.spoken = area => {
    if (area === 'alarms') { const n = L.alarms().next; return n ? `Next alarm ${n.time.text}, ${n.title}` : 'No alarm set'; }
    if (area === 'routine') { const r = L.routine(); return r.due ? `Routine, ${r.done} of ${r.due} done` : 'Routine, nothing due today'; }
    if (area === 'money') { const m = L.money(); return m.hidden ? 'Money, amounts hidden' : `Money, ${L.fmt.money(m.total)} ${L.currency}`; }
    const t = L.timers().main; return t ? `Timer ${t.name}, ${t.clock}${t.paused ? ', paused' : ' left'}` : 'No timer';
  };

  /** The number that matters most now. */
  J.front = () => {
    const n = L.alarms().next, t = L.timers().main, h = L.hour, r = L.routine();
    if (t && !t.paused && t.left < 180) return 'timer'; if (n && n.mins <= 60) return 'alarms';
    if (r.left && (h < 10 && h >= 4 || h >= 21 || h < 2)) return 'routine'; return 'alarms';
  };

  /* ---- words ---- */
  /** Makes a line fit: first narrower letters, then smaller ones, but never under `least` of its size. What is still too long wraps (lines) or ends in dots. */
  const fit = (el, least = 0.8, lines = 1) => { const max = el.clientWidth;
    el.style.fontStretch = el.style.fontSize = ''; el.classList.remove('long'); if (el.scrollWidth <= max + 0.5) return; let s = 100; while (el.scrollWidth > max + 0.5 && s > 78) { s -= 4; el.style.fontStretch = s + '%'; }
    const full = parseFloat(getComputedStyle(el).fontSize); let z = full; while (el.scrollWidth > max + 0.5 && z > full * least) { z -= 1; el.style.fontSize = z + 'px'; }
    if (lines > 1 && el.scrollWidth > max + 0.5) { el.style.fontStretch = '88%'; el.style.fontSize = full * 0.74 + 'px'; el.classList.add('long'); }
  };
  J.fitText = fit;
  let root, shown = '';
  function words(fresh) {
    const s = SAY[A.front](), w = $('.words', root), acts = $('.acts', root), key = [A.front, s.title, s.line, s.act?.join(), L.part, A.cut].join('|'); if (key === shown && !fresh) return;
    const old = shown.split('|'), moved = old[0] !== A.front || old[1] !== s.title; shown = key; let h = $('h1', w), p = $('.line', w);
    if (!h || moved) { w.replaceChildren(h = J.make(`<h1${moved ? ' class="plop"' : ''}></h1>`), p = J.make(`<p class="line${moved ? ' plop' : ''}" style="--i:1"></p>`)); }
    J.text(h, s.title); J.text(p, s.line); fit(h, 0.78, 2); fit(p);
    const was = acts.dataset.is, now = [A.front, s.act?.[0], s.act?.[1], L.part].join(); if (was === now) return; acts.dataset.is = now;
    acts.innerHTML = (s.act ? `<button data-do="${s.act[0]}">${icon(s.act[3])}<span>${s.act[1]}</span></button>` : '') + `<button data-do="open:${A.front}">${s.more}</button>`;
    [...acts.children].forEach((b, i, l) => J.gummy(b, i === l.length - 1 ? 'mild' : 'strong', { r: 30, bevel: 24, seed: i + 1 }));
  }
  function trayNow() {
    A.tray.forEach((area, i) => {
      const el = root.querySelectorAll('.slot')[i], s = SAY[area](), key = [area, s.small, s.act?.join(), L.part, A.front, A.cut].join('|'), [num, what] = el.children; num.setAttribute('aria-label', `${J.spoken(area)}, show large`); if (el._key === key) return; el._key = key;
      num.dataset.swap = area; what.dataset.do = 'open:' + area; what.setAttribute('aria-label', `${s.small}, open ${NAME[area].toLowerCase()}`); if (!what.firstChild) what.append(document.createElement('span'), J.make(icon('right')));
      const sp = J.text(what.firstChild, s.small); sp.style.fontStretch = ''; let z = 100; while (sp.scrollWidth > sp.clientWidth && z > 76) { z -= 4; sp.style.fontStretch = z + '%'; }
      const a = s.act || ['open:' + area, '', 'Open']; let b = el.children[2]; if (!b || b.dataset.do !== a[0] || b._area !== area) { b?.remove(); b = document.createElement('button'); b._area = area; b.dataset.do = a[0]; el.append(b); J.gummy(b, 'strong', { area, r: 26, bevel: 20, seed: i + 3 }); }
      let t = b.querySelector('span'); if (!t) { t = document.createElement('span'); b.append(t); } t.textContent = a[2]; b.setAttribute('aria-label', `${a[1] || 'Open'}, ${NAME[area].toLowerCase()}`); b._ink();
    });
  }
  /** What stops the app from doing its work, as a gummy that leads to the place where it is put right. */
  J.fixes = (box, list, more) => {
    J.list(box, list, p => p.id, () => { const b = make('<button class="fix"><span><b></b><small></small></span><i>Fix</i></button>'); J.gummy(b, 'strong', { r: 28, bevel: 20, seed: 2 }); return b; }, (el, p, i) => {
      const cut = p.text.indexOf('. '), head = cut > 0 ? p.text.slice(0, cut) : p.text, rest = [cut > 0 ? p.text.slice(cut + 2) : '', more && i === list.length - 1 ? `and ${more} more` : ''].filter(Boolean).join(', '); el.dataset.do = 'page:' + (p.action || 'settings'); J.text($('b', el), head); J.text($('small', el), rest);
    }); box.hidden = !list.length;
  };

  J.scene('home', {
    area: () => A.front, notice: 'top', say: 'Start',
    up(r) {
      root = r;
      r.innerHTML = `<div class="top"><p class="date"></p><button data-do="page:settings" class="round" aria-label="Settings">${icon('gear')}</button></div><div class="fixes" hidden></div><div class="hold" role="img"></div><div class="words"></div><div class="acts"></div>
        <div class="tray">${'<div class="slot"><button class="num plain"></button><button class="what plain"></button></div>'.repeat(3)}</div>`;
      J.dress($('.tray', r), { mode: 'hollow', r: 34, bevel: 13, skin: () => { const l = A.look; return l._tray ||= { ...l.gel, shade: l.hollow.shade, lite: l.hollow.lite }; } });
      J.gummy($('.top .round', r), 'mild', { r: 30, bevel: 17 }); const hold = $('.hold', r); let gone = false;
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
      // the swipes work from the words and buttons too: the number alone is out of a thumb's reach. A wide slop leaves a shaky tap its click
      for (const el of [$('.words', r), $('.acts', r)]) {
        let done = false; const open = () => { done = true; J.act('open:' + A.front); }, side = dx => { done = true; turn(dx < 0 ? 1 : -1); };
        K.drag(el, {
          slop: 24, down() { done = false; },
          move(q) {
            if (done) return;
            if (q.dy < -60 && -q.dy > Math.abs(q.dx)) open();
            else if (Math.abs(q.dx) > 96 && Math.abs(q.dx) > Math.abs(q.dy) * 1.2) side(q.dx);
          },
          up(q) {
            if (done || q.lost || !q.moved) return;
            if (q.vy < -650 && q.dy < -30 && -q.vy > Math.abs(q.vx)) open();
            else if (Math.abs(q.vx) > 520 && Math.abs(q.dx) > 36 && Math.abs(q.vx) > Math.abs(q.vy)) side(q.dx);
          }
        });
      }
      $('.tray', r).addEventListener('click', e => { const n = e.target.closest('[data-swap]'); if (n) swap(n.dataset.swap, A.mid(n)); });
      for (const n of r.querySelectorAll('.num')) n.addEventListener('pointerdown', () => A.runs[n.dataset.swap].figs.forEach(f => f.kick(-3)));
    },
    show(r, d, enter) {
      $('.date', r).textContent = L.dateText; $('.hold', r).setAttribute('aria-label', J.spoken(A.front)); const p = L.problems; J.fixes($('.fixes', r), p.slice(0, 1), p.length - 1);
      words(enter); trayNow(); if (enter) { ['.top', '.words', '.acts', '.tray'].forEach((s, i) => { const el = $(s, r); el.classList.remove('up'); void el.offsetWidth; el.classList.add('up'); el.style.setProperty('--i', i); }); }
    },
    place() {
      const [x, y, w, h] = A.rect($('.hold', root)), b = { }, top = Math.min(h - 26, 262), tray = [...root.querySelectorAll('.slot')];
      b[A.front] = [x + 4, y + (h - top) / 2, w - 8, top, { max: 0.85, skin: A.gelOf(A.front) }];
      A.tray.forEach((a, i) => { const [u, v, p, q] = still(tray[i].firstElementChild); b[a] = [u + 8, v + 3, p - 16, q - 6, { max: 0.3, skin: A.gelOf(a) }]; }); return b;
    }
  });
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
