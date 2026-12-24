/* Machine: the timer drawer. The dial fills the width; quick keys, saved ones, and the other timers as small dials. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp } = Kit, S = M.sound, { el, move, tap, keyAt } = M;
  M.Areas.timer = class {
    constructor(W, home) {
      const top = home.heads.timer, h = this.h = home.A - top, m = this.m = home.m, CW = this.CW = home.CW, d = M.drawer('timer', W, top, h); this.el = d.el; this.sc = d.sc; this.box = d.box; this.home = home; this.W = W;
      const half = home.cw, hy = home.yd + home.dh + 8 - home.yh, kw = Math.round((half - 8) * 0.58), hx = el('div', 'headx'); hx.style.cssText = `left:0;top:${-(home.heads.timer - home.yh) - 6}px;width:${m + half + 14}px;height:${home.heads.timer - home.yh + 6}px`; this.el.append(hx);
      const main = () => L.timers().main; this.hold = keyAt(hx, m, 6, { w: kw, h: hy, c: 'blue', html: 'Hold', cls: 'go', hook: 'timer-toggle', aria: 'Pause or resume the timer' }, () => { const q = main(); if (q) L.toggleTimer(q.id); else this.dial.kick(26); }); keyAt(hx, m + kw + 8, 6, { w: half - kw - 8, h: hy, c: 'ivory', html: '+1', cls: 'ivory go', hook: 'timer-add', aria: 'One minute more' }, () => { const q = main(); if (q) L.addMinute(q.id); else L.startTimer(60); });
      let y = 14; const D = Math.round(clamp(Math.min(CW - 24, h - 240), 190, 330)); this.dial = new M.Dial({ size: D, fs: D > 260 ? 21 : 17, k: D > 260 ? 1 : 0.94, n: 48 }); this.box.append(move(this.dial.el, (W - D) / 2, y)); y += D + 16;
      this.dial.attach(this.dial.el, { wind: n => { home.setting = n; home.clockText(n * 60, true); home.tag(n ? 'Set' : 'Off'); this.ends.set(n ? `Ends ${L.fmt.time(L.T() + n).text}` : 'Off'); }, set: n => { home.setting = null; L.startTimer(n * 60); M.ticking = performance.now() + 7000; }, back: () => { home.setting = null; home.update('timer'); this.update('timer'); } });
      const cw = 124; this.ends = new M.Window({ w: CW - cw - 8, h: 48, fs: 20 }); this.cancel = keyAt(this.box, W - m - cw, y, { w: cw, h: 48, c: 'black', html: 'Cancel', cls: 'go2', hook: 'timer-cancel', aria: 'Cancel the timer' }, () => { const q = main(); if (q) { S.release(); L.cancelTimer(q.id); } }); this.box.append(move(this.ends.el, m, y)); y += 62;
      const qw = Math.floor((CW - 25) / 6 * 2) / 2; [5, 10, 15, 20, 25, 30].forEach((n, i) => keyAt(this.box, m + i * (qw + 5), y, { w: qw, h: 58, c: 'blue', html: `${n}<i>min</i>`, cls: 'qk', r: 7, hook: `start:${n * 60}`, aria: `Start ${n} minutes` }, () => { L.startTimer(n * 60); this.up(); })); y += 76;
      this.others = el('div', 'abs'); this.saved = el('div', 'abs'); move(this.others, m, y); move(this.saved, m, y); this.box.append(this.others, this.saved); this.y = y; this.small = new Map();
    }
    show() { if (M.nav.p.timer.x < 0.1) this.sc.scrollTop = 0; }
    up() { if (this.sc.scrollTop > 4) this.sc.scrollTo({ top: 0, behavior: Kit.calm ? 'auto' : 'smooth' }); }
    update(type, now) {
      const T = L.timers(), q = T.main; if (this.home.setting == null) { this.dial.run(q ? q.left / 60 : 0, now); this.ends.set(q ? q.ends : 'No timer'); }
      this.hold.latch(!!q?.paused, now); this.hold.light(q?.paused ? '#7fb8ff' : null); this.hold.el.setAttribute('aria-pressed', !!q?.paused); this.hold.el.setAttribute('aria-label', q ? (q.paused ? 'Resume the timer' : 'Pause the timer') : 'No timer');
      const list = T.list.filter(t => t.id !== q?.id), sig = list.map(t => t.id + t.name).join(); let y = this.y; if (sig !== this.sig) {
        this.sig = sig; this.others.textContent = ''; this.small.clear(); const w = Math.floor((this.CW - 10) / 2); if (list.length) this.others.append(move(M.legend('Also set', 'big abs'), 0, 0));
        list.forEach((t, i) => { const b = el('button', 'abs ot'); b.type = 'button'; b.dataset.do = 'pick:' + t.id; b.style.cssText = `left:${(i % 2) * (w + 10)}px;top:${28 + Math.floor(i / 2) * 68}px;width:${w}px;height:60px`; const g = new M.Dial({ size: 56, fs: 1, k: 1.15, step: 60, n: 24 }); move(g.el, 0, 2); b.append(g.el, el('b'), el('span')); b.lastChild.textContent = t.name; tap(b, () => { S.latch(0.7); Kit.buzz(8); L.pickTimer(t.id); this.up(); }); this.others.append(b); this.small.set(t.id, { g, b }); });
      }
      for (const t of list) { const s = this.small.get(t.id); s.g.run(t.left / 60, true); s.b.children[1].textContent = t.clock; s.b.lastChild.textContent = t.paused ? `${t.name}, held` : t.name; s.b.setAttribute('aria-label', `${t.name}, ${t.clock}${t.paused ? ', paused' : ''}. Bring to the front`); }
      if (list.length) y += 28 + Math.ceil(list.length / 2) * 68 + 12; move(this.saved, this.m, y); const s2 = T.saved.map(p => p.name + p.sec).join(); if (s2 !== this.s2) {
        this.s2 = s2; this.saved.textContent = ''; this.saved.append(move(M.legend('Saved', 'big abs'), 0, 0)); const w = Math.floor((this.CW - 8) / 2); T.saved.forEach((p, i) => { const k = keyAt(this.saved, (i % 2) * (w + 8), 26 + Math.floor(i / 2) * 58, { w, h: 50, c: 'ivory', html: '<span></span><b></b>', cls: 'ivory sv', r: 7, hook: 'saved:' + i, aria: `Start ${p.name}, ${p.text}` }, () => { L.startTimer(p.sec, p.name); this.up(); }); k.label.firstChild.replaceWith(M.tape(p.name, 110)); k.label.lastChild.textContent = p.text; });
      } this.box.style.height = y + 26 + Math.ceil(T.saved.length / 2) * 58 + 14 + 'px';
    }
    second() { if (M.nav.cur !== 'timer' || this.home.setting != null) return; const T = L.timers(), q = T.main; if (q) this.dial.run(q.left / 60); for (const t of T.list) { const s = this.small.get(t.id); if (s && !t.paused) { s.g.run(t.left / 60, true); s.b.children[1].textContent = t.clock; } } }
  };
})();
