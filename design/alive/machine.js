/* Machine: puts the panel together, listens to Ledger, and moves the drawers, the sheets and the notice. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { Spring, frames, clamp } = Kit, S = M.sound, { el, tap } = M, stage = M.stage = document.getElementById('stage');
  let W = 0, H = 0;

  /* ================ five interlocked keys: pressing one lets the one that was in jump out ================ */
  const AREAS = [['all', 'All', '#e9e2cd'], ['alarms', 'Alarms', '#ff8a1f'], ['routine', 'Routine', '#ff6f9f'], ['money', 'Money', '#33cf86'], ['timer', 'Timer', '#4aa2ff']];
  class Bar {
    constructor(W, h) {
      this.el = el('nav', 'bar'); this.el.style.height = h + 'px'; const m = 8, g = 5, w = Math.floor((W - 2 * m - 4 * g) / 5 * 2) / 2, kh = h - (h > 60 ? 14 : 10), row = el('div', 'row'); row.style.cssText = `left:${(W - 5 * w - 4 * g) / 2}px;top:${(h - kh) / 2}px;gap:${g}px`; this.keys = {};
      for (const [id, name, c] of AREAS) {
        const k = this.keys[id] = new M.Key({ w, h: kh, c: 'black', cls: 'rk', r: 5, wall: 5, bevel: 4, html: `<i></i><span>${name}</span>`, hook: id === 'all' ? 'home' : 'open:' + id, aria: id === 'all' ? 'Start panel' : 'Open ' + name.toLowerCase() }); k.el.style.setProperty('--c', c);
        tap(k.el, () => id === 'all' ? M.goHome() : M.open(id)); row.append(k.el);
      }
      this.el.append(row); this.set('all', true);
    }
    set(id, now) { if (id === this.id) return; const was = this.id; this.id = id; for (const k in this.keys) { const on = k === id; this.keys[k].latch(on, now); this.keys[k].el.setAttribute('aria-pressed', on); } if (was && !now) S.latch(0.8); }
  }

  /* ================ drawers: one spring each, everything else follows from them ================ */
  const nav = M.nav = { p: {}, cur: null }, IDS = ['alarms', 'routine', 'money', 'timer']; let moving = null;
  const area = id => { if (M.areas[id]) return M.areas[id]; const a = M.areas[id] = new M.Areas[id](W, M.home); a.el.style.visibility = 'hidden'; stage.insertBefore(a.el, M.bar.el); a.update(null, true); return a; };
  const place = () => {
    const p = nav.p, h = M.home; h.place(...IDS.map(k => p[k].x));
    for (const k of IDS) { const a = M.areas[k]; if (!a) continue; const x = p[k].x, on = x > 0.002 || nav.cur === k; a.el.style.visibility = on ? 'visible' : 'hidden'; if (on) { a.el.style.transform = `translateY(${((1 - x) * (a.h + 12)).toFixed(1)}px)`; a.move?.(x); } }
  };
  const settled = () => { const c = nav.cur; M.home.hide(c); for (const k of IDS) if (M.areas[k]) { M.areas[k].el.inert = k !== c; if (k === c) M.areas[k].arrived?.(); } };
  const go = () => { moving ||= frames(dt => {
    let still = true;
    for (const k of IDS) { const s = nav.p[k]; if (s.still) continue; s.step(dt); if (s.to === 1 && s.x >= 1 && s.v > 0) { const v = s.v; s.x = 1; s.v = v > 1.2 ? -v * 0.16 : 0; if (v > 1.2) { S.thud(Math.min(1, v / 7)); Kit.buzz(10); M.jolt(0.5); } else s.set(1); } if (!s.still) still = false; }
    place(); if (still) { moving = null; settled(); return false; }
  }); };
  M.areas = {}; M.Areas ||= {};
  M.open = (id, o = {}) => {
    if (id === 'spend') return M.sheet('spend', o); if (!M.Areas[id]) return;
    const a = area(id); M.fresh(a.el); if (nav.cur !== id) { M.home.hide(null); nav.cur = id; for (const k of IDS) { nav.p[k].to = k === id ? 1 : 0; if (M.areas[k]) M.areas[k].el.style.zIndex = k === id ? 12 : 11; if (M.areas[k]) M.areas[k].el.inert = k !== id; } noteAt(); a.opening?.(); S.slide(); if (Kit.calm) for (const k of IDS) nav.p[k].set(nav.p[k].to); go(); }
    M.bar.set(id); a.show?.(o);
  };
  M.goHome = () => { M.bar.set('all'); if (!nav.cur) { M.home.sc.scrollTop && (M.home.sc.scrollTop = 0); return; } M.areas[nav.cur]?.leaving?.(); nav.cur = null; noteAt(); M.home.hide(null); for (const k of IDS) { nav.p[k].to = 0; if (M.areas[k]) M.areas[k].el.inert = true; } S.slide(); if (Kit.calm) for (const k of IDS) nav.p[k].set(0); go(); };
  M.toggle = id => nav.cur === id ? M.goHome() : M.open(id);

  /* ================ sheets: panels that come up over everything ================ */
  M.Sheets ||= {}; const open = [];
  M.sheet = (name, o = {}) => {
    const top = open.at(-1); if (top?.name === name) { top.s.show?.(o); return top.s; }
    const s = new M.Sheets[name](W, H, o), wrap = el('div', 'veil'), dark = el('div', 'scrim'); s.name = name; wrap.append(dark, s.el); stage.append(wrap); s.wrap = wrap; const q = { name, s, wrap, dark, sp: new Spring(0, 210, 27), gone: false };
    tap(dark, () => M.shut(q)); open.push(q); s.close = () => M.shut(q); s.update?.(null, true); q.sp.to = 1; S.slide(); if (Kit.calm) q.sp.set(1); s.el.style.transform = 'translateY(100%)';
    q.draw = () => { const x = q.sp.x; s.el.style.transform = `translateY(${((1 - x) * (s.h + 14)).toFixed(1)}px)`; dark.style.opacity = clamp(x).toFixed(3); }; q.draw(); slide(q); under(); return s;
  };
  const under = () => { const on = open.length > 0; for (const k of IDS) if (M.areas[k]) M.areas[k].el.inert = on || nav.cur !== k; M.home.el.inert = on; M.bar.el.inert = on; open.forEach((q, i) => { q.wrap.inert = i < open.length - 1; }); };
  const slide = q => { q.off ||= frames(dt => { const s = q.sp; s.step(dt); if (s.to === 1 && s.x >= 1 && s.v > 0) { if (s.v > 1.2) { S.thud(0.7); M.jolt(0.3); s.x = 1; s.v *= -0.14; } else s.set(1); } q.draw(); if (s.to === 0 && s.x < 0.004) { q.off = null; q.wrap.remove(); q.s.gone?.(); return false; } if (s.still) { q.off = null; return false; } }); };
  M.shut = (q = open.at(-1), quiet) => { if (!q || q.gone) return false; q.gone = true; open.splice(open.indexOf(q), 1); q.wrap.style.pointerEvents = 'none'; q.wrap.inert = true; q.sp.to = 0; q.sp.k = 170; q.sp.d = 25; if (Kit.calm) q.sp.set(0); if (!quiet) S.slide(); slide(q); under(); q.s.closing?.(); return true; };
  M.sheets = open;
  M.back = () => M.shut() || (nav.cur ? (M.areas[nav.cur].back?.() || M.goHome(), true) : false);
  addEventListener('keydown', e => { if (e.key === 'Escape' && !L.ringing) { if (M.back()) e.preventDefault(); } });

  /* ================ the notice: a hinged plate that falls down from the top edge ================ */
  const note = { sp: new Spring(0, 260, 15) };
  const noteShow = () => { const x = note.sp.x; note.el.style.transform = `perspective(500px) rotateX(${((1 - x) * (note.low ? 88 : -88)).toFixed(1)}deg)`; note.el.style.visibility = x < 0.02 && note.sp.to === 0 ? 'hidden' : 'visible'; };
  const noteGo = () => { note.off ||= frames(dt => { note.t -= dt; if (note.t <= 0 && note.sp.to === 1) { note.sp.to = 0; note.sp.d = 30; } note.sp.step(dt); noteShow(); if (note.sp.to === 0 && note.sp.x < 0.01) { note.sp.set(0); noteShow(); note.off = null; return false; } }); };
  /* where the head of a drawer has keys, the plate stands up from the bottom row instead, so it covers nothing in use */
  const noteAt = () => { const low = (nav.cur === 'money' || nav.cur === 'timer') && !open.length; if (!note.el || note.low === low) return; note.low = low; note.box.style.top = low ? 'auto' : '0'; note.box.style.bottom = low ? M.home.bar + 'px' : 'auto'; note.el.style.top = low ? '16px' : '0'; note.el.style.transformOrigin = low ? '50% 100%' : '50% 0'; };
  M.notice = (text, can = true) => { if (!note.el) return; noteAt(); note.text.textContent = text; note.undo.el.style.display = can ? '' : 'none'; note.t = 5; note.sp.to = 1; note.sp.d = 15; if (Kit.calm) note.sp.set(1); else if (note.sp.x > 0.8) note.sp.v = -2.2; noteShow(); noteGo(); };
  M.hush = () => { note.t = 0; };
  const buildNote = () => {
    const w = W - 16, h = 52; note.low = undefined; note.el = el('div', 'note'); note.el.setAttribute('role', 'status'); note.el.style.cssText = `left:8px;width:${w}px;height:${h}px`; note.text = el('span'); note.undo = new M.Key({ w: 84, h: 44, c: 'ivory', cls: 'ivory undo', r: 5, wall: 4, html: 'Undo', hook: 'undo' }); note.sp.set(0);
    note.el.append(M.put('plate', w, h, { pad: 8, r: 6, screws: [11] , sr: 3.4 }).el, note.text, note.undo.el); tap(note.undo.el, () => { M.hush(); L.undo(); }); note.box = el('div', 'notew'); note.box.append(note.el); stage.append(note.box); noteShow();
  };

  /* ================ building, light, events ================ */
  const light = () => { document.documentElement.dataset.part = L.part; M.relight(L.part); };
  function build() {
    W = stage.clientWidth; H = stage.clientHeight; if (!W || !H) return; for (const q of open.splice(0)) q.wrap.remove();
    stage.textContent = ''; M.areas = {}; nav.cur = null; for (const k of IDS) { nav.p[k]?.set(0); nav.p[k] ||= new Spring(0, 165, 21); } moving?.(); moving = null;
    M.home = new M.Home(W, H); M.bar = new Bar(W, M.home.bar); stage.append(M.home.el, M.bar.el); buildNote(); M.home.update(null, true); M.ring?.build?.(W, H);
    clearTimeout(later); later = setTimeout(() => { for (const k of IDS) if (M.Areas[k]) M.later(() => { if (M.areas[k]) return; M.lazy = true; try { area(k); } finally { M.lazy = false; } });
      for (const k in M.Sheets) M.later(() => { M.lazy = true; try { new M.Sheets[k](W, H, {}); } finally { M.lazy = false; } }); }, 700); // bakes their parts ahead
  }
  let later = 0;
  const refresh = type => { M.home?.update(type); for (const k of IDS) M.areas[k]?.update(type); for (const q of open) q.s.update?.(type); };
  L.on('*', (d, type) => { if (d && d.label && type !== 'undo') M.notice(d.label); else if (type === 'undo') M.notice('Taken back', false); });
  L.on('change', e => { light(); if (e.type === 'reset') { M.hush(); build(); return; } refresh(e.type); });
  L.on('second', () => { M.home?.second(); for (const k of IDS) M.areas[k]?.second?.(); });
  let wait = 0; addEventListener('resize', () => { clearTimeout(wait); wait = setTimeout(() => { if (Math.abs(stage.clientWidth - W) > 1 || Math.abs(stage.clientHeight - H) > 1) build(); }, 120); });
  const fonts = ['700 40px "Barlow Condensed"', '600 16px "Barlow Condensed"', '600 13px "National Park"', '700 13px "National Park"', '400 14px "Courier Prime"', '700 14px "Courier Prime"'];
  const ready = () => { light(); build(); L.start(); L.tell({ is: 'ready' }); };
  Promise.race([Promise.all(fonts.map(f => document.fonts.load(f).catch(() => {}))), new Promise(ok => setTimeout(ok, 2500))]).then(ready);
})();
