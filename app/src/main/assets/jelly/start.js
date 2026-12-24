/* Jelly: what the presses do, what the data says back, and the start. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, acts = J.acts;

  acts.home = () => { if (A.scene === 'home') return; const s = A.scenes[A.scene]; if (s?.area && typeof s.area === 'string') A.setFront(s.area); A.go('home', { y: 60 }); J.sound?.back(); };
  acts.open = (area, el) => { A.setFront(area); const m = el ? A.mid(el) : { x: A.W / 2, y: A.H / 2 }; A.runs[area].knock(4); A.go(area, m); J.sound?.open(); };
  acts.skip = J.once(() => { const n = L.alarms().next; if (n) L.skip(n.key); });
  acts['tick-next'] = J.once(() => { const n = L.routine().next; if (n) L.tick(n.key); });
  acts['timer-toggle'] = () => { const t = L.timers().main; if (t) L.toggleTimer(t.id); };

  const QUIET = new Set(['timertoggle', 'timerpick', 'hidden', 'undo', 'minute', 'second', 'change', 'refused', 'back']);
  L.on('*', (d, type) => { if (d.label && !QUIET.has(type)) J.note(d.label); });
  L.on('refused', d => { J.note(d.error, true, d.open); K.buzz([10, 40, 10]); J.sound?.no(); });
  L.on('change', () => { K.sound.on = L.sound; A.count(); A.refresh(); K.wake(); });
  L.on('second', () => { const t = L.timers().main; if (t && !t.paused) { A.runs.timer.set(t.clock); K.wake(); } });
  L.on('minute', () => { if (A.look && A.look.part !== L.part) { A.go(A.scene, { data: A.data, keep: true }); A.warm(); } }); // the light changes with the hour

  /* back after a while: the start screen shows again what matters now */
  let left = 0;
  document.addEventListener('visibilitychange', () => { if (document.hidden) { left = Date.now(); J.unnote(); } });
  L.on('back', () => { if (left && Date.now() - left > 6e5 && A.scene === 'home') { const f = J.front(); if (f !== A.front) { A.setFront(f); A.go('home'); } } left = 0; });

  /* ---- what the app around the page asks ---- */
  let wish = '';
  /** Goes to a place: from a shortcut, a widget or a notification. */
  window.LedgerGo = where => {
    if (!A.scene) { wish = where; return; } const area = { spend: 'money', newtimer: 'timer' }[where] || where;
    if (J.AREAS.includes(area)) { if (A.scene !== 'home') A.scenes[A.scene].leave?.('home'); A.setFront(area); }
    if (where === 'spend') { A.go('home', { jump: true }); J.spend(); } else if (where === 'newtimer') { A.go('home', { jump: true }); acts['new-timer'](); } else if (J.AREAS.includes(where)) A.go(where); else if (where === 'home') acts.home();
  };
  /** The back gesture: true when the page had something to close. */
  window.LedgerBack = () => !!A.scene && A.back();

  function begin() {
    A.frame(); K.sound.on = L.sound; A.live = false; A.front = J.front(); A.tray = J.AREAS.filter(a => a !== A.front); A.count(true); A.go('home', { jump: true }); A.live = true; A.dirty = true; A.warm();
    for (const a of J.AREAS) A.runs[a].knock(4); if (wish) { const w = wish; wish = ''; window.LedgerGo(w); }
  }
  A.size(); A.start(); L.start(begin);
  if (document.fonts) document.fonts.load('700 18px "Google Sans Flex"').catch(() => {}).then(() => { A.faces = 1; A.size(); if (A.scene) { J.redressAll(); A.refresh(); A.place(true); } });
})();
