/* Jelly: timers. The figures hold liquid that runs down. A length is set by pulling the number wide or tall. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, make } = J, { clamp } = K, acts = J.acts;
  let root;

  J.scene('timer', {
    area: 'timer', notice: 'bottom', say: 'Timers',
    up(r) {
      root = r; r.innerHTML = `${J.head()}<div class="roll">
        <div class="three up" style="--i:1"><button data-do="timer-cancel">Cancel</button><button data-do="timer-toggle"></button><button data-do="timer-add">1 min</button></div>
        <div class="others up" style="--i:2"></div>
        <h2 class="up" style="--i:3">Start a new one</h2><p class="unit up" style="--i:3">Minutes</p><div class="balls up" style="--i:4"></div>
        <div class="two up" style="--i:5"><button data-do="new-timer">Another length</button></div>
        ${J.title('Saved', '', '', 'saved-h')}<div class="saved"></div>${J.rest('timer')}</div>`; J.gummy($('.allopt', r), 'mild', { r: 28, bevel: 21, seed: 8 });
      J.dressHead(r); const [c, t, a] = r.querySelectorAll('.three button'); J.gummy(c, 'mild', { r: 28, bevel: 22, seed: 2 }); J.gummy(t, 'strong', { r: 34, bevel: 28, seed: 4 }); a.insertAdjacentHTML('afterbegin', icon('plus')); J.gummy(a, 'mild', { r: 28, bevel: 22, seed: 7 }); J.gummy($('[data-do="new-timer"]', r), 'mild', { r: 28, bevel: 22, seed: 3 });
      L.timers().quick.forEach((m, i) => { const b = make(`<button class="ball" data-do="start:${m * 60}" aria-label="Start ${m} min">${m}</button>`); b.style.setProperty('--n', i); $('.balls', r).append(b); J.gummy(b, 'strong', { r: 99, seed: i + 1 }); });
      const hold = $('.hold', r); let on = false; K.drag(hold, { // poke it, pull it down to go back, or pull it wide or tall for a new length
        down(q) { on = false; const [x, y] = A.rect(hold); A.runs.timer.grab(x + q.x, y + q.y); J.sound?.touch(); K.buzz(5); },
        move(q) { if (on === 'gone') return; if (on) { pull(q); return; } const [x, y] = A.rect(hold); A.runs.timer.pull(x + q.x, y + q.y); if (q.dy > 90 && q.dy > Math.abs(q.dx)) { on = 'gone'; A.runs.timer.letGo(0, q.vy); acts.home(); } else if (Math.hypot(q.dx, Math.min(0, q.dy)) > 64) { on = true; A.runs.timer.letGo(0, 0); length({ x: x + q.x, y: y + q.y }); start(q); } },
        up(q) { if (on === true) stop(q); else if (!on) { A.runs.timer.letGo(q.vx, q.vy); J.sound?.release(Math.hypot(q.dx, q.dy)); } }
      });
    },
    show(r) {
      const t = L.timers(), f = t.main; J.cap(r, f ? f.name : 'No timer', f ? (f.paused ? 'paused' : f.ends) : 'start one below', 'timer'); $('.saved-h', r).hidden = !t.saved.length; $('.three', r).classList.toggle('none', !f); for (const b of r.querySelectorAll('.three button')) b.disabled = !f;
      const g = $('[data-do="timer-toggle"]', r), is = f?.paused ? 'Resume' : 'Pause'; if (g._is !== is) { g._is = is; for (const n of [...g.childNodes]) if (n !== g._gel) n.remove(); g.append(make(`<b>${icon(is === 'Pause' ? 'pause' : 'play')}</b>`), make(`<span>${is}</span>`)); }
      J.list($('.others', r), t.list.filter(x => x.id !== f?.id), x => x.id, x => make(`<button class="other plain" data-do="pick-timer:${x.id}"><span class="f"></span><span><b></b><small></small></span></button>`), (el, x) => { J.text($('b', el), x.name); J.fig($('.f', el), x.clock, 40, { skin: () => x.paused ? J.skinOn('rest', 'timer') : J.skinOn('gel', 'timer') }); $('small', el).textContent = x.paused ? 'paused, tap to bring it here' : x.ends; el.setAttribute('aria-label', `${x.name}, ${x.clock}, bring to the front`); });
      J.list($('.saved', r), t.saved, x => x.name + x.sec, x => { const b = make('<button><span></span><i></i></button>'); b.dataset.do = `saved:${x.sec}:${x.name}`; J.text($('span', b), x.name || x.text); $('i', b).textContent = x.name ? x.text : ''; J.gummy(b, 'mild', { r: 26, bevel: 19, seed: x.sec % 7 }); return b; });
    },
    place() { return { timer: J.headBox(root, { max: 0.5 }) }; }
  });
  const sub = () => { const l = L.timers(), f = l.main; for (const x of l.list) if (x.id !== f?.id && !x.paused) { const el = root?.querySelector(`[data-do="pick-timer:${x.id}"] .f`); if (el) J.fig(el, x.clock, 40, { skin: () => J.skinOn('gel', 'timer') }); } };
  L.on('second', () => { if (A.scene === 'timer') sub(); });
  acts['timer-add'] = () => { const t = L.timers().main; if (t && L.addMinute(t.id)) { A.runs.timer.knock(5); J.sound?.plop(0.9); } };
  acts['timer-cancel'] = () => { const t = L.timers().main; if (t && L.cancelTimer(t.id)) { J.sound?.pop(0.4); } };
  acts['pick-timer'] = id => { L.pickTimer(+id); A.runs.timer.knock(5); J.sound?.swap(); };
  const begun = () => { A.runs.timer.knock(6); J.sound?.pour?.(0.5); K.buzz([8, 40, 12]); };
  acts.start = sec => { if (!L.startTimer(+sec, '')) return; begun(); $('.roll', root)?.scrollTo?.({ top: 0, behavior: 'smooth' }); };
  acts.saved = a => { const i = a.indexOf(':'); if (!L.startTimer(+a.slice(0, i), a.slice(i + 1))) return; begun(); $('.roll', root)?.scrollTo?.({ top: 0, behavior: 'smooth' }); };

  /* ---- a length, pulled out of the number ---- */
  let lback = 'timer', mins = 10, at = 10, lroot, held = null;
  acts['new-timer'] = (x, el) => { mins = 10; length(el ? A.mid(el) : {}); };
  function length(from) { lback = A.scene === 'home' ? 'home' : 'timer'; A.runs.x.set(String(mins), true); A.go('length', from); J.sound?.open(); }
  J.scene('length', {
    area: 'timer', notice: 'top', say: 'New timer', escape: () => A.go(lback),
    up(r) {
      lroot = r; r.innerHTML = `<header class="bar"><button data-do="close" class="round" aria-label="Close">${icon('close')}</button><div><h2>New timer</h2><p>Pull the number wide or tall</p></div><i class="round"></i></header><div class="hold" tabindex="0" role="slider" aria-label="Minutes" aria-valuemin="1" aria-valuemax="240"></div>
        <div class="words up" style="--i:1"><b></b><p></p></div><div class="side"><div class="two up" style="--i:2"><button data-do="less" aria-label="One minute less">1 less</button><button data-do="more" aria-label="One minute more">1 more</button></div>
        <label class="field up" style="--i:3"><input type="text" maxlength="24" placeholder="Name, if you like" enterkeyhint="done" autocomplete="off"></label><div class="two up last" style="--i:4"><button data-do="keep-length">Save it</button><button data-do="start-length"><span></span></button></div></div>`;
      J.gummy($('.round', r), 'mild', { r: 30, bevel: 19 }); const [a, b, c, d] = r.querySelectorAll('.two button'); for (const x of [a, b, c]) J.gummy(x, 'mild', { r: 28, bevel: 21, seed: 3 }); J.gummy(d, 'strong', { r: 30, bevel: 23, seed: 5 }); J.dress($('.field', r), { mode: 'hollow', r: 26, bevel: 9, skin: J.hollow });
      const hold = $('.hold', r), i = $('input', r); J.typing(i); i.addEventListener('keydown', e => { if (e.key === 'Enter') e.target.blur(); e.stopPropagation(); if (e.key === 'Escape') acts.close(); });
      K.drag(hold, { down(q) { const [x, y] = A.rect(hold); start(q); A.runs.x.grab(x + q.x, y + q.y, 0.42); J.sound?.touch(); }, move(q) { const [x, y] = A.rect(hold); A.runs.x.pull(x + q.x, y + q.y, 0.9); pull(q); }, up(q) { A.runs.x.letGo(q.vx, q.vy); stop(q); } });
      hold.addEventListener('keydown', e => { const by = { ArrowUp: 1, ArrowRight: 1, ArrowDown: -1, ArrowLeft: -1 }[e.key]; if (by) { e.preventDefault(); put(mins + by); } });
    },
    enter(o) { if (!o.keep) $('input', lroot).value = ''; }, leave() { $('input', lroot).blur(); held = null; stretch = [1, 1]; },
    show() { say(); },
    place() { const [x, y, w, h] = A.still($('.hold', lroot)), top = Math.min(h - 30, 270), [sx, sy] = stretch, W = Math.min(w - 12, 270 * sx), H2 = Math.min(h - 14, top * 0.8 * sy); return { x: [x + (w - W) / 2, y + (h - H2) / 2, W, H2, { max: 1.25, tall: Math.max(1, Math.min(1.35, sy)), skin: J.skinOn('gel', 'timer'), from: [A.W / 2 - 50, A.H * 0.2, 100, 50] }] }; }
  });
  // the pull is both the shape and the length: wide and tall are more, narrow and flat are less
  let stretch = [1, 1];
  function start(q) { at = mins; held = { x: q.dx, y: q.dy }; }
  function pull(q) {
    if (!held) return; const dx = q.dx - held.x, dy = held.y - q.dy, far = dx + dy, k = Math.abs(far), up = k < 90 ? k / 9 : 10 + (k - 90) / 4.2; let m = at + Math.sign(far) * up; m = m > 60 ? Math.round(m / 5) * 5 : Math.round(m);
    stretch = [clamp(1 + dx / 420, 0.62, 1.55), clamp(1 + dy / 420, 0.62, 1.3)]; put(m); if (A.scene === 'length') A.place();
  }
  function stop(q) { held = null; stretch = [1, 1]; if (A.scene === 'length') { A.place(); A.runs.x.knock(3); } J.sound?.release(Math.hypot(q.dx, q.dy)); }
  function put(m) { m = clamp(Math.round(m), 1, 240); if (m === mins) return; const by = Math.sign(m - mins); mins = m; A.runs.x.set(String(m)); A.runs.x.knock(0.9); say(); J.sound?.step((m % 12) * by); K.buzz(5); }
  function say() { if (!lroot) return; $('.words b', lroot).textContent = mins === 1 ? 'minute' : 'minutes'; $('.words p', lroot).textContent = `${mins > 60 ? `${Math.floor(mins / 60)} h${mins % 60 ? ` ${mins % 60} min` : ''}, ends` : 'Ends'} ${L.fmt.timeAt(L.now() + mins * 60000).text}`; $('[data-do="start-length"] span', lroot).textContent = `Start ${mins} min`; $('.hold', lroot).setAttribute('aria-valuenow', mins); $('.hold', lroot).setAttribute('aria-valuetext', `${mins} min`); }
  acts.less = () => put(mins - 1); acts.more = () => put(mins + 1);
  const named = () => $('input', lroot).value.trim();
  acts['start-length'] = () => { if (!L.startTimer(mins * 60, named())) return; const n = $('#notice span')?.textContent; A.go('timer', { y: A.H * 0.7 }); if (n) J.note(n); begun(); };
  acts['keep-length'] = () => { if (L.saveTimer(mins * 60, named())) J.sound?.plop(1); };
})();
