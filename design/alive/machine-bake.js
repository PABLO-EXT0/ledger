/* Machine: how the materials are made. Each part is rendered once per time of day into a canvas, pixel by pixel, from its
   surface normals: one soft window at the top left, a dim room, and the enamel panel seen in reflections. After that only
   transforms move. In Compose: run the same once into bitmaps, or ship the pictures. */
(() => {
  'use strict';
  const M = window.M = {}, clamp = Kit.clamp, sm = (a, b, v) => { const t = clamp((v - a) / (b - a)); return t * t * (3 - 2 * t); };
  M.sm = sm;
  M.dpr = Math.min(2, Math.max(1, window.devicePixelRatio || 1));

  /* ---- colour: everything is lit in linear light ---- */
  const lin = c => (c /= 255) <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  const hexes = {};
  const hex = M.hex = s => hexes[s] ||= [lin(parseInt(s.slice(1, 3), 16)), lin(parseInt(s.slice(3, 5), 16)), lin(parseInt(s.slice(5, 7), 16))];
  const GAMMA = new Uint8Array(4097); for (let i = 0; i < 4097; i++) { const c = i / 4096; GAMMA[i] = Math.round(255 * (c <= 0.0031308 ? c * 12.92 : 1.055 * c ** (1 / 2.4) - 0.055)); }
  const out = c => { c = c <= 0 ? 0 : c < 0.75 ? c : 0.75 + 0.25 * (1 - Math.exp((0.75 - c) / 0.25)); return GAMMA[(c * 4096) | 0]; };

  /* ---- the light of the room at each part of the day ---- */
  const LIGHTS = {
    morning: { metal: [1.02, 1.07, 1.10], flat: 1.03, amb: 0.50, key: [0.98, 1.0, 1.03], box: [9.0, 9.8, 10.4], sky: '#c9d8dc', wall: '#5f7672', floor: '#26302e', panel: '#9bc6ba', shadow: 0.30, glow: 0 },
    day: { metal: [1.04, 1.05, 1.02], flat: 1.0, amb: 0.46, key: [1.0, 0.995, 0.97], box: [9.6, 9.4, 8.8], sky: '#c6cfc6', wall: '#5e6c66', floor: '#262b29', panel: '#8db8a6', shadow: 0.34, glow: 0 },
    evening: { metal: [0.86, 0.70, 0.48], flat: 0.74, amb: 0.40, key: [1.10, 0.93, 0.70], box: [8.4, 5.6, 2.9], sky: '#8a7a5c', wall: '#4c4636', floor: '#1d1d18', panel: '#7a9a83', shadow: 0.42, glow: 0.35 },
    night: { metal: [0.15, 0.20, 0.215], flat: 0.17, amb: 0.55, key: [0.72, 0.95, 1.05], box: [0.75, 1.0, 1.1], sky: '#15201f', wall: '#0b1211', floor: '#050808', panel: '#11241f', shadow: 0.62, glow: 1 }
  };
  let L, KX = -0.50, KY = -0.62, KZ = 0.604, amb = 0, kp = 0, sky, wall, floor, pan, box;
  const C = [-0.50, -0.62, 0.604]; // where the window is
  // two axes across the window
  const UX = [0.77, -0.62, 0], n1 = Math.hypot(UX[0], UX[1]); UX[0] = 0.62 / Math.hypot(0.62, 0.5); UX[1] = -0.5 / Math.hypot(0.62, 0.5); UX[2] = 0;
  const VX = [C[1] * UX[2] - C[2] * UX[1], C[2] * UX[0] - C[0] * UX[2], C[0] * UX[1] - C[1] * UX[0]];
  M.light = name => {
    L = M.L = LIGHTS[name]; amb = L.flat * L.amb; kp = L.flat * (1 - L.amb) / KZ;
    sky = hex(L.sky); wall = hex(L.wall); floor = hex(L.floor); pan = hex(L.panel); box = L.box; M.part = name;
  };
  M.LIGHTS = LIGHTS;

  /* What a mirror would see in the direction (x, y, z); soft is how blurred the surface makes it. */
  let er = 0, eg = 0, eb = 0, ground = null, gk = 1;
  /** What lies around a part and shows in its edges: null is the panel, or a linear colour with its own light. */
  M.ground = (c, k = 1) => { ground = c; gk = k; };
  function env(x, y, z, soft) {
    const up = -y;
    if (z < 0) { const f = 0.35 + 0.65 * sm(0, -0.8, z), q = f * (ground ? gk : L.flat), c = ground || pan; er = c[0] * q; eg = c[1] * q; eb = c[2] * q; }
    else {
      const t = sm(-0.75, 0.95, up), s = t * t;
      er = floor[0] + (wall[0] - floor[0]) * t + (sky[0] - wall[0]) * s; eg = floor[1] + (wall[1] - floor[1]) * t + (sky[1] - wall[1]) * s; eb = floor[2] + (wall[2] - floor[2]) * t + (sky[2] - wall[2]) * s;
    }
    const h = Math.abs(z), dark = soft > 0.5 ? 0 : (1 - sm(0, 0.16 + soft * 0.4, h)) * 0.75; // the dark line where panel and room meet
    er *= 1 - dark; eg *= 1 - dark; eb *= 1 - dark;
    const w = x * C[0] + y * C[1] + z * C[2];
    if (w > 0.05) {
      const u = Math.abs((x * UX[0] + y * UX[1]) / w), v = Math.abs((x * VX[0] + y * VX[1] + z * VX[2]) / w), e = 0.05 + soft * 0.75, a = 0.30, b = 0.21;
      const q = (1 - sm(a - e * 0.5, a + e, u)) * (1 - sm(b - e * 0.5, b + e, v)) * (a * b) / ((a + e * 0.55) * (b + e * 0.55));
      er += box[0] * q; eg += box[1] * q; eb += box[2] * q;
    }
  }

  /* Metal sees a brighter room: light walls towards the window, one dark line where the room ends, a weak bounce from the other side,
     and round its edge the panel in shade. */
  const RAMP = [[-1.01, 0.12], [-0.88, 0.24], [-0.68, 0.46], [-0.50, 0.24], [-0.33, 0.05], [-0.16, 0.12], [0.04, 0.44], [0.26, 0.80], [0.55, 0.97], [1.01, 0.72]];
  function metal(x, y, z, soft) {
    const a = -(x * 0.628 + y * 0.778); let i = 1; while (i < RAMP.length - 1 && a > RAMP[i][0]) i++;
    const p = RAMP[i - 1], q = RAMP[i], t = clamp((a - p[0]) / (q[0] - p[0])), v = p[1] + (q[1] - p[1]) * t * t * (3 - 2 * t), c = sm(0.50, 0.97, z) * sm(-0.32, -0.02, a), m = L.metal, r = (v * (1 - c) + 0.50 * c) * (1 - soft * 0.5) + 0.42 * soft * 0.5;
    er = r * m[0]; eg = r * m[1]; eb = r * m[2];
    const s = 1 - sm(-0.10, 0.10, z); if (s > 0) { const f = 0.62 - 0.50 * sm(0, 0.95, -z), k = ground ? gk : L.flat, g = ground || pan; er += (g[0] * f * k - er) * s; eg += (g[1] * f * k - eg) * s; eb += (g[2] * f * k - eb) * s; }
    const w = x * C[0] + y * C[1] + z * C[2];
    if (w > 0.05) {
      const u = Math.abs((x * UX[0] + y * UX[1]) / w), n = Math.abs((x * VX[0] + y * VX[1] + z * VX[2]) / w), e = 0.10 + soft * 0.75, qk = (1 - sm(0.36 - e * 0.5, 0.36 + e, u)) * (1 - sm(0.26 - e * 0.5, 0.26 + e, n)) * 0.0936 / ((0.36 + e * 0.55) * (0.26 + e * 0.55));
      er += box[0] * qk * 0.5; eg += box[1] * qk * 0.5; eb += box[2] * qk * 0.5;
    }
  }

  /* ---- materials: colour when lying flat in the light, how much they mirror, how soft, metal or not ---- */
  const MAT = M.MAT = {
    bakelite: { c: '#23201d', s: 0.055, soft: 0.10 }, matte: { c: '#1e1f1e', s: 0.03, soft: 0.6 }, ivory: { c: '#f0e7d0', s: 0.045, soft: 0.22 }, bone: { c: '#e2d8bf', s: 0.045, soft: 0.25 },
    chrome: { c: '#eef2f0', s: 0.92, soft: 0.02, metal: 1 }, nickel: { c: '#d9ddd8', s: 0.80, soft: 0.16, metal: 1 }, steel: { c: '#a9b2ae', s: 0.6, soft: 0.34, metal: 1 }, brass: { c: '#e0bf7a', s: 0.85, soft: 0.10, metal: 1 },
    red: { c: '#c8251b', s: 0.06, soft: 0.09 }, green: { c: '#17825a', s: 0.055, soft: 0.16 }, blue: { c: '#2c68b8', s: 0.055, soft: 0.16 }, orange: { c: '#e8741c', s: 0.06, soft: 0.10 }, pink: { c: '#e0527f', s: 0.055, soft: 0.16 }
  };
  let R = 0, G = 0, B = 0;
  /** Lights one point with the normal (x, y, 1) before scaling. ao is how open it lies, 0 to 1. */
  function lit(m, x, y, ao = 1) {
    const n = 1 / Math.sqrt(x * x + y * y + 1), nx = x * n, ny = y * n, nz = n, c = m.l || (m.l = hex(m.c));
    let d = nx * KX + ny * KY + nz * KZ; d = d > 0 ? d : 0;
    (m.metal ? metal : env)(2 * nz * nx, 2 * nz * ny, 2 * nz * nz - 1, m.soft);
    const o = 0.25 + 0.75 * ao;
    if (m.metal) { const f = m.s; R = er * c[0] * f * o; G = eg * c[1] * f * o; B = eb * c[2] * f * o; return; }
    const g = 1 - nz, g2 = g * g, f = m.s + (0.55 - m.s) * g2 * g2 * g, a = amb * (1 - ny * 0.35) * ao, k = L.key, q = kp * d * (0.35 + 0.65 * ao);
    R = c[0] * (a + q * k[0]) + er * f * o; G = c[1] * (a + q * k[1]) + eg * f * o; B = c[2] * (a + q * k[2]) + eb * f * o;
  }
  /** How much lighter or darker enamel with this slope is than the flat panel: draws black or white over it and returns how much. */
  function rim(x, y, k = 1) {
    const n = 1 / Math.sqrt(x * x + y * y + 1), nx = x * n, ny = y * n; let d = nx * KX + ny * KY + n * KZ; d = d > 0 ? d : 0;
    const v = (amb * (1 - ny * 0.35) + kp * d) / L.flat; env(2 * n * nx, 2 * n * ny, 2 * n * n - 1, 0.25); const g = 1 - n, s = er * (0.05 + 0.5 * g * g * g) * 2.2;
    if (v < 1) { R = G = B = s * 0.3; return clamp((1 - v) * k + s * 0.2); }
    R = L.key[0]; G = L.key[1]; B = L.key[2]; return clamp(((v - 1) * 0.55 + s) * k * (L.flat < 0.4 ? 0.4 : 1));
  }
  const P = M.px = { rim, // what a recipe uses for one pixel
    lit, env, set(r, g, b) { R = r; G = g; B = b; }, add(c, k) { R += c[0] * k; G += c[1] * k; B += c[2] * k; }, mul(k) { R *= k; G *= k; B *= k; }, mix(c, t) { R += (c[0] - R) * t; G += (c[1] - G) * t; B += (c[2] - B) * t; }, get R() { return R; }, get G() { return G; }, get B() { return B; }, get er() { return er; }, get eg() { return eg; }, get eb() { return eb; }
  };

  /* ---- distance to a rounded box (negative inside); gx, gy point outward ---- */
  const D = M.sd = { gx: 0, gy: 0 };
  M.rbox = (x, y, hw, hh, r) => {
    const sx = x < 0 ? -1 : 1, sy = y < 0 ? -1 : 1, ax = x * sx - hw + r, ay = y * sy - hh + r;
    if (ax > 0 && ay > 0) { const l = Math.sqrt(ax * ax + ay * ay) || 1e-6; D.gx = sx * ax / l; D.gy = sy * ay / l; return l - r; }
    if (ax > ay) { D.gx = sx; D.gy = 0; return ax - r; }
    D.gx = 0; D.gy = sy; return ay - r;
  };
  M.disc = (x, y, r) => { const l = Math.sqrt(x * x + y * y) || 1e-6; D.gx = x / l; D.gy = y / l; return l - r; };
  /** Slope of a rounded edge: d is the distance inside, w its width, top the steepest angle in degrees. */
  M.edge = (d, w, top = 78) => { const u = 1 - clamp(d / w); return u <= 0 ? 0 : Math.tan(top * Math.PI / 180 * u * (0.55 + 0.45 * u)); };

  /* ---- painting pixels onto a canvas ---- */
  const tmp = document.createElement('canvas'), tx = tmp.getContext('2d', { willReadFrequently: true });
  /** Runs fn(x, y) for every device pixel of the box (CSS pixels). fn lights the pixel and returns how much it covers. */
  let band = null, cost = 0; // band: only these rows of the part are wanted just now; cost: samples taken, to keep a frame short
  M.unbanded = fn => { const b = band; band = null; try { fn(); } finally { band = b; } };
  M.field = (ctx, x0, y0, w, h, fn, fine) => {
    const s = M.dpr; w += x0; h += y0; x0 = Math.floor(x0 * s) / s; y0 = Math.floor(y0 * s) / s; // whole device pixels only
    if (band) { y0 = Math.max(y0, band[0]); h = Math.min(h, band[1]); if (h - y0 < 0.01) return; }
    const W = Math.max(1, Math.ceil((w - x0) * s - 1e-6)), H = Math.max(1, Math.ceil((h - y0) * s - 1e-6));
    cost += W * H * (fine ? 3 : 1);
    if (tmp.width < W || tmp.height < H) { tmp.width = Math.max(tmp.width, W); tmp.height = Math.max(tmp.height, H); }
    const im = tx.createImageData(W, H), a = im.data; let i = 0;
    for (let y = 0; y < H; y++) for (let x = 0; x < W; x++, i += 4) {
      let o;
      if (fine) { // four samples for each pixel, for small bright parts
        let r = 0, g = 0, b = 0; o = 0;
        for (let k = 0; k < 4; k++) { const c = fn(x0 + (x + (k & 1 ? 0.75 : 0.25)) / s, y0 + (y + (k & 2 ? 0.75 : 0.25)) / s); if (c > 0) { r += Math.min(R, 1.6) * c; g += Math.min(G, 1.6) * c; b += Math.min(B, 1.6) * c; o += c; } }
        if (o > 0) { R = r / o; G = g / o; B = b / o; o /= 4; }
      } else o = fn(x0 + (x + 0.5) / s, y0 + (y + 0.5) / s);
      if (o > 0.002) { a[i] = out(R); a[i + 1] = out(G); a[i + 2] = out(B); a[i + 3] = o >= 1 ? 255 : (o * 255 + 0.5) | 0; }
    }
    tx.clearRect(0, 0, W, H); tx.putImageData(im, 0, 0);
    ctx.drawImage(tmp, 0, 0, W, H, x0, y0, W / s, H / s);
  };
  /** Coverage at a distance from an edge, one device pixel wide. */
  M.cover = d => { const v = 0.5 - d * M.dpr; return v < 0 ? 0 : v > 1 ? 1 : v; };
  /** Shadow of something whose distance function is sd: a tight contact shadow and a soft one, both away from the light. */
  M.shade = (sd, x, y, lift = 1, k = 1) => {
    const a = L.shadow * k, c = 1 - sm(-1.4, 1.8, sd(x - 0.8 * lift, y - 1.2 * lift)), s = 1 - sm(-5 * lift, 8.5 * lift, sd(x - 3.6 * lift, y - 5.2 * lift));
    return clamp(1 - (1 - a * 0.95 * c) * (1 - a * 1.05 * s));
  };

  /* ---- a baked part: a canvas that is redrawn when the light changes ---- */
  const recipes = M.recipes = {}, parts = new Set(), cache = new Map();
  /** Canvas for a recipe, w by h in CSS pixels, with pad pixels more on every side for its shadow. Same key, same picture. */
  const keyOf = (name, w, h, o) => `${M.part}|${name}|${w}|${h}|${JSON.stringify(o)}`, half = new Map();
  function master(name, w, h, o) {
    const key = keyOf(name, w, h, o); let c = cache.get(key);
    if (c) return c;
    if (band) { M.unbanded(() => { c = master(name, w, h, o); }); return c; }
    const pad = o.pad ?? 0, s = M.dpr; c = document.createElement('canvas'); c.width = Math.round((w + 2 * pad) * s); c.height = Math.round((h + 2 * pad) * s);
    const g = c.getContext('2d'); g.scale(s, s); g.translate(pad, pad); recipes[name](g, w, h, o, pad); cache.set(key, c); return c;
  }
  M.master = master;
  /** The same picture made a few rows at a time: call it again until it gives true. */
  M.slice = (name, w, h, o) => {
    const key = keyOf(name, w, h, o); if (cache.has(key)) return true;
    let j = half.get(key); if (!j) { const pad = o.pad ?? 0, s = M.dpr, c = document.createElement('canvas'); c.width = Math.round((w + 2 * pad) * s); c.height = Math.round((h + 2 * pad) * s); const g = c.getContext('2d'); g.scale(s, s); g.translate(pad, pad); half.set(key, j = { c, g, pad, row: 0, n: Math.max(4, Math.ceil(5000 / c.width)) }); }
    const s = M.dpr, y0 = j.row / s - j.pad, y1 = Math.min(j.c.height, j.row + j.n) / s - j.pad; j.row += j.n; j.g.save(); j.g.beginPath(); j.g.rect(-j.pad, y0, w + 2 * j.pad, y1 - y0); j.g.clip(); band = [y0, y1];
    try { recipes[name](j.g, w, h, o, j.pad); } finally { band = null; j.g.restore(); }
    if (j.row < j.c.height) return false; half.delete(key); cache.set(key, j.c); return true;
  };
  const css = p => { const q = p.o.pad ?? 0; p.el.style.cssText = `left:${p.x - q}px;top:${p.y - q}px;width:${p.w + 2 * q}px;height:${p.h + 2 * q}px`; };
  M.put = (name, w, h, o = {}, cls = '') => {
    const el = document.createElement('canvas'); el.className = 'bk ' + cls; el.setAttribute('aria-hidden', 'true');
    const p = { el, name, w, h, o, x: 0, y: 0, stale: false,
      draw() { const m = master(p.name, p.w, p.h, p.o); el.width = m.width; el.height = m.height; el.getContext('2d').drawImage(m, 0, 0); p.stale = false; return p; },
      soon: () => { if (!p.stale) return false; if (!M.slice(p.name, p.w, p.h, p.o)) return true; p.draw(); return false; },
      at(x, y) { p.x = x; p.y = y; css(p); return p; },
      size(w2, h2, o2 = p.o) { if (w2 === p.w && h2 === p.h && o2 === p.o) return p; p.w = w2; p.h = h2; p.o = o2; css(p); return p.draw(); } };
    css(p); if (M.lazy) { p.stale = true; M.later(p.soon); } else p.draw(); parts.add(p); el._part = p; return p;
  };
  M.drop = p => parts.delete(p);
  /** Work that can wait: a little of it in every frame. A job that gives true is not finished and goes on in the next one. */
  const later = []; let busy = null;
  M.later = fn => { later.push(fn); busy ||= Kit.frames(() => { const t = performance.now(); cost = 0; for (let n = 0; later.length && n < 8 && cost < 9000 && performance.now() - t < 1.4; n++) { const f = later.shift(); if (f() === true) later.unshift(f); } if (!later.length) { busy = null; return false; } }); };
  M.ahead = (name, w, h, o) => M.later(() => !M.slice(name, w, h, o));
  const extra = new Set(); M.onLight = fn => { extra.add(fn); return () => extra.delete(fn); };
  /** New light: throw the old pictures away and draw every part again, what is on screen first. */
  M.relight = name => {
    if (M.part === name) return; cache.clear(); half.clear(); later.length = 0; M.light(name);
    for (const p of parts) if (!p.el.isConnected && !p.keep) parts.delete(p); else if (p.el.offsetParent) p.draw(); else { p.stale = true; M.later(p.soon); }
    for (const f of extra) if (f() === false) extra.delete(f);
  };
  /** Makes sure everything inside el is drawn in the present light. */
  M.fresh = el => { for (const c of el.querySelectorAll('canvas.bk')) if (c._part?.stale) c._part.draw(); };
  M.lazy = false;
  M.light('day');
})();
