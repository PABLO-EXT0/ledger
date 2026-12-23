/* Critters, part 2: the hour's colours, words and figures, small shapes, and the buttons that lie over the drawing. */
(() => {
  'use strict';
  const K = window.Kit, C = window.Critters, { clamp, lerp, mix } = K, TAU = Math.PI * 2;

  /* ---- colours: a poster for each part of the day ---- */
  C.LEAD = { alarms: '#FF5A2B', routine: '#FF86BE', money: '#12A366', timer: '#2E63FF' };
  const day = { dome: '#FF5A2B', domeFold: '#DB3D10', pink: '#FF86BE', pinkFold: '#E4559B', full: '#D92B7C', fullFold: '#A3165A', thin: '#FFE0EC', thinFold: '#E27FAF', frog: '#12A366', frogFold: '#0A7A4B', belly: '#C6F5D3', bellyLow: '#5FD095', blue: '#2E63FF', blueFold: '#1B43CF', on: C.INK, onDome: C.INK, onFrog: C.INK, onBlue: '#FFFFFF', gold: '#FFC83A', goldFold: '#E39A00' };
  C.PALS = {
    morning: { ...day, sky: '#FFCBA4', skyText: C.INK, ground: '#C9B4FF', shade: '#AE95EC', text: C.INK, soft: '#4A3576' },
    day: { ...day, sky: '#BDE6FF', skyText: C.INK, ground: '#FFE066', shade: '#EFC53A', text: C.INK, soft: '#574A1E' },
    evening: { ...day, sky: '#FF9C94', skyText: C.INK, ground: '#8A2F6B', shade: '#6E2057', text: '#FFFFFF', soft: '#FFD5E6' },
    night: { ...day, light: 1, dome: '#C2401A', domeFold: '#8A2408', pink: '#F070AC', pinkFold: '#B83C7C', full: '#C2266E', fullFold: '#7E1048', thin: '#F2C2DA', thinFold: '#B0608C', frog: '#0C7F50', frogFold: '#07573A', belly: '#A9E6C4', bellyLow: '#4DB585', blue: '#2A50DE', blueFold: '#1A349E', gold: '#F5BE3C', goldFold: '#B97A08', onDome: '#FFFFFF', onFrog: '#FFFFFF', sky: '#2A1650', hill: '#3B2169', skyText: '#F3E9FF', star: '#A794DC', ground: '#1A0D36', shade: '#0E051E', text: '#F3E9FF', soft: '#BBA6E0', moon: '#FFE7B0' }
  };
  C.pal = () => C.PALS[window.Ledger.part] || C.PALS.day;

  /* The four pages, by day in the lead's own colour and by night in its deep one. */
  const T = {
    alarms: [{ color: '#FF5A2B', deep: '#DB3D10', ink: C.INK, on: '#FFB648', onFold: '#EE8B1C', off: '#FF8761', offFold: '#EF6B43', onInk: C.INK, offInk: C.INK, sheet: '#FFFFFF' }, { color: '#8F2A10', deep: '#6B1B07', ink: '#FFFFFF', on: '#FF9A3C', onFold: '#D86F14', off: '#A9401F', offFold: '#8A2E12', onInk: C.INK, offInk: '#FFFFFF', sheet: '#FFFFFF' }],
    group: [{ color: '#FFB648', deep: '#EE8B1C', ink: C.INK, on: '#FF5A2B', onFold: '#D63E12', off: '#FFD186', offFold: '#F2B755', onInk: C.INK, offInk: C.INK }, { color: '#7A3D06', deep: '#582A02', ink: '#FFFFFF', on: '#FF7A3D', onFold: '#CF4F16', off: '#945314', offFold: '#7A4109', onInk: C.INK, offInk: '#FFFFFF' }],
    routine: [{ color: '#FF86BE', deep: '#EC5C9F', ink: C.INK, on: '#C81E6B', onFold: '#94104B', off: '#FFD3E5', offFold: '#F7ABCC', hollow: '#F56FAE' }, { color: '#8A1450', deep: '#670B39', ink: '#FFFFFF', on: '#FF4FA0', onFold: '#CC2A76', off: '#FFCDE2', offFold: '#E796BC', hollow: '#A62566' }],
    money: [{ color: '#12A366', deep: '#0A7A4B', ink: C.INK, pale: '#C6F5D3', paleFold: '#8FDDA8', gold: '#FFC83A' }, { color: '#0B5B3B', deep: '#064029', ink: '#FFFFFF', pale: '#BFF0CD', paleFold: '#86CF9F', gold: '#FFC83A' }],
    timer: [{ color: '#2E63FF', deep: '#1B43CF', ink: '#FFFFFF', tube: '#A8C8FF', tubeFold: '#7BA3F0', mark: '#7E9FFF' }, { color: '#182A96', deep: '#101C6E', ink: '#FFFFFF', tube: '#7FA6FF', tubeFold: '#5078DE', mark: '#5268C9' }]
  };
  C.theme = name => T[name][window.Ledger.part === 'night' ? 1 : 0];

  /* ---- words and figures ---- */
  const FACE = ', "Gabarito", system-ui, -apple-system, Roboto, sans-serif', cache = new Map(); let probe = document.createElement('canvas').getContext('2d');
  const font = (size, weight) => `${weight} ${size}px Gabarito, system-ui, -apple-system, Roboto, sans-serif`;
  C.clearWidths = () => cache.clear();
  /** Width of a text at 1 px size. */
  const unit = (s, weight) => { const k = weight + s; let w = cache.get(k); if (w === undefined) { if (cache.size > 900) cache.clear(); probe.font = font(100, weight); w = probe.measureText(s).width / 100; cache.set(k, w); } return w; };
  C.width = (s, size, weight = 600) => unit(s, weight) * size;
  /** The largest size up to `size` at which the text is no wider than max. */
  C.fit = (s, size, weight, max) => Math.min(size, max / (unit(s, weight) || 1));
  C.text = (ctx, s, x, y, size, weight = 600, color, align = 'left') => { ctx.font = font(size, weight); ctx.textAlign = align; if (color) ctx.fillStyle = color; ctx.fillText(s, x, y); };
  /** Cuts a text to a width with an ellipsis. */
  C.clip = (s, size, weight, max) => { if (C.width(s, size, weight) <= max) return s; while (s.length > 1 && C.width(s + '…', size, weight) > max) s = s.slice(0, -1).trimEnd(); return s + '…'; };
  const cell = weight => Math.max(...'0123456789'.split('').map(d => unit(d, weight)));
  const slot = (c, weight, d) => c >= '0' && c <= '9' ? d : unit(c, weight);
  C.figuresWidth = (s, size, weight = 800) => { const d = cell(weight); let w = 0; for (const c of s) w += slot(c, weight, d); return w * size; };
  /** Figures in equal cells, so a running clock does not shake. */
  C.figures = (ctx, s, x, y, size, weight = 800, color, align = 'left') => {
    ctx.font = font(size, weight); ctx.textAlign = 'center'; if (color) ctx.fillStyle = color; const d = cell(weight), w = C.figuresWidth(s, size, weight); let q = align === 'center' ? x - w / 2 : align === 'right' ? x - w : x;
    for (const c of s) { const k = slot(c, weight, d) * size; ctx.fillText(c, q + k / 2, y); q += k; }
    return w;
  };
  /** A running clock: the seconds sit in equal cells, the rest is set normally, so it neither shakes nor looks spaced out. */
  C.clockWidth = (s, size) => unit(s.slice(0, -2), 800) * size + cell(800) * 2 * size * .96;
  C.clock = (ctx, s, x, y, size, color) => { const head = s.slice(0, -2), d = cell(800) * size * .96, w = C.clockWidth(s, size); let q = x - w / 2; ctx.font = font(size, 800); ctx.textAlign = 'left'; ctx.fillStyle = color; ctx.fillText(head, q, y); q += unit(head, 800) * size; ctx.textAlign = 'center'; ctx.fillText(s.at(-2), q + d / 2, y); ctx.fillText(s.at(-1), q + d * 1.5, y); };
  C.CAP = .7; // height of a figure as a part of its size

  /* ---- shapes ---- */
  C.dot = (ctx, x, y, r, color) => { ctx.fillStyle = color; ctx.beginPath(); ctx.arc(x, y, Math.max(0, r), 0, TAU); ctx.fill(); };
  C.oval = (ctx, x, y, rx, ry, color, rot = 0) => { ctx.fillStyle = color; ctx.beginPath(); ctx.ellipse(x, y, Math.max(0, rx), Math.max(0, ry), rot, 0, TAU); ctx.fill(); };
  /** A soft-cornered box (a squircle more than a rounded rectangle), centred on x, y. */
  C.blob = (ctx, x, y, w, h, r = Math.min(w, h) / 2) => {
    const a = w / 2, b = h / 2, k = r * .36; r = Math.min(r, a, b); ctx.beginPath(); ctx.moveTo(x - a + r, y - b); ctx.lineTo(x + a - r, y - b); ctx.bezierCurveTo(x + a - k, y - b, x + a, y - b + k, x + a, y - b + r); ctx.lineTo(x + a, y + b - r); ctx.bezierCurveTo(x + a, y + b - k, x + a - k, y + b, x + a - r, y + b); ctx.lineTo(x - a + r, y + b); ctx.bezierCurveTo(x - a + k, y + b, x - a, y + b - k, x - a, y + b - r); ctx.lineTo(x - a, y - b + r); ctx.bezierCurveTo(x - a, y - b + k, x - a + k, y - b, x - a + r, y - b); ctx.closePath();
  };
  C.icon = {
    pause(ctx, x, y, s, color) { ctx.fillStyle = color; for (const d of [-1, 1]) { C.blob(ctx, x + d * s * .24, y, s * .27, s * .86, s * .1); ctx.fill(); } },
    play(ctx, x, y, s, color) { ctx.fillStyle = color; ctx.strokeStyle = color; ctx.lineJoin = 'round'; ctx.lineWidth = s * .18; ctx.beginPath(); ctx.moveTo(x - s * .24, y - s * .34); ctx.lineTo(x + s * .36, y); ctx.lineTo(x - s * .24, y + s * .34); ctx.closePath(); ctx.fill(); ctx.stroke(); },
    check(ctx, x, y, s, color) { ctx.strokeStyle = color; ctx.lineCap = ctx.lineJoin = 'round'; ctx.lineWidth = s * .2; ctx.beginPath(); ctx.moveTo(x - s * .36, y + s * .02); ctx.lineTo(x - s * .1, y + s * .28); ctx.lineTo(x + s * .38, y - s * .28); ctx.stroke(); },
    plus(ctx, x, y, s, color) { ctx.strokeStyle = color; ctx.lineCap = 'round'; ctx.lineWidth = s * .2; ctx.beginPath(); ctx.moveTo(x - s * .36, y); ctx.lineTo(x + s * .36, y); ctx.moveTo(x, y - s * .36); ctx.lineTo(x, y + s * .36); ctx.stroke(); },
    cross(ctx, x, y, s, color) { ctx.strokeStyle = color; ctx.lineCap = 'round'; ctx.lineWidth = s * .18; ctx.beginPath(); ctx.moveTo(x - s * .3, y - s * .3); ctx.lineTo(x + s * .3, y + s * .3); ctx.moveTo(x + s * .3, y - s * .3); ctx.lineTo(x - s * .3, y + s * .3); ctx.stroke(); }
  };

  /* ---- the buttons over the drawing ----
     A layer is a plain <div>. Between begin() and end() each hit() puts a real, invisible <button data-do> (or a <p> for words
     that are only read) at a place; what is not named again is taken away. Nothing is touched while nothing changes. */
  C.Layer = class {
    constructor(el) { this.el = el; this.map = new Map(); this.stamp = 0; }
    begin() { this.stamp++; this.order = 0; return this; }
    hit(hook, x, y, w, h, text, o = {}) { return this.put('b:' + hook + (o.k || ''), 'button', x, y, w, h, text, o, hook); }
    /** Words for screen readers, on the spot where they are drawn. */
    say(k, x, y, w, h, text) { return this.put('p:' + k, 'p', x, y, w, h, text, {}, ''); }
    put(key, tag, x, y, w, h, text, o, hook) {
      const W = C.W; if (!o.free) { if (x < 0) { w += x; x = 0; } if (x + w > W) w = W - x; }
      let q = this.map.get(key);
      if (!q) { const e = document.createElement(tag); if (tag === 'button') { e.type = 'button'; e.dataset.do = hook; } this.el.append(e); q = { e, box: '', text: null, stamp: 0, z: null }; this.map.set(key, q); }
      q.stamp = this.stamp; const box = `${x | 0},${y | 0},${w | 0},${h | 0}`;
      if (box !== q.box) { q.box = box; const s = q.e.style; s.left = (x | 0) + 'px'; s.top = (y | 0) + 'px'; s.width = (w | 0) + 'px'; s.height = (h | 0) + 'px'; }
      if (text !== q.text) { q.text = text; q.e.textContent = text; }
      if (o.pressed !== undefined) { const v = String(o.pressed); if (q.pressed !== v) q.e.setAttribute('aria-pressed', q.pressed = v); }
      const z = o.z || ''; if (z !== q.z) { q.z = z; q.e.style.zIndex = z; }
      return q.e;
    }
    end() { for (const [k, q] of this.map) if (q.stamp !== this.stamp) { q.e.remove(); this.map.delete(k); } }
    clear() { this.begin(); this.end(); }
  };
})();
