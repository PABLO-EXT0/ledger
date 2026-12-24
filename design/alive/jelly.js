/* Jelly: what the presses do, what the data says back, and the start. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, acts = J.acts;

  acts.home = () => { if (A.scene === 'home') return; const s = A.scenes[A.scene]; if (s?.area && typeof s.area === 'string') A.setFront(s.area); A.go('home', { y: 60 }); J.sound?.back(); };
  acts.open = (area, el) => { A.setFront(area); const m = el ? A.mid(el) : { x: A.W / 2, y: A.H / 2 }; A.runs[area].knock(4); A.go(area, m); J.sound?.open(); };
  acts.skip = () => { const n = L.alarms().next; if (n) L.skip(n.key); };
  acts['tick-next'] = () => { const n = L.routine().next; if (n) L.tick(n.key); };
  acts['timer-toggle'] = () => { const t = L.timers().main; if (t) L.toggleTimer(t.id); };

  const QUIET = new Set(['timerpause', 'timerresume', 'timerpick', 'hidden', 'undo', 'reset', 'ring', 'stop', 'snooze', 'minute', 'second', 'change']);
  L.on('*', (d, type) => { if (d.label && !QUIET.has(type)) J.note(d.label); });
  L.on('change', d => { if (d.type === 'reset') return; A.count(); A.refresh(); });
  L.on('second', () => { const t = L.timers().main; if (t && !t.paused) A.runs.timer.set(A.scenes[A.scene]?.text && A.scenes[A.scene].area === 'timer' ? A.scenes[A.scene].text() || t.clock : t.clock); });
  L.on('minute', () => { if (A.look && A.look.part !== L.part) { A.go(A.scene, { data: A.data, keep: true }); A.warm(); } }); // the light changes with the hour
  L.on('reset', () => begin(false));

  function begin(first) {
    J.unnote(); A.live = false; A.front = J.front(); A.tray = J.AREAS.filter(a => a !== A.front); A.count(true); A.go('home', { jump: true }); A.live = true; A.dirty = true; A.warm();
    for (const a of J.AREAS) A.runs[a].knock(first ? 4 : 3);
  }
  A.size(); A.start();
  const ready = () => { begin(true); L.start(); L.tell({ is: 'ready' }); };
  const font = document.fonts ? Promise.race([document.fonts.load('700 18px "Google Sans Flex"').catch(() => {}), new Promise(ok => setTimeout(ok, 1500))]) : Promise.resolve();
  ready(); font.then(() => { if (A.scene) { J.redressAll(); A.refresh(); A.place(true); } });
})();
