/* Machine: the recipes. Each draws one part at its size, lit by machine-bake.js. All lengths are CSS pixels. */
(() => {
  'use strict';
  const M = window.M, { px, field, rbox, disc, cover, shade, edge, sm, sd, recipes: r, MAT } = M, clamp = Kit.clamp, TAU = Math.PI * 2;
  M.FACE = { ivory: '#f1e8d2', ink: '#171614' };
  const text = (g, s, x, y, font, color, align = 'center') => { g.font = font; g.fillStyle = color; g.textAlign = align; g.textBaseline = 'alphabetic'; g.fillText(s, x, y); };
  /** Draws figures centred on their real height and width, not on the font's box. */
  const mid = M.mid = (g, s, x, y, font, color) => { g.font = font; g.textAlign = 'left'; g.textBaseline = 'alphabetic'; const m = g.measureText(s); g.fillStyle = color; g.fillText(s, x - (m.actualBoundingBoxRight - m.actualBoundingBoxLeft) / 2, y + (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) / 2); };

  /* ---- an ivory face, lit from the front by day and from behind at night ---- */
  const deep = M.hex('#8a4d12'), warm = M.hex('#f2b04e'), hot = M.hex('#ffedba');
  /** open: how far inside the opening; heat: 0 far from the bulb behind the face, 1 next to it. */
  M.face = (open, heat, nx, ny) => {
    px.lit(MAT.ivory, nx, ny, 0.62 + 0.38 * sm(0, 7, open));
    const g = M.L.glow; if (!g) return;
    const h = heat < 0 ? 0 : heat > 1 ? 1 : heat; px.mul(1 - g * 0.55);
    px.add(deep, g * 0.42 * (1 - h)); px.add(warm, g * 0.95 * h * (1 - 0.45 * h)); px.add(hot, g * 0.92 * h * h);
  };
  M.lampGround = () => { // the light a lit face throws back on the parts that stand in it
    const g = M.L.glow; if (g === 1) M.ground(M.hex('#ffcf83'), 0.85); else M.ground(M.hex('#e9dcc0'), 0.62 * M.L.flat);
  };

  /* ================ the winding dial ================ */
  // radii as parts of the outer radius; o.k makes the knob smaller where the numbers need the room
  const DIAL = M.DIAL = { bezel: 0.052, skirt: 0.605, foot: 0.505, head: 0.405, cap: 0.375 };
  r.dialring = (g, w, h, o, pad) => {
    const c = w / 2, RO = c, Ri = RO - Math.max(4, RO * DIAL.bezel), Rk = RO * DIAL.skirt * (o.k || 1), all = [-pad, -pad, w + 2 * pad, w + 2 * pad];
    const outer = (x, y) => Math.hypot(x, y) - RO, knob = (x, y) => Math.hypot(x, y) - Rk;
    field(g, ...all, (X, Y) => { const x = X - c, y = Y - c, d = outer(x, y); if (d < -2) return 0; px.set(0, 0.004, 0.003); return shade(outer, x, y, 0.8); });
    // the ivory ring slopes down to the knob; the bezel shades its upper left, the knob its lower right
    field(g, c - Ri - 1, c - Ri - 1, 2 * Ri + 2, 2 * Ri + 2, (X, Y) => {
      const x = X - c, y = Y - c, q = Math.hypot(x, y), a = cover(q - Ri - 0.5); if (!a) return 0;
      const n = M.L.glow === 1; M.face(Ri - q, 1 - (q - Rk) / (Ri - Rk) * 0.86, -x / q * 0.10, -y / q * 0.10);
      px.mul(1 - (n ? 0.16 : 0.34) * (1 - sm(-1, 6, Ri - Math.hypot(x + 2.2, y + 3)))); px.mul(1 - (n ? 0.45 : 1) * shade(knob, x, y, 1.35, 1.15)); return a;
    });
    M.lampGround(); field(g, c - RO - 1, c - RO - 1, 2 * RO + 2, 2 * RO + 2, (X, Y) => { // bezel: a rounded ring of black bakelite
      const x = X - c, y = Y - c, q = Math.hypot(x, y), a = Math.min(cover(q - RO), cover(Ri - q)); if (!a) return 0;
      const t = (q - Ri) / (RO - Ri), s = Math.tan((t - 0.40) * 2.3); if (t > 0.5) M.ground(null); else M.lampGround(); px.lit(MAT.bakelite, x / q * s, y / q * s, 0.6 + 0.4 * t); return a;
    }); M.ground(null);
    /* the scale */
    const ink = M.FACE.ink, big = w > 240, R1 = Ri - (big ? 5 : 3.5), five = big ? 14 : 8.5, one = big ? 8 : 5;
    g.save(); g.translate(c, c); g.strokeStyle = ink; g.lineCap = 'butt';
    for (let i = 0; i < 60; i++) { g.save(); g.rotate(i / 60 * TAU); g.lineWidth = i % 5 ? (big ? 1.1 : 0.9) : (big ? 2.6 : 1.9); g.beginPath(); g.moveTo(0, -R1); g.lineTo(0, -R1 + (i % 5 ? one : five)); g.stroke(); g.restore(); }
    const fs = o.fs, Rn = o.rn ?? (R1 - five - fs * 0.60), step = o.step || 5;
    for (let i = 0; i < 60; i += step) { const a = i / 60 * TAU; mid(g, String(i), Math.sin(a) * Rn, -Math.cos(a) * Rn, `700 ${fs}px "Barlow Condensed", "Arial Narrow", sans-serif`, ink); }
    g.restore();
  };
  /* The knob without its flutes: skirt, foot, head and the domed cap. Its light never turns. */
  r.knob = (g, w, h, o, pad) => {
    const c = w / 2, z = o.k || 1, k = c * DIAL.skirt * z, f = c * DIAL.foot * z, e = c * DIAL.head * z, m = MAT.bakelite;
    M.lampGround();
    field(g, c - k - 2, c - k - 2, 2 * k + 4, 2 * k + 4, (X, Y) => {
      const x = X - c, y = Y - c, q = Math.hypot(x, y), ux = x / (q || 1), uy = y / (q || 1), a = cover(q - k); if (!a) return 0;
      let s, ao = 1;
      if (q > f) { const t = (q - f) / (k - f); s = 0.22 + 2.6 * sm(0.62, 1.04, t) ** 1.7; ao = 0.42 + 0.58 * sm(0, 0.42, t); }
      else if (q > e) { s = 1.3; ao = 0.6; }
      else { const t = q / e; s = 0.50 * t ** 1.25 + 2.4 * sm(0.84, 1.02, t) ** 1.8; }
      px.lit(m, ux * s, uy * s, ao); return a;
    }); M.ground(null);
  };
  /* The fluted wall, for one of the steps between two flutes. n flutes; step 0 to 1. */
  r.flutes = (g, w, h, o, pad) => {
    const c = w / 2, z = (o.k || 1) * (o.R ? o.R / c : 1), f = c * DIAL.foot * z, e = c * DIAL.head * z, m = MAT.bakelite, n = o.n, B2 = { ...m, soft: 0.2, s: 0.07 };
    M.ground([0.02, 0.018, 0.016], 0.6); field(g, c - f - 1, c - f - 1, 2 * f + 2, 2 * f + 2, (X, Y) => {
      const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = Math.min(cover(q - f), cover(e - q)); if (!a) return 0;
      const ux = x / q, uy = y / q, th = Math.atan2(y, x) / TAU * n - o.step, u = th - Math.floor(th) - 0.5; // -0.5 to 0.5 across one flute
      const t = (q - e) / (f - e), v = u / 0.38, d = 1 / M.dpr / (TAU * q / n), rib = clamp((0.38 - Math.abs(u)) / d + 0.5); // rounded ribs with narrow grooves
      const side = Math.tan(clamp(v, -1, 1) * 1.1) * 0.8, s = 0.78 - 0.45 * (1 - sm(0, 0.22, t));
      px.lit(B2, ux * s - uy * side, uy * s + ux * side, (0.35 + 0.65 * rib) * (1 - 0.45 * t)); px.mul(0.28 + 0.72 * rib); return a;
    }); M.ground(null);
  };
  /* The pointer: a smooth rib over the flutes with a line let into it and filled with white; its tip has the section's colour. Pointing up. */
  r.pointer = (g, w, h, o, pad) => {
    const c = w / 2, z = o.k || 1, k = c * DIAL.skirt * z, f = c * DIAL.foot * z, e = c * DIAL.head * z, wd = Math.max(2.6, c * 0.034), rib = wd / 2 + Math.max(1.6, c * 0.018);
    const n = M.L.glow === 1, ev = M.part === 'evening', y0 = c - c * 0.13, white = n ? '#cfc8b2' : ev ? '#e9dcc0' : '#f7f3e8';
    const q = g.createLinearGradient(c - rib, 0, c + rib, 0), l = n ? ['#15130f', '#050505', '#15130f'] : ['#4b4742', '#191715', '#4b4742']; q.addColorStop(0, l[0]); q.addColorStop(0.18, l[1]); q.addColorStop(0.82, l[1]); q.addColorStop(1, l[2]);
    g.fillStyle = q; g.beginPath(); g.roundRect(c - rib, c - f - 0.5, rib * 2, f - e + 3, 1); g.fill();
    g.fillStyle = 'rgba(0,0,0,.55)'; g.beginPath(); g.roundRect(c - wd / 2 - 0.6, c - k + 1.2, wd + 1.2, y0 - c + k - 0.6, [1, 1, wd, wd]); g.fill();
    g.fillStyle = white; g.beginPath(); g.roundRect(c - wd / 2, c - f + 0.5, wd, y0 - c + f - 0.5, [0, 0, wd / 2, wd / 2]); g.fill();
    g.fillStyle = o.tip; g.beginPath(); g.moveTo(c, c - k + 0.6); g.lineTo(c + wd * 1.15, c - f); g.lineTo(c - wd * 1.15, c - f); g.closePath(); g.fill();
  };

  /* ================ split flaps ================ */
  /* A frame of black bakelite around one opening. o.f: how broad the frame is, o.r: outer corner. */
  r.frame = (g, w, h, o, pad) => {
    const f = o.f, rr = o.r ?? 7, m = MAT[o.m || 'bakelite'], cx = w / 2, cy = h / 2, ri = Math.max(2, rr - f * 0.55), outer = (x, y) => rbox(x, y, cx, cy, rr);
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - cx, y = Y - cy, d = outer(x, y); if (d < -2) return 0; px.set(0, 0.004, 0.003); return shade(outer, x, y, 0.7); });
    if (o.back !== 0) { g.fillStyle = o.back || '#070908'; g.beginPath(); g.roundRect(f - 1, f - 1, w - 2 * f + 2, h - 2 * f + 2, ri); g.fill(); }
    field(g, -1, -1, w + 2, h + 2, (X, Y) => {
      const x = X - cx, y = Y - cy, di = rbox(x, y, cx - f, cy - f, ri), ix = sd.gx, iy = sd.gy, d = outer(x, y), a = Math.min(cover(d), cover(-di)); if (!a) return 0;
      const s = edge(-d, f * 0.62, 72) * 1, t = edge(di, f * 0.40, 66); px.lit(m, sd.gx * s - ix * t, sd.gy * s - iy * t, 1); return a;
    });
  };
  /* One blank flap cell, both halves, slightly bowed, with the axle notches at the sides. */
  r.flap = (g, w, h, o) => {
    const cx = w / 2, cy = h / 2, m = { ...MAT.matte, c: '#262624', s: 0.035, soft: 0.5 }, rr = Math.min(4, w * 0.1), gap = o.gap, n = o.notch, night = M.L.glow === 1;
    field(g, 0, 0, w, h, (X, Y) => {
      const x = X - cx, y = Y - cy, up = y < 0, d = rbox(x, up ? y + cy / 2 + gap / 4 : y - cy / 2 - gap / 4, cx, cy / 2 - gap / 4, rr), gx = sd.gx, gy = sd.gy, inner = up ? y > -cy * 0.35 : y < cy * 0.35;
      let a = inner && Math.abs(y) < cy / 2 ? cover(Math.max(Math.abs(x) - cx, gap / 2 - Math.abs(y))) : cover(d);
      if (Math.abs(y) < n * 1.7 && Math.abs(x) > cx - n) a = 0; if (!a) return 0;
      const e = edge(-d, Math.min(2, w * 0.05), 60) * (inner ? 0.35 : 1), t = up ? (y + cy) / cy : y / cy; // 0 to 1 down each half
      px.lit(m, gx * e, gy * e + (up ? -0.16 + 0.30 * t : 0.10 - 0.22 * t), 1);
      if (!up) px.mul(0.70 + 0.30 * sm(0, 0.28, t)); // the upper half shades the lower
      if (night) { const k = 0.030 * (1 - t * 0.6) * (up ? 1 : 0.5); px.add([1, 0.72, 0.36], k); } // a small lamp above the flaps
      return a;
    });
  };
  const PRINT = { morning: '#f7f4ea', day: '#f5f0e2', evening: '#f1e3c4', night: '#f0dcae' };
  M.printed = () => PRINT[M.part];
  /* A flap with its letter. */
  r.glyph = (g, w, h, o) => {
    g.drawImage(M.master('flap', w, h, { gap: o.gap, notch: o.notch }), 0, 0, w, h);
    if (!o.ch.trim()) return;
    const f = `700 ${o.fs}px "Barlow Condensed", "Arial Narrow", sans-serif`; g.save(); g.beginPath(); g.rect(0, 0, w, h / 2 - o.gap / 2); g.rect(0, h / 2 + o.gap / 2, w, h / 2); g.clip();
    g.font = f; g.textBaseline = 'alphabetic'; const cap = g.measureText('H'), t = g.measureText(o.ch), tw = Math.max(t.actualBoundingBoxRight + t.actualBoundingBoxLeft, 1), max = w - Math.max(3, w * 0.1);
    g.translate(w / 2, h * (o.low ? 0.735 : 0.5) + cap.actualBoundingBoxAscent / 2); if (tw > max) g.scale(max / tw, 1);
    const q = g.createLinearGradient(0, -cap.actualBoundingBoxAscent, 0, 0), c = M.printed(); q.addColorStop(0, c); q.addColorStop(0.5, c); q.addColorStop(0.501, Kit.mix(c, '#000000', o.low ? 0 : 0.16)); q.addColorStop(0.72, c); q.addColorStop(1, c);
    g.fillStyle = q; g.fillText(o.ch, -(t.actualBoundingBoxRight - t.actualBoundingBoxLeft) / 2, 0); g.restore();
  };

  /* ================ bat-handle switch ================ */
  /** Distance to a tapered capsule in the plane, from a (radius ra) to b (rb); sets M.along to 0..1 along it. */
  const taper = (px0, py0, ax, ay, bx, by, ra, rb) => {
    const x = px0 - ax, y = py0 - ay, cx = bx - ax, cy = by - ay, h = cx * cx + cy * cy, b = ra - rb; M.along = h ? clamp((x * cx + y * cy) / h) : 1;
    if (h <= b * b + 0.01) return Math.min(Math.hypot(x, y) - ra, Math.hypot(px0 - bx, py0 - by) - rb);
    const qx = Math.abs((x * cy - y * cx) / h), qy = (x * cx + y * cy) / h, c0 = Math.sqrt(h - b * b), k = c0 * qy - b * qx, n = qx * qx + qy * qy;
    return k < 0 ? Math.sqrt(h * n) - ra : k > c0 ? Math.sqrt(h * (n + 1 - 2 * qy)) - rb : c0 * qx + b * qy - ra;
  };
  M.taper = taper;
  /** Normal of a tapered round bar seen from straight above at the point (x, y); false where there is none. */
  const N = [0, 0, 1]; let GLASS;
  const bar = (x, y, a, b, ra, rb) => {
    const bax = b[0] - a[0], bay = b[1] - a[1], baz = b[2] - a[2], ox = x - a[0], oy = y - a[1], oz = 400 - a[2], qx = x - b[0], qy = y - b[1], qz = 400 - b[2], rr = ra - rb;
    const m0 = bax * bax + bay * bay + baz * baz, m1 = bax * ox + bay * oy + baz * oz, m2 = -baz, m3 = -oz, m5 = ox * ox + oy * oy + oz * oz, m6 = -qz, m7 = qx * qx + qy * qy + qz * qz;
    const d2 = m0 - rr * rr, k2 = d2 - m2 * m2, k1 = d2 * m3 - m1 * m2 + m2 * rr * ra, k0 = d2 * m5 - m1 * m1 + m1 * rr * ra * 2 - m0 * ra * ra, h = k1 * k1 - k0 * k2; let t, l;
    if (h >= 0 && Math.abs(k2) > 1e-6) { t = (-Math.sqrt(h) - k1) / k2; const v = m1 - ra * rr + t * m2; if (v > 0 && v < d2) { N[0] = d2 * ox - bax * v; N[1] = d2 * oy - bay * v; N[2] = d2 * (oz - t) - baz * v; l = Math.hypot(...N); N[0] /= l; N[1] /= l; N[2] /= l; return true; } }
    const h1 = m3 * m3 - m5 + ra * ra, h2 = m6 * m6 - m7 + rb * rb; if (h1 < 0 && h2 < 0) return false;
    let best = 1e9; if (h1 >= 0) { t = -m3 - Math.sqrt(h1); best = t; N[0] = ox / ra; N[1] = oy / ra; N[2] = (oz - t) / ra; }
    if (h2 >= 0) { t = -m6 - Math.sqrt(h2); if (t < best) { N[0] = qx / rb; N[1] = qy / rb; N[2] = (qz - t) / rb; } } return true;
  };
  M.bar = bar; M.N = N;
  const hexa = (x, y, r0) => { let d = -1e9; for (let i = 0; i < 6; i++) { const a = i * Math.PI / 3, nx = Math.cos(a), ny = Math.sin(a), v = x * nx + y * ny - r0; if (v > d) { d = v; sd.gx = nx; sd.gy = ny; } } return d; };
  /* The nut and the threaded collar that hold the switch in the panel. o.s: size of everything. */
  r.nut = (g, w, h, o, pad) => {
    const cx = w / 2, cy = h / 2, s = o.s, R0 = 12.6 * s, Rb = 9.0 * s, Rh = 6.9 * s, outer = (x, y) => Math.max(hexa(x, y, R0), Math.hypot(x, y) - R0 * 1.10);
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - cx, y = Y - cy; if (outer(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(outer, x, y, 0.75); });
    field(g, cx - R0 * 1.2, cy - R0 * 1.2, R0 * 2.4, R0 * 2.4, (X, Y) => {
      const x = X - cx, y = Y - cy, q = Math.hypot(x, y) || 1, h6 = hexa(x, y, R0); let gx = sd.gx, gy = sd.gy; const d = Math.max(h6, q - R0 * 1.10), a = cover(d); if (!a) return 0;
      if (q - R0 * 1.10 > h6) { gx = x / q; gy = y / q; }
      if (q > Rb) { const e = edge(-d, 1.5 * s, 62), c = 0.42 * sm(R0 * 0.96, R0 * 1.12, q); px.lit(MAT.nickel, gx * e + x / q * c, gy * e + y / q * c, 0.72 + 0.28 * sm(Rb, Rb + 2 * s, q)); }
      else if (q > Rh) { const t = (q - Rh) / (Rb - Rh), k = Math.tan((t - 0.5) * 2.1); px.lit(MAT.nickel, x / q * k, y / q * k, 0.9); }
      else px.set(0.004, 0.005, 0.005);
      return a;
    }, 1);
  };
  /* The handle at one tilt: o.a from -1 (down, off) to 1 (up, on). With its shadow on the panel, which moves with it. */
  r.bat = (g, w, h, o, pad) => {
    const cx = w / 2, cy = h / 2, s = o.s, th = o.a * 0.72, len = 43 * s, z = Math.cos(th) * len, y = -Math.sin(th) * len, near = 1 + z / 330, a = [cx, cy + o.a * 0.8 * s, 0], b = [cx, cy + y * near, z], ra = 4.3 * s, rb = 8.3 * s * near;
    const sx = cx + z * 0.27, sy = cy + y * near + z * 0.40, m = MAT[o.m || 'chrome'], turn = Math.sign(o.a) * sm(0, 0.75, Math.abs(o.a)) * (Math.PI / 2 - Math.abs(th)), ay = -Math.sin(th), az = Math.cos(th);
    const lamp = o.lamp && o.a > 0.4 ? M.hex(GLASS[o.lamp].on) : null, lk = lamp ? sm(0.4, 1, o.a) * { morning: 0.12, day: 0.16, evening: 0.34, night: 0.46 }[M.part] : 0;
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => {
      const d = taper(X, Y, a[0], a[1], b[0], b[1], ra, rb), c = cover(d), t0 = d;
      let sh = 0; if (c < 1) { const e = taper(X, Y, cx + 1, cy + 2, sx, sy, ra, rb * 0.95), t = M.along, bl = 1.2 + 7.5 * s * t; sh = M.L.shadow * 1.25 * (1 - 0.45 * t) * (1 - sm(-bl, bl, e)); }
      if (c <= 0) { px.set(0, 0.004, 0.003); return sh; }
      if (!bar(X, Y, a, b, ra, rb)) { const l = Math.hypot(X - b[0], Y - b[1]) || 1; N[0] = (X - b[0]) / l; N[1] = (Y - b[1]) / l; N[2] = 0.05; }
      const u = taper(X, Y, a[0], a[1], b[0], b[1], ra, rb) > -99 ? M.along : 0, tt = turn * (1 - sm(-0.05, 1.0, N[1] * ay + N[2] * az)), ct = Math.cos(tt), st = Math.sin(tt), ny = N[1] * ct - N[2] * st, n2 = N[2] * ct + N[1] * st, nz = Math.max(0.06, n2);
      px.lit(m, N[0] / nz, ny / nz, 0.40 + 0.60 * sm(0, 0.34, u)); if (lamp) { const v = clamp(-N[0] * 0.75 - ny * 0.75 - 0.1); px.add(lamp, lk * v * v * (0.3 + 0.7 * u)); }
      if (c <= 0) px.set(0, 0.004, 0.003); return c + (1 - c) * sh;
    });
  };

  /* ================ jewel lamp in a chrome ring ================ */
  GLASS = M.GLASS = { orange: { off: '#7a3208', on: '#ff8a1f', hot: '#ffe3a0' }, pink: { off: '#7a1f40', on: '#ff5c93', hot: '#ffe0ea' }, green: { off: '#0c4a30', on: '#2fe08a', hot: '#e2ffe9' }, blue: { off: '#143c74', on: '#4aa2ff', hot: '#e2f2ff' }, red: { off: '#6a1210', on: '#ff3b28', hot: '#ffd9c0' }, amber: { off: '#6b4a12', on: '#ffc24a', hot: '#fff3cf' } };
  r.jewel = (g, w, h, o, pad) => {
    const c = w / 2, ring = c, gl = c * 0.76, q0 = GLASS[o.c], base = M.hex(q0.off), on = M.hex(q0.on), hotc = M.hex(q0.hot), outer = (x, y) => Math.hypot(x, y) - ring, lit = o.on;
    if (!lit) {
      field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (outer(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(outer, x, y, 0.5); });
      field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = Math.min(cover(q - ring), cover(gl - q)); if (!a) return 0; const t = (q - gl) / (ring - gl), s = Math.tan((t - 0.48) * 2.3); px.lit(MAT.chrome, x / q * s, y / q * s, 0.95); return a; });
    }
    field(g, c - gl - 1, c - gl - 1, 2 * gl + 2, 2 * gl + 2, (X, Y) => {
      const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1e-3, a = cover(q - gl); if (!a) return 0;
      const t = q / gl, n = 8, th = Math.atan2(y, x), sec = (Math.floor(th / TAU * n) + 0.5) / n * TAU, face = t > 0.46, dx = Math.cos(sec), dy = Math.sin(sec), k = face ? 0.62 : 0.10 * t / 0.46;
      const f2 = face ? 0 : 1, fx = face ? dx * k : x / gl * 0.4, fy = face ? dy * k : y / gl * 0.4;
      if (!lit) {
        px.lit({ c: q0.off, s: 0.07, soft: 0.05 }, fx, fy, 1); // light that went through comes out on the far side
        const through = clamp((dx * 0.63 + dy * 0.78) * (face ? 1 : 0.2)); px.add(on, 0.16 * through * M.L.flat); px.mul(1 - 0.5 * sm(0.86, 1, t));
      } else {
        const hot = Math.exp(-t * t * 3.2), fac = face ? 0.80 + 0.22 * Math.cos(sec * 3 + 0.8) : 1; px.set(on[0] * fac, on[1] * fac, on[2] * fac); px.mix(hotc, hot); px.mul(1.18 - 0.35 * t * t);
        if (face && Math.abs(th / TAU * n - Math.round(th / TAU * n)) < 0.05) px.mul(0.86);
      }
      return a;
    });
    if (!lit) return;
    const s = g.createRadialGradient(c - gl * 0.3, c - gl * 0.36, 0, c - gl * 0.3, c - gl * 0.36, gl * 0.42); s.addColorStop(0, 'rgba(255,255,255,.75)'); s.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = s; g.beginPath(); g.arc(c, c, gl, 0, TAU); g.fill();
  };
  /* The light a lamp throws on the enamel around it. */
  r.halo = (g, w, h, o) => {
    const c = w / 2, col = GLASS[o.c].on, k = { morning: 0.42, day: 0.46, evening: 0.62, night: 0.70 }[M.part] * (o.k || 1), s = g.createRadialGradient(c, c, 0, c, c, c), a = v => col + Math.round(clamp(v) * 255).toString(16).padStart(2, '0');
    s.addColorStop(0, a(k)); s.addColorStop(0.24, a(k * 0.72)); s.addColorStop(0.5, a(k * 0.26)); s.addColorStop(0.75, a(k * 0.07)); s.addColorStop(1, a(0)); g.fillStyle = s; g.fillRect(0, 0, w, w);
  };

  /* ================ things cut into or screwed onto the enamel ================ */
  /* An opening in the panel: dark inside, its rim in shade above and lit below. */
  r.well = (g, w, h, o, pad) => {
    const rr = o.r ?? 7, cx = w / 2, cy = h / 2, q = 1.3;
    field(g, -2, -2, w + 4, h + 4, (X, Y) => { const d = rbox(X - cx, Y - cy, cx, cy, rr); if (d > q + 1 || d < -0.6) return 0; const t = clamp(d / q), a = px.rim(-sd.gx * 1.5 * (1 - t), -sd.gy * 1.5 * (1 - t), 1.1); return a * cover(d - q) * cover(-d - 0.5); });
    const c = o.c ? M.hex(o.c) : [0.004, 0.006, 0.005], dep = o.depth ?? 7;
    field(g, 0, 0, w, h, (X, Y) => { const x = X - cx, y = Y - cy, d = rbox(x, y, cx, cy, rr), a = cover(d); if (!a) return 0; px.set(c[0], c[1], c[2]); if (o.c) { const e = rbox(x - dep * 0.35, y - dep * 0.5, cx, cy, rr); px.mul(M.L.flat * (1 - 0.62 * sm(-dep, 1, e))); } return a; });
  };
  /* A key: top face with a rounded edge and a shallow dish for the finger, and a front wall of o.wall pixels. */
  const COLORS = M.COLORS = { ivory: '#efe6cf', black: '#262421', green: '#14865a', blue: '#2a66b8', orange: '#e2711a', pink: '#dd4f7d', red: '#c4231a', grey: '#9fb0a8', cream: '#e4dbc4' };
  r.key = (g, w, h, o, pad) => {
    const wall = o.wall ?? 5, hf = h - wall, cx = w / 2, cy = hf / 2, rr = o.r ?? 7, m = { c: COLORS[o.c] || o.c, s: o.c === 'ivory' || o.c === 'cream' ? 0.04 : 0.05, soft: 0.20 }, bw = o.bevel ?? Math.min(5, w * 0.12), dish = o.dish ?? 0.10;
    field(g, 0, wall - 1, w, hf + 1, (X, Y) => { const d = rbox(X - cx, Y - wall - cy, cx, cy, rr), a = cover(d); if (!a) return 0; const t = (Y - hf) / wall; px.lit(m, sd.gx * edge(-d, 3, 60) * 0.7, 1.35, 1); px.mul(0.92 - 0.42 * clamp(t)); return a; });
    field(g, 0, 0, w, hf, (X, Y) => {
      const x = X - cx, y = Y - cy, d = rbox(x, y, cx, cy, rr), a = cover(d); if (!a) return 0;
      const e = edge(-d, bw, 62), k = sm(0, bw * 1.8, -d); px.lit(m, sd.gx * e - x / cx * dish * k, sd.gy * e - y / cy * dish * 0.8 * k, 1);
      if (o.lit) { const f = M.hex(o.lit), v = Math.exp(-(x * x / (cx * cx) + y * y / (cy * cy)) * 0.8); px.add(f, 0.55 * v); } return a;
    });
  };
  /* The shadow a raised key throws on the panel. */
  r.keyshade = (g, w, h, o, pad) => { const cx = w / 2, cy = h / 2, f = (x, y) => rbox(x, y, cx, cy, o.r ?? 7); field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { px.set(0, 0.004, 0.003); return shade(f, X - cx, Y - cy, o.lift ?? 0.9); }); };
  /* A flat plate: black laminate with a white core, bevelled edge, two small screws if there is room. */
  r.plate = (g, w, h, o, pad) => {
    const cx = w / 2, cy = h / 2, rr = o.r ?? 3, m = { c: COLORS[o.c || 'black'], s: 0.035, soft: 0.34 }, f = (x, y) => rbox(x, y, cx, cy, rr);
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - cx, y = Y - cy; if (f(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.32, 0.9); });
    field(g, 0, 0, w, h, (X, Y) => { const x = X - cx, y = Y - cy, d = f(x, y), a = cover(d); if (!a) return 0; const e = edge(-d, 1.6, 52); px.lit(m, sd.gx * e, sd.gy * e, 1); return a; });
    if (o.screws) for (const X of o.screws) { g.save(); g.translate(X, cy); r.screwAt(g, o.sr || 2.7, (X * 37) % 3); g.restore(); }
  };
  r.screwAt = (g, R, turn) => {
    const ca = Math.cos(turn), sa = Math.sin(turn);
    field2(g, R, (x, y) => { const q = Math.hypot(x, y) || 1e-3, a = cover(q - R); if (!a) return 0; const t = q / R, e = 0.30 * t + 1.5 * sm(0.7, 1.02, t), v = Math.abs(x * ca + y * sa), slot = 1 - sm(R * 0.13, R * 0.13 + 0.45, v); px.lit(MAT.nickel, x / q * e, y / q * e, 0.95); px.mul(1 - 0.82 * slot); return a; });
  };
  const t2 = document.createElement('canvas');
  const field2 = (g, R, fn) => { // a small round part drawn around the origin of a moved canvas
    M.unbanded(() => { const s = M.dpr, n = Math.ceil((R + 2) * 2 * s); t2.width = t2.height = n; const c = t2.getContext('2d'); c.scale(s, s); field(c, 0, 0, n / s, n / s, (X, Y) => fn(X - n / s / 2, Y - n / s / 2), 1); g.drawImage(t2, -n / s / 2, -n / s / 2, n / s, n / s); });
  };
  r.screw = (g, w, h, o, pad) => {
    const c = w / 2, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -1.5) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.28, 0.9); });
    g.save(); g.translate(c, c); r.screwAt(g, c, o.t || 0); g.restore();
  };
  /* A window lit from behind in a thin dark frame. o.c: glass colour, by day pale, at night glowing. */
  r.window = (g, w, h, o, pad) => {
    const f = o.f ?? 3, cx = w / 2, cy = h / 2, rr = o.r ?? 5; r.frame(g, w, h, { f, r: rr, back: 0 }, pad);
    const ground = M.hex(o.c || '#f4ead0'), glow = M.hex(o.g || '#ffcf83'), hot = M.hex('#fff2cc'), n = M.L.glow;
    field(g, f - 1, f - 1, w - 2 * f + 2, h - 2 * f + 2, (X, Y) => {
      const x = X - cx, y = Y - cy, d = rbox(x, y, cx - f, cy - f, Math.max(2, rr - f * 0.6)), a = cover(d - 0.5); if (!a) return 0;
      const v = Math.exp(-(x * x / (cx * cx) * 1.5 + y * y / (cy * cy) * 0.9)); px.lit({ c: o.c || '#f4ead0', s: 0.03, soft: 0.4 }, 0, 0, 1); px.mul(1 - 0.32 * (1 - sm(0, 5, -rbox(x + 0.8, y - 2 + 4.2, cx - f, cy - f, 3))));
      if (n) { px.mul(1 - n * 0.6); px.add(glow, n * (0.30 + 0.62 * v)); px.add(hot, n * 0.42 * v * v); } return a;
    });
  };
  /* A row of slats that closes over figures. */
  r.shutter = (g, w, h, o) => {
    const n = Math.max(3, Math.round(h / 9)), p = h / n, m = { c: '#8b968f', s: 0.5, soft: 0.34, metal: 1 };
    field(g, 0, 0, w, h, (X, Y) => { const t = (Y % p) / p, d = rbox(X - w / 2, Y - h / 2, w / 2, h / 2, o.r ?? 3), a = cover(d); if (!a) return 0; px.lit(m, 0, -0.55 + 1.35 * t, 1); px.mul(t > 0.9 ? 0.35 : t < 0.1 ? 1.15 : 1); return a; });
  };

  /* ================ skip lever: a chrome arm with a ball, coming out of a slot ================ */
  r.slot = (g, w, h, o, pad) => {
    r.plate(g, w, h, { r: o.r ?? 8 }, pad); const cx = w / 2, sw = o.sw ?? 9, sh = o.sh, y0 = o.y ?? h / 2;
    field(g, cx - sw, y0 - sh / 2 - 4, sw * 2, sh + 8, (X, Y) => { const d = rbox(X - cx, Y - y0, sw / 2, sh / 2, sw / 2); if (d > 2.4) return 0; if (d > 0) { const t = d / 1.8, s = Math.tan((0.5 - t) * 2.0); px.lit(MAT.nickel, -sd.gx * s, -sd.gy * s, 1); return cover(d - 1.8); } px.set(0.002, 0.002, 0.002); return 1; }, 1);
  };
  r.lever = (g, w, h, o, pad) => {
    const cx = w / 2, cy = o.y, s = o.s ?? 1, th = o.a * 0.66, len = 47 * s, z = Math.cos(th) * len, near = 1 + z / 380, y = -Math.sin(th) * len * near, R1 = 12.5 * s * near, a = [cx, cy + o.a * 3 * s, 0], b = [cx, cy + y, z], ra = 3.1 * s, rb = 3.4 * s * near, m = { c: COLORS[o.c || 'orange'], s: 0.06, soft: 0.08 };
    const sx = cx + z * 0.26, sy = cy + y + z * 0.36, turn = Math.sign(o.a) * sm(0, 0.75, Math.abs(o.a)) * (Math.PI / 2 - Math.abs(th)), ct = Math.cos(turn), st = Math.sin(turn);
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => {
      const bx = X - b[0], by = Y - b[1], q = Math.hypot(bx, by), db = q - R1, dt = taper(X, Y, a[0], a[1], b[0], b[1], ra, rb), along = M.along, c = cover(Math.min(db, dt)); let sh = 0;
      if (c < 1) { const e = Math.min(taper(X, Y, cx + 1, cy + 2, sx, sy, ra, rb), Math.hypot(X - sx, Y - sy) - R1 * 0.96), bl = 6.5 * s; sh = M.L.shadow * 0.95 * (1 - sm(-bl, bl, e)); }
      if (c <= 0) { px.set(0, 0.004, 0.003); return sh; }
      if (db < 0.6) { const t = Math.min(0.995, q / R1), nz = Math.sqrt(1 - t * t), k = 1 / Math.max(0.05, nz); px.lit(m, bx / R1 * k, by / R1 * k, 1); if (M.L.glow === 1) px.add(M.hex('#ff8a1f'), 0.035); }
      else { if (!bar(X, Y, a, b, ra, rb)) { N[0] = 0; N[1] = 0; N[2] = 1; } const ny = N[1] * ct - N[2] * st, nz = Math.max(0.08, N[2] * ct + N[1] * st); px.lit(MAT.chrome, N[0] / nz, ny / nz, 0.45 + 0.55 * along); px.mul(1 - 0.5 * sm(0.55, 1, along)); }
      return c + (1 - c) * sh;
    });
  };

  /* ================ the month's meter ================ */
  /** Angles of the fan: the needle turns about (cx, cy) with length len; part 0 to 1 over the scale. */
