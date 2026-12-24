/* Jelly: what holds it together. One ground, one canvas of live gel behind the words, scenes of words in front, one loop. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, { clamp, Spring } = K;
  const $ = J.$ = (s, r = document) => r.querySelector(s), app = $('#app'), canvas = $('#gel'), ground = $('#ground'), host = $('#scenes'), notice = $('#notice');
  const A = J.app = { W: 390, H: 844, w: 390, scene: '', scenes: {}, front: 'alarms', tray: ['routine', 'money', 'timer'], runs: {}, look: null, live: false };

  /* ---- small helpers for words ---- */
  /** Puts words into an element that holds nothing else. Names are the user's own: any script, any signs, never read as markup. */
  J.text = (el, s) => { s = String(s == null ? '' : s); if (el._s !== s) { el._s = s; el.textContent = s; el.dir = 'auto'; } return el; };
  J.days = n => `${n} ${n === 1 ? 'day' : 'days'}`;
  const ICON = {
    check: '<path d="M5 12.8l4.6 4.6L19 7.4"/>', plus: '<path d="M12 5v14M5 12h14"/>', pause: '<path d="M8.5 6v12M15.5 6v12"/>', play: '<path d="M8 5.8v12.4L18 12z" fill="currentColor"/>', next: '<path d="M6 6.5v11l8-5.5z" fill="currentColor"/><path d="M18 6.5v11"/>',
    up: '<path d="M6 15l6-6 6 6"/>', down: '<path d="M6 9l6 6 6-6"/>', right: '<path d="M9 5.5l6.5 6.5L9 18.5"/>', close: '<path d="M6.5 6.5l11 11M17.5 6.5l-11 11"/>', back: '<path d="M14.5 5.5L8 12l6.5 6.5"/>',
    eye: '<path d="M2.8 12S6 5.8 12 5.8 21.2 12 21.2 12 18 18.2 12 18.2 2.8 12 2.8 12z"/><circle cx="12" cy="12" r="2.6"/>', shut: '<path d="M3 9.5c2 3 5.200 4.700 9 4.700s7-1.700 9-4.700M6 13.600l-1.700 2.700M12 14.600v3.200M18 13.600l1.700 2.700"/>',
    gear: '<path d="M3.500 8h8M18.500 8h2M3.500 16h2M12.500 16h8"/><circle cx="15" cy="8" r="3"/><circle cx="9" cy="16" r="3"/>', edit: '<path d="M5 19l1-4.500L15.500 5l3.500 3.500L9.500 18z"/>',
    del: '<path d="M8.500 6h11v12h-11L3.500 12zM11.700 10l4 4M15.700 10l-4 4"/>', bin: '<path d="M5 7.500h14M9.500 7V5h5v2M7 7.500l1 11.500h8l1-11.500"/>'
  };
  J.icon = n => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true">${ICON[n]}</svg>`;
  /** Calls fn once, some time from now; the returned function forgets it. */
  J.later = (fn, ms) => { const t = setTimeout(fn, ms); return () => clearTimeout(t); };

  /* ---- colours of what lies on another area's ground ---- */
  const mixed = {};
  /** The gel of one area lying on the ground of another: which is 'gel', 'strong', 'mild', or 'rest' for something that is not running. */
  J.skinOn = (which, area, on = A.look.area) => { const part = L.part; return mixed[[which, area, on, part]] ||= (() => { const a = J.look(area, part), b = J.look(on, part), s = which === 'gel' ? a.gel : which === 'rest' ? J.blend(a.mild.gel, a.gel, 0.5) : a[which].gel; return area === on ? s : { ...s, ground: b.gel.ground, shade: b.gel.shade }; })(); };
  /** Gives a button its gel. kind: 'strong' or 'mild'; area: whose colour, or the scene's own. */
  J.gummy = (el, kind = 'mild', o = {}) => { el.classList.add('gummy', kind); const area = () => o.area || A.look.area; el._ink = () => { el.style.color = J.look(area())[kind].ink; }; el._ink(); return J.dress(el, { bevel: 21, r: 30, ...o, skin: () => J.skinOn(kind, area()) }); };

  /* ---- the ground: one colour, and floods of the next ---- */
  const floods = [];
  A.flood = (color, x, y, jump) => {
    if (color === A.groundColor) return; A.groundColor = color; document.body.style.setProperty('--around', color);
    if (jump || K.calm || !A.live) { ground.style.background = color; for (const f of floods.splice(0)) f.el.remove(); return; }
    const el = document.createElement('i'); el.style.background = color; el.style.borderRadius = '56% 44% 52% 48% / 47% 55% 45% 53%'; ground.append(el);
    floods.push({ el, color, x, y, p: 0, r: Math.hypot(Math.max(x, A.W - x), Math.max(y, A.H - y)) / 100 * 1.16, a: K.lerp(-40, 40, Math.random()) });
  };
  function runFloods(dt) {
    for (const f of [...floods]) {
      f.p = Math.min(1, f.p + dt / 0.46); const e = 1 - (1 - f.p) ** 2.6; f.el.style.transform = `translate(${f.x}px,${f.y}px) rotate(${f.a * (1 - e)}deg) scale(${Math.max(0.02, f.r * e)})`;
      if (f.p >= 1) { ground.style.background = f.color; const n = floods.indexOf(f); for (const g of floods.splice(0, n + 1)) g.el.remove(); }
    }
    return floods.length > 0;
  }

  /* ---- live numbers ---- */
  for (const a of J.AREAS) A.runs[a] = new J.Run({ align: 'center' });
  A.runs.x = new J.Run({ align: 'center' }); A.runs.x.shown = false; // the one a scene brings along: an amount, a time being set
  A.order = ['alarms', 'routine', 'money', 'timer', 'x'];
  A.textOf = area => {
    if (area === 'alarms') { const n = L.alarms().next; return n ? n.time.h : '--:--'; }
    if (area === 'routine') { const r = L.routine(); return r.due ? `${r.done}/${r.due}` : '0'; }
    if (area === 'money') { const m = L.money(); return m.hidden ? 'oooo' : (m.total < 0 ? '-' : '') + L.fmt.num(m.total); }
    const t = L.timers().main; return t ? t.clock : '0:00';
  };
  /** Nothing there to count: the number is a paler piece of gel. */
  A.blank = area => area === 'alarms' ? !L.alarms().next : area === 'routine' ? !L.routine().due : area === 'timer' ? !L.timers().main : false;
  A.gelOf = (area, on) => J.skinOn(A.blank(area) ? 'rest' : 'gel', area, on);
  A.toSkin = (run, skin, jump) => { if (jump || !run.skin || !A.live) { run.skin = skin; run.next = null; return; } if (run.next?.to === skin || (!run.next && run.skin === skin)) return; run.next = { from: run.skin, to: skin, t: 0 }; };
  /** Asks the scene where every number belongs and sends them there; those it has no place for sink out of sight. */
  A.place = jump => {
    const s = A.scenes[A.scene]; if (!s) return; const boxes = s.place ? s.place() : {};
    for (const k of A.order) {
      const r = A.runs[k], b = boxes[k];
      if (b) { const [x, y, w, h, o = {}] = b; if (!r.shown || r.leaving) { if (!r.shown) { const f = o.from || [x, A.H + 40, w, h * 0.6]; r.fit(f[0], f[1], f[2], f[3], { jump: true, align: o.align || 'center', max: o.max ?? 1, tall: o.tall || 1 }); } r.shown = true; r.leaving = false; } r.fit(x, y, w, h, { jump, align: o.align || 'center', max: o.max ?? 1, tall: o.tall || 1 }); A.toSkin(r, o.skin || (k === 'x' ? J.skinOn('gel', A.look.area) : A.gelOf(k)), jump); r.breath = o.breath ?? 1; }
      else if (r.shown && !r.leaving) { if (jump || K.calm) r.shown = false; else { r.leaving = true; const B = r.box; r.fit(B.x, A.H + 90, B.w, Math.min(B.h, 60)); } }
    }
  };

  /* ---- scenes ---- */
  /** A scene: { area, html, up(root) once, show(root, data) on entering and after changes, place() boxes for numbers, leave(), notice: 'top' | 'bottom' } */
  J.scene = (name, s) => { s.name = name; s.root = document.createElement('section'); s.root.className = 'scene'; s.root.id = s.id || name; s.root.inert = true; s.root.tabIndex = -1; s.root.setAttribute('aria-label', s.say || name); A.scenes[name] = s; host.append(s.root); };
  const paint = look => { A.look = look; for (const [k, v] of Object.entries({ ground: look.ground, ink: look.ink, soft: look.soft, hue: look.hue, 'strong-ink': look.strong.ink, 'mild-ink': look.mild.ink })) app.style.setProperty('--' + k, v); document.body.style.setProperty('--ink', look.ink); };
  const raise = s => { if (s.up_) return; s.up_ = true; s.up?.(s.root); const roll = $('.roll', s.root); if (roll) { const inner = document.createElement('div'); inner.className = 'in'; inner.append(...roll.childNodes); roll.append(inner); } };
  /* the other screens are built and their gel is drawn while nothing else happens, a few pieces at a time, so that opening one only shows it */
  let warming = 0;
  A.warm = () => {
    const list = ['alarms', 'spend', 'routine', 'money', 'timer', 'set', 'length', 'group', 'home'], turn = ++warming, idle = window.requestIdleCallback ? fn => requestIdleCallback(fn, { timeout: 1500 }) : fn => setTimeout(fn, 60); let shown = false;
    const step = () => {
      if (turn !== warming || !list.length) return; const s = A.scenes[list[0]], busy = floods.length || soft.size || Object.values(A.runs).some(r => r.touch); if (busy || s === A.scenes[A.scene]) { if (!busy) list.shift(); setTimeout(() => idle(step), 200); return; }
      const look = A.look, area = typeof s.area === 'function' ? s.area() : s.area; A.look = J.look(area);
      try { if (!shown) { raise(s); shown = true; if (s.name !== 'home') s.show?.(s.root, undefined, false); } else if (!J.redressSome(s.root, 4)) { J.stillGoo(s.root); list.shift(); shown = false; } } finally { A.look = look; }
      idle(step);
    };
    setTimeout(() => idle(step), 700);
  };
  /** Goes to a scene. o: { x, y } where the new ground floods from, data for the scene, jump: without movement. */
  A.go = (name, o = {}) => {
    const s = A.scenes[name], was = A.scenes[A.scene]; if (!s) return;
    if (was && was !== s) { was.leave?.(name); const r = was.root; r.classList.remove('on'); r.inert = true; if (!o.jump && !K.calm) { r.classList.add('off'); clearTimeout(r._t); r._t = setTimeout(() => r.classList.remove('off'), 200); } }
    A.scene = name; A.data = o.data; const area = typeof s.area === 'function' ? s.area() : s.area, look = J.look(area); paint(look); s.root.classList.remove('off'); s.root.classList.add('on'); s.root.inert = false;
    raise(s);
    if (was !== s) s.enter?.(o); s.show?.(s.root, o.data, true); J.redressAll(s.root); A.place(o.jump); A.flood(look.ground, o.x ?? A.W / 2, o.y ?? A.H / 2, o.jump); A.dirty = true; J.seat(); L.scene(name, look.dark);
    if (A.owed && s.notice !== 'later') { const n = A.owed; A.owed = null; J.note(n); }
    if (was && was !== s) s.root.focus({ preventScroll: true }); // a screen reader goes along
  };
  /** Draws the scene in front again because something changed. */
  A.refresh = () => { const s = A.scenes[A.scene]; if (!s) return; A.frame(); s.show?.(s.root, A.data, false); J.redressAll(s.root); A.place(); A.dirty = true; };
  /** Sets the numbers to what the data says now. */
  A.count = first => { for (const a of J.AREAS) { const s = A.scenes[A.scene], t = (a === s?.area && s.text?.()) || A.textOf(a); A.runs[a].set(t, first); } };

  /* ---- hooks: every press that does something ---- */
  const acts = J.acts = {};
  /** For a press that acts on whatever is under it: a second one right after is a double tap, not a wish for the next one. */
  J.once = fn => { let done = -Infinity; return (...a) => { if (performance.now() - done < 600) return; try { fn(...a); } finally { done = performance.now(); } }; };
  J.act = (hook, el) => { const i = hook.indexOf(':'), k = i < 0 ? hook : hook.slice(0, i), arg = i < 0 ? '' : hook.slice(i + 1); acts[k]?.(arg, el); };
  app.addEventListener('click', e => { const b = e.target.closest('[data-do]'); if (b && !b.disabled) J.act(b.dataset.do, b); });
  /** One step back: closes what lies on top, then an area. False when the start screen is all there is. */
  A.back = () => { const s = A.scenes[A.scene]; if (!s || A.scene === 'home') return false; if (s.escape) s.escape(); else J.act('home'); return true; };
  acts.page = route => L.open(route);
  addEventListener('keydown', e => { if (e.key === 'Escape') A.back(); });
  /** Middle of an element inside the app. */
  A.mid = el => { const r = el.getBoundingClientRect(), a = app.getBoundingClientRect(); return { x: r.left - a.left + r.width / 2, y: r.top - a.top + r.height / 2 }; };
  A.rect = el => { const r = el.getBoundingClientRect(), a = app.getBoundingClientRect(); return [r.left - a.left, r.top - a.top, r.width, r.height]; };

  /* ---- everything gummy gives under the finger ---- */
  const soft = new Set();
  const springOf = el => el._sq ||= { q: new Spring(0, 520, 15), l: new Spring(0, 300, 11), x: 0 };
  J.squash = (el, v, lean = 0) => { const s = springOf(el); s.q.kick(v); if (lean) s.l.kick(lean); soft.add(el); };
  app.addEventListener('pointerdown', e => { const b = e.target.closest('.gummy, .soft'); if (!b || b.disabled) return; const s = springOf(b), r = b.getBoundingClientRect(); s.x = (e.clientX - r.left) / r.width - 0.5; s.q.to = 1; s.q.kick(9); s.l.to = s.x; soft.add(b); J.sound?.press(r.width); K.buzz(6); const off = () => { s.q.to = 0; s.q.kick(-7); s.l.to = 0; removeEventListener('pointerup', off); removeEventListener('pointercancel', off); }; addEventListener('pointerup', off); addEventListener('pointercancel', off); });
  function runSoft(dt) { for (const el of soft) { const { q, l } = el._sq; q.step(dt); l.step(dt); if (q.still && l.still && q.to === 0) { soft.delete(el); el.style.transform = ''; continue; } const w = el.offsetWidth || 100, d = Math.min(0.13, 9 / w + 0.02), t = q.x; el.style.transform = `rotate(${(l.x * Math.min(5, 260 / w)).toFixed(2)}deg) translateY(${(t * 2.5).toFixed(2)}px) scale(${(1 + t * d * 0.55).toFixed(4)},${(1 - t * 0.12).toFixed(4)})`; } }

  /* ---- the notice after an action ---- */
  let noteOff = null;
  J.note = (label, wrong, route) => { noteOff?.(); const s = A.scenes[A.scene]; if (!s || !label) return; A.wrong = !!wrong; if (s.notice === 'later' && !wrong) { A.owed = label; return; } notice.innerHTML = `<div class="note plop"><span></span>${wrong ? (route ? '<button class="undo plain">Open</button>' : '') : !L.canUndo ? '' : '<button class="undo plain" data-do="undo">Undo</button>'}</div>`; J.text($('span', notice), label); if (wrong && route) $('button', notice).dataset.do = 'page:' + route; notice.firstChild.classList.toggle('wrong', !!wrong && !route); J.gummy(notice.firstChild, 'mild', { r: 26, bevel: 18 }); notice.firstChild.classList.remove('gummy'); J.seat(); noteOff = J.later(J.unnote, wrong ? 6500 : 5200); };
  /** The notice lies where the scene in front has room for it: a screen that changes takes it along. */
  J.seat = () => { const s = A.scenes[A.scene]; if (!notice.firstChild || !s) return; if (s.notice === 'later' && !A.wrong) { J.unnote(); return; } const top = s.notice !== 'bottom'; notice.style.cssText = top ? 'top:calc(8px + var(--t))' : 'bottom:calc(14px + var(--b))'; app.classList.toggle('noted', top); };
  J.unnote = () => { noteOff?.(); noteOff = null; notice.replaceChildren(); app.classList.remove('noted'); };
  acts.undo = () => { J.unnote(); L.undo(); J.sound?.pop(0.6); };

  /* ---- size and the loop ---- */
  let painter = null, still = 0, alone = 0; addEventListener('pointerdown', () => { alone = 0; }, true);
  try { painter = new J.Painter(canvas); } catch { painter = J.FlatPainter ? new J.FlatPainter(canvas) : null; }
  A.painter = painter;
  let framed = '';
  /** Room taken by the system bars, and the size of type the phone asks for. */
  A.frame = () => { const i = L.insets, f = L.fontScale, key = [i.t, i.r, i.b, i.l, f].join(); if (key === framed) return; framed = key; for (const k of 'trbl') document.documentElement.style.setProperty('--' + k, Math.max(0, +i[k] || 0) + 'px'); document.documentElement.style.setProperty('--fs', f); app.classList.toggle('large', f > 1.12); A.size(); app.classList.toggle('low', A.H - (+i.t || 0) - (+i.b || 0) < 470); if (A.scene) { J.redressAll(); A.scenes[A.scene].show?.(A.scenes[A.scene].root, A.data, false); A.place(true); } };
  A.size = () => { A.W = app.clientWidth; A.H = app.clientHeight; A.w = host.clientWidth || A.W; A.cut = `${A.w} ${L.fontScale} ${A.faces || 0}`; canvas.style.width = A.W + 'px'; canvas.style.height = A.H + 'px'; };
  /* a phone that cannot keep up gets fewer pixels, not fewer pictures: from 2x density down to 1.25x in small steps */
  let slow = 0, fine = 0, dense = 1; const watch = (dt, real) => { if (!real) return; if (dt > 0.0225) { slow += dt; fine = 0; } else { fine += dt; slow = Math.max(0, slow - dt * 1.5); } if (slow > 0.5 && dense > 0.63) { dense -= 0.125; slow = 0; } else if (fine > 8 && dense < 1) { dense += 0.125; fine = 0; } };
  A.draw = () => { if (!painter) return; painter.begin(A.W, A.H, Math.max(1, J.DPR() * dense)); J.paint(painter, A.order.map(k => A.runs[k])); A.after?.(painter); };
  let told = false;
  function jelly(dt, now) {
    if (!A.scene) return; const flooding = runFloods(dt); runSoft(dt); const oozing = J.runGoo(dt); let busy = flooding || A.dirty, small = false; A.dirty = false; still += dt;
    const s = A.scenes[A.scene]; if (s?.tick && s.tick(dt, now)) busy = true;
    // when nothing moves, the slow breath is enough: 24 pictures a second
    if (!busy) { for (const k in A.runs) { const r = A.runs[k]; if (r.shown && (r.touch || r.next || r.gone.length || r.figs.some(f => !f.still))) { if (r.touch || r.S > 60 || r.leaving || alone < 1.2) { busy = true; break; } small = true; } } }
    // a small figure ticking over needs no more than 30 pictures a second, breathing 24, and 14 when nobody has touched it for a while
    alone = busy ? 0 : alone + dt; const nap = small ? 1 / 31 : alone > 12 ? 1 / 14 : 1 / 25; if (!busy && still < nap) return soft.size || oozing ? 0 : (nap - still) * 1000;
    watch(dt, busy && still < 0.06); const d = busy ? dt : Math.min(still, 0.05); still = 0;
    for (const k in A.runs) {
      const r = A.runs[k]; if (!r.shown) continue;
      if (r.next) { const n = r.next; n.t = Math.min(1, n.t + d / 0.3); r.skin = n.t >= 1 ? n.to : J.blend(n.from, n.to, n.t); if (n.t >= 1) r.next = null; }
      if (k === 'timer') { const t = L.level(); if (t) r.liquid(t.part, t.go, d, now); else r.level = null; }
      r.step(d, now); if (r.leaving && r.figs.every(f => f.Y.x > A.H + 20)) r.shown = r.leaving = false;
    }
    A.draw(); if (!told) { told = true; L.drawn(); }
  }
  A.start = () => { A.size(); K.frames(jelly); addEventListener('resize', () => { A.size(); app.classList.toggle('low', A.H - (+L.insets.t || 0) - (+L.insets.b || 0) < 470); if (!A.scene) return; J.redressAll(); A.refresh(); A.place(true); }); };
})();
