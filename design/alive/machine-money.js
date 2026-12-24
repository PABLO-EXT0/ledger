/* Machine: money. The slip in the paper slot, the adding machine, the drawer with meters, counters and the paper roll. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, Spring, frames } = Kit, S = M.sound, { el, move, tap } = M;

  /** A torn upper edge for paper of width w: small teeth, not quite even. */
  M.torn = (w, seed = 3, tooth = 5, deep = 3) => { const r = Kit.random(seed), p = []; for (let x = 0; x <= w + tooth; x += tooth / 2) p.push(`${Math.min(w, x).toFixed(1)}px ${((Math.round(x / (tooth / 2)) % 2 ? 0 : deep) + r() * 0.8).toFixed(1)}px`); return `polygon(${p.join(',')}, 100% 100%, 0 100%)`; };

  /* The end of the last receipt, sticking out of the slot on the start panel. Pull it for the log. */
  M.Slip = class {
    constructor(w, h) {
      this.w = w; this.h = h; const b = this.el = el('button', 'abs slipbox'); b.type = 'button'; b.dataset.do = 'open:log'; b.style.cssText = `width:${w}px;height:${Math.max(44, h)}px`; if (h < 44) b.style.marginTop = h - 44 + 'px';
      const top = Math.max(44, h) - h, pw = this.pw = w - 26, lip = 11, win = this.win = el('div', 'slipwin'); win.style.cssText = `left:0;width:${w}px;top:${top - 260}px;height:${260 + h - lip + 3}px`; this.show = h - lip - 3;
      this.p = el('div', 'slip'); this.p.style.cssText = `left:${(w - pw) / 2}px;width:${pw}px;top:${260 + 5}px;padding-top:5px;--first:${h - lip - 8}px;clip-path:${M.torn(pw, 5)}`; win.append(this.p); this.lip = M.put('paperslot', w, lip, { pad: 6 }).at(0, top + h - lip); b.append(this.lip.el, win); this.sp = new Spring(0, 260, 20);
      Kit.drag(b, { axis: 'y', slop: 5, move: q => { b._drag = true; const y = Math.max(0, -q.dy); if (Math.floor(y / 14) !== this.step) { this.step = Math.floor(y / 14); S.paper(1.4); } this.sp.set(y > 150 ? 150 + (y - 150) * 0.3 : y); this.pull(); }, up: q => { if (this.sp.x > 56) M.open('money', { log: true }); this.sp.to = 0; this.off ||= frames(dt => { this.sp.step(dt); this.pull(); if (this.sp.still) { this.off = null; return false; } }); } });
      tap(b, () => M.open('money', { log: true }));
    }
    pull() { this.p.style.transform = `translateY(${-Math.max(0, this.sp.x).toFixed(1)}px)`; }
    set(mo) {
      const items = mo.log.flatMap(d => d.items).slice(0, 8), sig = JSON.stringify(items.map(i => [i.id, i.text])); if (sig === this.sig) return; this.sig = sig; const i = items[0]; this.el.setAttribute('aria-label', i ? `Last entry: ${i.title}. Open the log` : 'Open the log');
      this.p.innerHTML = items.map(x => `<div class="ln"><span></span><b>${x.text}</b></div>`).join('') || '<div class="ln"><span>No entries yet</span></div>'; [...this.p.querySelectorAll('.ln span')].forEach((e, k) => { if (!items[k]) return; const room = this.pw - 26 - M.tw(items[k].text, '700 14.5px "Courier Prime"'); let t = items[k].title; while (t.length > 3 && M.tw(t, '400 14.5px "Courier Prime"') > room) t = t.replace(/\.$/, '').slice(0, -1).trimEnd() + '.'; e.textContent = t; });
    }
  };
})();