M.fan = (w, h, o = {}) => { const f = o.f ?? 6, skirt = o.skirt ?? Math.round(h * 0.13), span = o.span ?? 0.80, top = f + (o.head ?? 23), len = o.len ?? Math.min((w / 2 - (o.side ?? 25)) / Math.sin(span), h * 1.4), cy = top + len; return { cx: w / 2, cy, len, span, f, skirt, at: p => (-span + 2 * span * p) }; };
  r.meter = (g, w, h, o, pad) => {
    const F = M.fan(w, h, o), { cx, cy, len, f, skirt } = F, rr = o.r ?? 9, wx = cx, x0 = f, x1 = w - f, y0 = f, y1 = h - skirt, ink = M.FACE.ink;
    r.frame(g, w, h, { f: 3, r: rr, back: '#121110' }, pad);
    const m = { ...MAT.bakelite, soft: 0.22 }, hole = (x, y) => rbox(x - (x0 + x1) / 2, y - (y0 + y1) / 2, (x1 - x0) / 2, (y1 - y0) / 2, 4);
    field(g, 2, 2, w - 4, h - 4, (X, Y) => { const d = hole(X, Y); if (d < -1) return 0; const e = edge(d, 2.2, 58), a = cover(rbox(X - w / 2, Y - h / 2, w / 2 - 2.4, h / 2 - 2.4, rr - 2)); px.lit(m, -sd.gx * e, -sd.gy * e + (Y > y1 ? 0.10 : 0), 1); return Math.min(a, cover(-d)); });
    field(g, x0 - 1, y0 - 1, x1 - x0 + 2, y1 - y0 + 2, (X, Y) => { const d = hole(X, Y), a = cover(d - 0.5); if (!a) return 0; const q = Math.hypot(X - cx, (Y - y1 + 6) * 1.25) / (w * 0.60); M.face(-d, 1.08 - q, 0, 0); const sh = 1 - sm(-1, 7, -hole(X + 1.6, Y + 3)); px.mul(1 - 0.36 * sh * (M.L.glow === 1 ? 0.5 : 1)); return a; });
    /* the scale */
    g.save(); g.beginPath(); g.roundRect(x0, y0, x1 - x0, y1 - y0, 4); g.clip(); g.translate(cx, cy);
    const max = o.max, lim = o.limit, A = v => F.at(v / max) - Math.PI / 2, R1 = len; g.lineCap = 'butt';
    if (lim && lim < max) { g.strokeStyle = M.L.glow === 1 ? '#b3180f' : '#c4231a'; g.lineWidth = 6; g.beginPath(); g.arc(0, 0, R1 + 3, A(lim), A(max)); g.stroke(); }
    g.strokeStyle = ink; g.lineWidth = 1.2; g.beginPath(); g.arc(0, 0, R1, A(0), A(max)); g.stroke();
    for (let v = 0; v <= max + 1e-6; v += o.minor) { const M5 = Math.abs(v / o.major - Math.round(v / o.major)) < 1e-6; g.save(); g.rotate(A(v) + Math.PI / 2); g.lineWidth = M5 ? 2 : 1; g.beginPath(); g.moveTo(0, -R1 + 0.5); g.lineTo(0, -R1 - (M5 ? 8 : 5)); g.stroke(); g.restore(); }
    const words = o.words || []; if (words.length) { const ww = `600 14px "Barlow Condensed", "Arial Narrow", sans-serif`, yy = y1 - cy - 12; g.globalAlpha = 0.86; mid(g, words[0], -(w / 2 - f) * 0.66, yy, ww, ink); mid(g, words[1], (w / 2 - f) * 0.66, yy, ww, ink); g.globalAlpha = 1; }
    const fs = o.fs ?? 14; if (o.labels !== 0) for (let v = 0; v <= max + 1e-6; v += o.major) { const a = A(v), R2 = R1 + 9 + fs * 0.5; mid(g, o.unit ? String(Math.round(v / o.unit * 10) / 10) : String(v), Math.cos(a) * R2, Math.sin(a) * R2, `700 ${fs}px "Barlow Condensed", "Arial Narrow", sans-serif`, lim && v > lim ? '#b3180f' : ink); }
    g.restore();
  };
  /* The glass in front of a face: one long soft reflection that never moves. */
  r.glass = (g, w, h, o) => {
    const n = M.L.glow === 1, a = { morning: 0.34, day: 0.28, evening: 0.20, night: 0.05 }[M.part]; g.save(); g.beginPath(); if (o.round) g.arc(w / 2, h / 2, w / 2, 0, TAU); else g.roundRect(0, 0, w, h, o.r ?? 4); g.clip();
    const q = g.createLinearGradient(0, 0, w * 0.42, h * 0.9); q.addColorStop(0, `rgba(255,255,255,${a})`); q.addColorStop(0.55, `rgba(255,255,255,${a * 0.22})`); q.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = q; g.beginPath(); g.moveTo(0, 0); g.lineTo(w * 0.52, 0); g.lineTo(w * 0.24, h); g.lineTo(0, h); g.closePath(); g.fill(); g.restore();
  };
  /* A needle standing up, with its counterweight; the shadow is a second one below it. */
  r.needle = (g, w, h, o) => {
    const c = w / 2, len = o.len, y1 = 2, base = y1 + len, col = o.shade ? `rgba(20,14,4,${M.L.shadow * 0.9})` : (M.L.glow === 1 ? '#120d08' : '#191817'); g.fillStyle = col;
    g.beginPath(); g.moveTo(c - 1.7, base); g.lineTo(c - 0.75, y1 + (o.tip ? 11 : 0)); g.lineTo(c + 0.75, y1 + (o.tip ? 11 : 0)); g.lineTo(c + 1.7, base); g.closePath(); g.fill();
    if (o.tip) { g.fillStyle = o.shade ? col : o.tip; g.beginPath(); g.moveTo(c, y1 - 1); g.lineTo(c + 3.4, y1 + 12); g.lineTo(c - 3.4, y1 + 12); g.closePath(); g.fill(); }
  };
  /* Shading that makes a strip of figures look like a drum. */
  r.curve = (g, w, h, o) => {
    const q = g.createLinearGradient(0, 0, 0, h), n = M.L.glow === 1, k = n ? 0.75 : 0.62; q.addColorStop(0, `rgba(20,14,6,${k})`); q.addColorStop(0.16, `rgba(20,14,6,${k * 0.34})`); q.addColorStop(0.34, 'rgba(20,14,6,0)'); q.addColorStop(0.38, `rgba(255,255,255,${n ? 0.05 : 0.30})`); q.addColorStop(0.50, 'rgba(255,255,255,0)'); q.addColorStop(0.68, 'rgba(20,14,6,0)'); q.addColorStop(0.88, `rgba(20,14,6,${k * 0.42})`); q.addColorStop(1, `rgba(20,14,6,${k * 1.1})`); g.fillStyle = q; g.fillRect(0, 0, w, h);
  };
  /* Ten figures under each other (and the first again), black on ivory. */
  r.strip = (g, w, h, o) => {
    const n = o.set.length, p = h / (n + 1); const c = M.master('ivoryflat', w, p, {}); for (let i = 0; i <= n; i++) { g.drawImage(c, 0, i * p, w, p); const ch = o.set[i % n]; if (ch.trim()) mid(g, ch, w / 2, i * p + p / 2, `700 ${o.fs}px "Barlow Condensed", "Arial Narrow", sans-serif`, o.ink || M.FACE.ink); }
  };
  r.ivoryflat = (g, w, h) => field(g, 0, 0, w, h, (x, y) => { M.face(20, 0.62, 0, 0); return 1; });

  /* The slot that paper comes out of: a rounded nickel lip with a dark slit along its upper edge. */
  r.paperslot = (g, w, h, o, pad) => {
    const cx = w / 2, cy = h / 2, f = (x, y) => rbox(x, y, cx, cy, h / 2); field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - cx, y = Y - cy; if (f(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.4); });
    field(g, 0, 0, w, h, (X, Y) => { const x = X - cx, y = Y - cy, d = f(x, y), a = cover(d); if (!a) return 0; const e = edge(-d, h * 0.42, 60); px.lit(MAT.bakelite, sd.gx * e, sd.gy * e, 1); const s = rbox(x, y + h * 0.16, cx - 10, 1.5, 1.4); px.mul(1 - 0.94 * cover(s)); return a; }, 1);
  };

  /* A punched card: a hole with light behind it for every full day. o.marks: f full, p part, m missed, t today. */
  r.card = (g, w, h, o, pad) => {
    const cut = 16, n = M.L.glow === 1, paper = { c: '#eadfbe', s: 0.02, soft: 0.6 }, f = (x, y) => { const d = rbox(x - w / 2, y - h / 2, w / 2, h / 2, 5), k = (cut - x - y) / 1.414; if (k > d) { sd.gx = sd.gy = -0.707; return k; } return d; };
    const cw = (w - 26) / 7, rh = (h - 34) / 4, hw = 5, hh = 9.5, holes = []; for (let i = 0; i < 28; i++) holes.push([13 + cw * (i % 7) + cw * 0.70, 28 + rh * Math.floor(i / 7) + rh / 2, o.marks[i]]);
    field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { if (f(X, Y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, X, Y, 0.3); });
    field(g, 0, 0, w, h, (X, Y) => { const d = f(X, Y), a = cover(d); if (!a) return 0; const e = edge(-d, 1.2, 40); px.lit(paper, sd.gx * e, sd.gy * e, 1); if (n) px.mul(1.7); return a; });
    const ink = n ? '#1d1608' : '#4a3d24'; for (let c = 0; c < 7; c++) mid(g, o.days[c], 13 + cw * c + cw * 0.5, 16, `700 14px "Courier Prime", monospace`, ink); g.fillStyle = ink; g.globalAlpha = 0.35; g.fillRect(12, 26, w - 24, 1); g.globalAlpha = 1;
    holes.forEach(([x, y, m], i) => {
      mid(g, String(o.nums[i]), x - cw * 0.40, y, `400 14px "Courier Prime", monospace`, ink); const col = M.hex('#ff7aa6'), hotc = M.hex('#ffe3ec');
      if (m === 'f') field(g, x - hw - 2, y - hh - 2, 2 * hw + 4, 2 * hh + 4, (X, Y) => { const d = rbox(X - x, Y - y, hw, hh, 1.5), a = cover(d - 0.4); if (!a) return 0; if (d > -0.9) { px.lit(paper, 0, 0, 1); px.mul(sd.gy + sd.gx < 0 ? 0.42 : 1.15); return a; } const k = 1 - 0.55 * (1 - sm(0, 6, -rbox(X - x - 1, Y - y - 2.5, hw, hh, 1.5))), b = n ? 1 : 0.86; px.set(col[0] * k * b, col[1] * k * b, col[2] * k * b); px.mix(hotc, 0.45 * k); return a; }, 1);
      else { g.strokeStyle = ink; g.globalAlpha = m === 't' ? 0.95 : 0.5; g.lineWidth = m === 't' ? 1.6 : 1; if (m !== 't') g.setLineDash([2, 2]); g.strokeRect(x - hw + 0.5, y - hh + 0.5, 2 * hw - 1, 2 * hh - 1); g.setLineDash([]); if (m === 'p') { g.fillStyle = ink; g.globalAlpha = 0.28; g.fillRect(x - hw + 0.5, y, 2 * hw - 1, hh - 0.5); } g.globalAlpha = 1; }
    });
  };
  /* A sight glass between two nickel caps. */
  r.tubeback = (g, w, h, o, pad) => {
    const cx = w / 2, cy = h / 2, f = (x, y) => rbox(x, y, cx - 4, cy, 6); field(g, -pad, -pad, w + 2 * pad, h + 2 * pad, (X, Y) => { const x = X - cx, y = Y - cy; if (f(x, y) < -3) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.7); });
    const back = { c: '#dfe6de', s: 0.03, soft: 0.5 }; field(g, 6, 8, w - 12, h - 16, (X, Y) => { px.lit(back, 0, 0, 1); const u = (X - cx) / (cx - 7); px.mul(1 - 0.42 * u * u); if (M.L.glow === 1) px.add(M.hex('#ffcf83'), 0.10); return 1; });
  };
  r.tube = (g, w, h, o) => {
    const cx = w / 2, x0 = 7, x1 = w - 7, y0 = 13, y1 = h - 13, n = M.L.glow === 1; const q = g.createLinearGradient(x0, 0, x1, 0), k = n ? 0.25 : 1; q.addColorStop(0, 'rgba(10,20,16,.55)'); q.addColorStop(0.10, 'rgba(10,20,16,.12)'); q.addColorStop(0.20, `rgba(255,255,255,${0.75 * k})`); q.addColorStop(0.30, `rgba(255,255,255,${0.12 * k})`); q.addColorStop(0.62, 'rgba(255,255,255,0)'); q.addColorStop(0.86, `rgba(255,255,255,${0.26 * k})`); q.addColorStop(1, 'rgba(10,20,16,.5)'); g.fillStyle = q; g.fillRect(x0, y0 - 3, x1 - x0, y1 - y0 + 6);
    const yr = y1 - (y1 - y0) * o.red; g.fillStyle = '#c4231a'; g.fillRect(x0 - 3, yr - 1.1, x1 - x0 + 6, 2.2);
    for (const Y0 of [0, h - 14]) field(g, 0, Y0, w, 14, (X, Y) => { const x = X - cx, y = Y - Y0 - 7, d = rbox(x, y, cx - 2, 7, 3), a = cover(d); if (!a) return 0; const u = x / (cx - 2), e = edge(-d, 2.5, 60); px.lit(MAT.nickel, u * 1.15 + sd.gx * e * 0.3, sd.gy * e, 1); return a; }, 1);
  };

  /* ================ the day wheel ================ */
  /* What stays still: shadow and the rim, a ring of nickel. */
  r.wheelrim = (g, w, h, o, pad) => {
    const c = w / 2, Ri = c - 7, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -3) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 1); });
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y), a = Math.min(cover(q - c), cover(Ri - q)); if (!a) return 0; const t = (q - Ri) / (c - Ri), s = Math.tan((t - 0.45) * 2.2), k = Math.atan2(y, x) * 72, v = Math.cos(k) * 0.35 * sm(0.55, 0.75, t); px.lit(MAT.nickel, x / q * s - y / q * v, y / q * s + x / q * v, 0.92); return a; });
  };
  /* What turns: the face with its 24 hours, midnight on top; ivory by day, dark from six to six; a hole for every quarter of an hour. */
  r.wheel = (g, w, h, o) => {
    const c = w / 2, R = c, n = M.L.glow === 1, dark = { c: '#26332f', s: 0.03, soft: 0.5 };
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y), a = cover(q - R); if (!a) return 0; const v = clamp(y * M.dpr + 0.5); if (v < 1) { px.lit(dark, 0, 0, 1); if (n) px.add(M.hex('#2f6f5c'), 0.10); const r0 = px.R, g0 = px.G, b0 = px.B; if (v > 0) { M.face(20, 0.75 - q / R * 0.5, 0, 0); px.mix([r0, g0, b0], 1 - v); } } else M.face(20, 0.85 - q / R * 0.45, 0, 0); return a; });
    g.save(); g.translate(c, c); const ink = M.FACE.ink, lite = M.printed(), hole = R * 0.90;
    for (let i = 0; i < 96; i++) { const a = i / 96 * TAU, day = i > 24 && i < 72; g.save(); g.rotate(a); g.fillStyle = '#050706'; g.beginPath(); g.arc(0, -hole, 1.7, 0, TAU); g.fill(); g.fillStyle = day ? 'rgba(255,255,255,.75)' : 'rgba(255,255,255,.16)'; g.beginPath(); g.arc(0.5, -hole + 0.9, 1.7, 0.2, 2.6); g.lineTo(0, -hole); g.fill(); g.fillStyle = '#050706'; g.beginPath(); g.arc(0, -hole, 1.45, 0, TAU); g.fill(); if (i % 4 === 0) { g.fillStyle = day || i === 24 || i === 72 ? (i === 24 || i === 72 ? '#8b8471' : ink) : lite; g.fillRect(-0.8, -hole + 6, 1.6, i % 12 ? 6 : 10); } g.restore(); }
    for (let k = 0; k < 24; k++) { const a = k / 24 * TAU; g.save(); g.rotate(a); mid(g, String(k % 12 || 12), 0, -R * 0.70, `700 ${o.fs}px "Barlow Condensed", "Arial Narrow", sans-serif`, k > 6 && k < 18 ? ink : k === 6 || k === 18 ? '#8b8471' : lite); g.restore(); }
    for (const [t, y, col] of [['AM', -1, lite], ['PM', -1, lite]]) { g.save(); g.rotate(t === 'AM' ? Math.PI / 4 : -Math.PI / 4); mid(g, t, 0, -R * 0.44, `600 14px "Barlow Condensed", "Arial Narrow", sans-serif`, col); g.restore(); }
    for (const t of ['AM', 'PM']) { g.save(); g.rotate(t === 'AM' ? Math.PI * 0.75 : -Math.PI * 0.75); mid(g, t, 0, -R * 0.44, `600 14px "Barlow Condensed", "Arial Narrow", sans-serif`, ink); g.restore(); } g.restore();
  };
  r.hub = (g, w, h, o, pad) => {
    const c = w / 2, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, 0.9); });
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - c); if (!a) return 0; const t = q / c, s = 0.5 * t ** 1.3 + 2.2 * sm(0.80, 1.03, t) ** 1.6; px.lit(MAT.bakelite, x / q * s, y / q * s, 1); return a; }); g.save(); g.translate(c, c); r.screwAt(g, c * 0.36, 0.7); g.restore();
  };
  /* A peg seen from the front: a round head with a dimple. */
  r.peg = (g, w, h, o, pad) => {
    const c = w / 2, m = { c: COLORS[o.c || 'orange'], s: 0.06, soft: 0.10 }, f = (x, y) => Math.hypot(x, y) - c; field(g, -pad, -pad, w + 2 * pad, w + 2 * pad, (X, Y) => { const x = X - c, y = Y - c; if (f(x, y) < -2) return 0; px.set(0, 0.004, 0.003); return shade(f, x, y, o.lift ?? 0.6); });
    field(g, 0, 0, w, w, (X, Y) => { const x = X - c, y = Y - c, q = Math.hypot(x, y) || 1, a = cover(q - c); if (!a) return 0; const t = q / c, s = t < 0.42 ? -0.75 * (t / 0.42) : 0.25 + 2.0 * sm(0.58, 1.03, t) ** 1.5; px.lit(m, x / q * s, y / q * s, 1); if (M.L.glow === 1) px.add(M.hex('#ff8a1f'), 0.20); return a; }, 1);
  };
  /* The fixed pointer at the wheel: a small black arrow with a white line. Points down. */
  r.arrow = (g, w, h, o, pad) => {
    g.save(); g.shadowColor = `rgba(0,10,6,${M.L.shadow * 1.4})`; g.shadowBlur = 3 * M.dpr; g.shadowOffsetX = 1.2 * M.dpr; g.shadowOffsetY = 1.8 * M.dpr; g.fillStyle = '#1b1a18'; g.beginPath(); g.moveTo(1, 0); g.lineTo(w - 1, 0); g.lineTo(w - 1, h * 0.42); g.lineTo(w / 2, h); g.lineTo(1, h * 0.42); g.closePath(); g.fill(); g.restore(); g.fillStyle = M.printed(); g.fillRect(w / 2 - 1.1, 2.5, 2.2, h * 0.66);
  };
  /* A thumbwheel seen from its edge: ridges that bunch up towards both ends. o.step 0 to 1 between two ridges. */
  r.thumb = (g, w, h, o) => {
    const R0 = h / 2 * 1.04, n = 26, m = { c: '#5a554c', soft: 0.2, s: 0.09 }; field(g, 0, 0, w, h, (X, Y) => {
      const v = (Y - h / 2) / R0, th = Math.asin(clamp(v, -0.999, 0.999)), u = th / Math.PI * n - o.step, f = u - Math.floor(u) - 0.5, rib = clamp((0.36 - Math.abs(f)) / 0.06), e = Math.abs(X - w / 2) - (w / 2 - 3), side = e > 0 ? e / 3 : 0; px.lit(m, Math.sign(X - w / 2) * side * 1.6, Math.tan(th) * 0.8 + Math.tan(clamp(f / 0.36, -1, 1) * 1.0) * 0.9, 0.4 + 0.6 * rib); px.mul((0.25 + 0.75 * rib) * (0.35 + 0.65 * Math.cos(th))); if (M.L.glow === 1) px.add([1, 0.62, 0.28], 0.055 * rib * Math.cos(th)); return 1; });
  };
})();
