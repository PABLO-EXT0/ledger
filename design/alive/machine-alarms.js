/* Machine: the alarms drawer. The day wheel with its pegs and tags, and the bank of heavy group switches. */
(() => {
  'use strict';
  const M = window.M, L = window.Ledger, { clamp, lerp, Spring, frames } = Kit, S = M.sound, { el, move, tap } = M, TAU = Math.PI * 2, DAY = 1440, AT = -28; // the pointer stands at this angle

  /* ================ day wheel ================ */
  M.Wheel = class {
    constructor(CW, W, m) {
      this.CW = CW; this.m = m; const R = this.R = Math.round(clamp(W * 0.335, 118, 142)), pad = this.off = m, cx = this.cx = Math.round(R * 0.50) - 0; this.el = el('div', 'rel wheel'); this.tx = cx + R + 13; this.tw = CW + m - this.tx; // tags fill the rest
      this.disc = el('div', 'abs'); this.disc.style.cssText = `width:${2 * R}px;height:${2 * R}px;left:${cx - R}px`; this.rim = M.put('wheelrim', 2 * R, 2 * R, { pad: 16 }); const fw = 2 * (R - 7); this.face = M.put('wheel', fw, fw, { fs: R > 128 ? 18 : 17 }).at(7, 7); this.hub = M.put('hub', 44, 44, { pad: 10 }).at(R - 22, R - 22); this.disc.append(this.rim.el, this.face.el, this.hub.el);
      this.svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); this.svg.setAttribute('class', 'lines'); this.svg.setAttribute('aria-hidden', 'true'); this.pins = el('div', 'abs pins'); this.tags = el('div', 'abs'); this.tray = el('div', 'abs tray'); const a = AT * Math.PI / 180, ar = this.arrow = M.put('arrow', 16, 22, { pad: 5 }, 'ar'); this.now = M.legend('Now', 'abs');
      this.el.append(this.disc, this.svg, this.tray, this.pins, ar.el, this.now, this.tags); this.pr = (R - 7) * 0.90; this.spin = new Spring(0, 26, 8); this.pegs = new Map(); this.grab();
    }
    /** Angle of a time on the panel, in turns from the top, and where that is. */
    angle(min) { return (min - L.T()) / DAY + AT / 360 + this.spin.x; }
    spot(t, r) { return [this.cx + Math.sin(t * TAU) * r, this.cy - Math.cos(t * TAU) * r]; }
    update(al, now) {
      const T = L.T(), all = [al.next, ...al.later, ...al.skipped].filter(Boolean), seen = new Set(), list = all.filter(r => !seen.has(r.key) && seen.add(r.key) && r.min < T + DAY + 600).sort((a, b) => a.min - b.min), R = this.R, rows = list.length, gap = 46;
      const H = this.H = Math.max(2 * R + 74, rows * gap + 10); if (H !== this.hh) { this.hh = H; this.el.style.height = H + 'px'; this.cy = R + 26 + Math.max(0, (H - 74 - 2 * R) * 0.42); this.disc.style.top = this.cy - R + 'px'; const t0 = AT / 360, [ax, ay] = this.spot(t0, R + 10); this.arrow.at(ax - 8, ay - 11); this.arrow.el.style.transform = `rotate(${AT}deg)`; move(this.now, 0, Math.max(2, ay - 24)); this.now.style.left = Math.max(-this.m + 12, ax - 46) + 'px'; move(this.tray, 0, H - 42); this.tray.innerHTML = ''; this.tw0 = Math.min(this.tx - 22, 150); this.tray.append(M.put('well', this.tw0, 36, { r: 8, c: '#33463f', depth: 9 }).el); }
      // each tag as near to its peg as the others let it
      let y = 0; const want = list.map(r => { const t = ((this.angle(r.min) - this.spin.x) % 1 + 1) % 1; return clamp(this.cy - Math.cos(t * TAU) * (R + 6) - 21, 0, H - 44); }); const ys = want.map((v, i) => { if (i && ((this.angle(list[i].min) - AT / 360) > 0.55)) v = H - 44; y = Math.max(v, i ? y + gap : 0); return y; }); for (let i = rows - 1, lim = H - 44; i >= 0; i--, lim -= gap) ys[i] = Math.min(ys[i], lim);
      const alive = new Set(list.map(r => r.key)); for (const [k, p] of this.pegs) if (!alive.has(k)) { p.tag.remove(); p.pin.remove(); p.path.remove(); this.pegs.delete(k); }
      let tray = 0; list.forEach((r, i) => {
        let p = this.pegs.get(r.key); const fresh = !p; if (fresh) { p = { u: new Spring(r.skipped ? 1 : 0, 120, 15), x: 0, y: 0 }; p.tag = el('button', 'abs tag'); p.tag.type = 'button'; p.tag.innerHTML = '<b></b><span></span>'; p.pin = el('div', 'abs pin'); p.pin.append(M.put('peg', 17, 17, { pad: 8 }).el); p.path = document.createElementNS('http://www.w3.org/2000/svg', 'path'); this.svg.append(p.path); this.pins.append(p.pin); this.tags.append(p.tag); tap(p.tag, () => this.flip(p)); this.pegs.set(r.key, p); }
        p.r = r; p.ty = ys[i]; p.slot = r.skipped ? tray++ : -1; move(p.tag, this.tx, ys[i]); p.tag.style.width = this.tw + 'px'; const t = p.tag; t.dataset.do = (r.skipped ? 'unskip:' : 'skip:') + r.key; t.classList.toggle('out', r.skipped); t.classList.toggle('next', al.next?.key === r.key); t.firstChild.textContent = (r.day === 'Tomorrow' && r.min >= T + 720 && Math.floor(r.min / DAY) > L.today() && r.min % DAY > 240 ? 'Tomorrow ' : '') + r.time.text; t.lastChild.textContent = r.skipped ? 'Bring back' : r.title; t.setAttribute('aria-label', (r.skipped ? 'Bring back ' : 'Skip ') + r.title + ' ' + r.time.text);
        const to = r.skipped ? 1 : 0; if (now || Kit.calm) p.u.set(to); else if (p.u.to !== to) { p.u.to = to; S.peg(to === 1); Kit.buzz(12); }
      });
      this.svg.setAttribute('viewBox', `0 0 ${this.CW + this.m} ${H}`); this.svg.style.width = this.CW + this.m + 'px'; this.svg.style.height = H + 'px'; this.place(); this.go();
    }
    flip(p) { if (p.r.skipped) L.unskip(p.r.key); else L.skip(p.r.key); }
    place() {
      const base = (-L.T() / DAY + AT / 360 + this.spin.x) * 360; this.face.el.style.transform = `rotate(${(base % 360).toFixed(3)}deg)`;
      for (const p of this.pegs.values()) {
        const t = this.angle(p.r.min), [hx, hy] = this.spot(t, this.pr), u = p.u.x, sx = 20 + (p.slot < 0 ? p.last || 0 : p.last = p.slot) % 6 * 21, sy = this.H - 24; let x, y, k = 1;
        if (p.held) { x = p.hx; y = p.hy; k = 1.12; } else { const [ox, oy] = this.spot(t, this.pr + 34), a = (1 - u) ** 2, b = 2 * u * (1 - u), c = u * u; x = a * hx + b * ox + c * sx; y = a * hy + b * (oy - 26) + c * sy; k = 1 + 0.35 * Math.sin(clamp(u) * Math.PI); }
        p.x = x; p.y = y; p.pin.style.transform = `translate(${(x - 8.5).toFixed(1)}px,${(y - 8.5).toFixed(1)}px) scale(${k.toFixed(3)})`; p.pin.style.visibility = x < -this.m - 9 ? 'hidden' : 'visible';
        const out = this.spot(t, this.R + 8), vis = u < 0.4 && !p.held && hx > -this.m + 2, ey = p.ty + 22; p.path.setAttribute('d', vis ? `M${this.spot(t, this.pr + 10).map(v => v.toFixed(1))}L${out.map(v => v.toFixed(1))}L${(this.tx - 9).toFixed(1)} ${ey}H${this.tx + 3}` : `M${this.tx - 9} ${ey}H${this.tx + 3}`);
      }
    }
    go() { this.job ||= frames(dt => { let busy = !!this.turning; for (const p of this.pegs.values()) { if (!p.u.still) { p.u.step(dt); busy = true; } if (p.held) busy = true; } if (!this.turning && !this.spin.still) { const was = this.spin.x; this.spin.step(dt); if (Math.floor(was * 24) !== Math.floor(this.spin.x * 24)) S.tock(1.2); busy = true; } this.place(); if (!busy) { this.job = null; return false; } }); }
    /** A finger on a peg pulls it out; anywhere else on the wheel it turns the wheel, which runs back afterwards. */
    grab() {
      let p = null, ang = 0, hour = 0; const box = this.el, at = q => { const r = this.disc.getBoundingClientRect(); return [q.event.clientX - r.left - this.R, q.event.clientY - r.top - this.R]; };
      const hit = el('div', 'abs hitw'); hit.style.cssText = `left:${-this.m}px;top:0;width:${this.tx + this.m - 6}px;height:100%`; box.insertBefore(hit, this.tags);
      Kit.drag(hit, { slop: 5,
        down: q => { const [x, y] = at(q), X = x + this.cx, Y = y + this.cy; let d = 27; p = null; for (const k of this.pegs.values()) { const e = Math.hypot(k.x - X, k.y - Y); if (e < d) { d = e; p = k; } } if (!p && Math.hypot(x, y) > this.R + 6) return false; ang = Math.atan2(y, x); this.px = X; this.py = Y; },
        move: q => { const [x, y] = at(q); if (p) { const X = x + this.cx, Y = y + this.cy, dx = X - this.px, dy = Y - this.py, l = Math.hypot(dx, dy), give = p.free || l > 15 ? 1 : 0.28; if (give === 1 && !p.free) { p.free = true; S.peg(!p.r.skipped); Kit.buzz(10); } if (!p.held) { p.held = true; p.bx = p.x; p.by = p.y; } p.hx = p.bx + dx * give; p.hy = p.by + dy * give; this.go(); return; }
          const a = Math.atan2(y, x); let d = a - ang; if (d > Math.PI) d -= TAU; if (d < -Math.PI) d += TAU; ang = a; this.turning = true; this.spin.x += d / TAU; this.spin.v = 0; const h = Math.floor(this.spin.x * 24 * 2); if (h !== hour) { hour = h; S.ratchet(d > 0, 0.6); Kit.buzz(4); } this.go(); },
        up: q => { if (p) { const k = p; p = null; if (k.held) { k.held = false; const f = k.free; k.free = false; if (f) { k.u.x = k.r.skipped ? 1 : 0.35; k.u.v = 0; this.flip(k); } this.go(); } return; } if (this.turning) { this.turning = false; this.spin.x = ((this.spin.x + 0.5) % 1 + 1) % 1 - 0.5; this.spin.to = 0; this.go(); } },
        tap: () => { } });
      hit.addEventListener('click', e => { if (hit._drag) return; const r = this.disc.getBoundingClientRect(), X = e.clientX - r.left - this.R + this.cx, Y = e.clientY - r.top - this.R + this.cy; let d = 24, k = null; for (const q of this.pegs.values()) { const v = Math.hypot(q.x - X, q.y - Y); if (v < d) { d = v; k = q; } } if (k) this.flip(k); });
    }
  };

  /* ================ the drawer ================ */
  M.Areas ||= {};
  M.Areas.alarms = class {
    constructor(W, home) {
      const top = home.heads.alarms, h = this.h = home.A - top, m = home.m, CW = this.CW = home.CW, d = M.drawer('alarms', W, top, h); this.el = d.el; this.sc = d.sc; d.box.style.padding = `12px ${m}px 18px`;
      this.wheel = new M.Wheel(CW, W, m); this.add = new M.Key({ w: CW, h: 54, c: 'orange', html: 'New alarm', cls: 'go wide', hook: 'new-alarm' }); tap(this.add.el, () => M.sheet('time', {})); this.add.el.style.margin = '12px 0 18px'; this.bank = el('div', 'rel bank'); d.box.append(this.wheel.el, this.add.el, this.bank); this.mods = {};
    }
    update(type, now) {
      const al = L.alarms(); this.wheel.update(al, now); const sig = al.groups.map(g => g.id + g.name).join(); if (sig !== this.sig) { this.sig = sig; this.build(al.groups); }
      for (const g of al.groups) { const q = this.mods[g.id]; q.sw.set(g.on, now); q.lamp.set(g.on, now); q.b.setAttribute('aria-pressed', g.on); q.b.setAttribute('aria-label', `${g.name}, ${g.on ? 'on' : 'off'}`); q.days.innerHTML = L.DAYS.map((d, i) => `<i class="${g.days.includes(i) ? 'y' : ''}">${d[0]}</i>`).join(''); q.t.innerHTML = g.count ? `<b>${g.first.time.text}</b>${g.count > 1 ? ` to<br><b>${g.last.time.text}</b>` : ''}` : 'No alarms'; q.o.setAttribute('aria-label', `${g.name}: ${g.daysText}, ${g.count} alarms. Open`); }
    }
    build(groups) {
      this.bank.textContent = ''; const w = (this.CW - 10) / 2, h = 126, gap = 10; this.bank.append(move(M.legend('Groups', 'big abs'), 0, 0)); this.bank.style.height = 30 + Math.ceil(groups.length / 2) * (h + gap) + 'px';
      groups.forEach((g, i) => {
        const x = (i % 2) * (w + 10), y = 28 + Math.floor(i / 2) * (h + gap), box = el('div', 'abs mod'); move(box, x, y); box.style.width = w + 'px'; box.style.height = h + 'px'; const b = el('button', 'abs'); b.type = 'button'; b.dataset.do = 'group:' + g.id; b.style.cssText = `left:0;top:0;width:62px;height:${h}px`;
        const sw = new M.Switch({ w: 62, h: 100, s: 1.18, on: g.on }), lamp = new M.Lamp('orange', 19); move(sw.el, 0, 24); move(lamp.el, 21, 5); b.append(lamp.el, sw.el); sw.attach(b, () => L.toggleGroup(g.id)); lamp.set(g.on, true);
        const o = el('button', 'abs strip'); o.type = 'button'; o.dataset.do = 'open-group:' + g.id; o.style.cssText = `left:64px;top:0;width:${w - 64}px;height:${h}px`; const tp = M.tape(g.name, w - 66); tp.classList.add('left'); const p = el('div', 'pap'), days = el('div', 'days'), t = el('div', 'tm'); p.append(days, t); o.append(tp, p); tap(o, () => { S.tick(); M.sheet('group', { id: g.id }); });
        box.append(b, o); this.bank.append(box); this.mods[g.id] = { b, sw, lamp, days, t, o };
      });
    }
    second() { if (M.nav.cur === 'alarms' && !this.wheel.job) this.wheel.place(); }
  };
})();
