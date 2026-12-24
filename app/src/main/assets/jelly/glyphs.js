/* Jelly: the figures. Each one is a skeleton of exactly 28 points, drawn as the axis of a round tube of gel.
   Two masters, narrow (big numbers) and wide (small ones), share the same point order, so any width between them is a straight mix.
   Units: 1 is the height of a figure from outer edge to outer edge, y runs down, x starts at the left outer edge. */
(() => {
  'use strict';
  const J = window.Jelly = window.Jelly || {};
  const N = J.N = 28, SQ = Math.sqrt(2 * Math.PI);
  /** r is the tube's radius, w the width between the axes of a round figure, soft is r divided by the spread of one point. */
  const MASTERS = [{ w: 0.292, r: 0.1 }, { w: 0.425, r: 0.135 }];
  J.SOFT = 2.05;

  /* ---- a path of lines, curves and rounded arcs, flattened finely ---- */
  class Path {
    constructor() { this.strokes = []; }
    M(x, y) { this.p = [[x, y]]; this.s = { pts: this.p, closed: false, thin: null }; this.strokes.push(this.s); return this; }
    /** One end of this stroke is buried in the gel of another: 0 its start, 1 its finish. */
    buried(i) { this.s.buried = i; return this; }
    /** Makes this stroke thinner where fn(x, y) says so: it returns a factor for the radius. */
    thin(fn) { this.s.thin = fn; return this; }
    L(x, y) { const [a, b] = this.p.slice(-1)[0]; for (let i = 1; i <= 12; i++) this.p.push([a + (x - a) * i / 12, b + (y - b) * i / 12]); return this; }
    C(x1, y1, x2, y2, x, y) { const [a, b] = this.p.slice(-1)[0]; for (let i = 1; i <= 24; i++) { const t = i / 24, u = 1 - t, k0 = u * u * u, k1 = 3 * u * u * t, k2 = 3 * u * t * t, k3 = t * t * t; this.p.push([k0 * a + k1 * x1 + k2 * x2 + k3 * x, k0 * b + k1 * y1 + k2 * y2 + k3 * y]); } return this; }
    /** Part of a squared-off ellipse from angle a to b in degrees (0 right, 90 down). n = 2 is a plain ellipse, more is squarer. */
    A(cx, cy, rx, ry, a, b, n = 2.3) { const at = d => { const t = d * Math.PI / 180, c = Math.cos(t), s = Math.sin(t); return [cx + rx * Math.sign(c) * Math.abs(c) ** (2 / n), cy + ry * Math.sign(s) * Math.abs(s) ** (2 / n)]; }; if (!this.p) this.M(...at(a)); for (let i = 1; i <= 40; i++) this.p.push(at(a + (b - a) * i / 40)); return this; }
    Z() { this.s.closed = true; return this; }
  }
  const start = (cx, cy, rx, ry, a, n = 2.3) => { const t = a * Math.PI / 180, c = Math.cos(t), s = Math.sin(t); return [cx + rx * Math.sign(c) * Math.abs(c) ** (2 / n), cy + ry * Math.sign(s) * Math.abs(s) ** (2 / n)]; };

  /* ---- the ten figures and the signs. w, r as above; L, R, T, B are the axis lines of the box ---- */
  const DRAW = {
    0: ({ P, L, R, T, B, w }) => { const c = (L + R) / 2; P.M(...start(c, 0.5, w / 2, (B - T) / 2, -50, 2.5)).A(c, 0.5, w / 2, (B - T) / 2, -50, -410, 2.5).Z(); },
    1: ({ P, L, T, B, w }) => { const x = L + w * 0.56; P.M(L - w * 0.04, T + 0.15).C(L + w * 0.16, T + 0.12, x - w * 0.16, T + 0.05, x, T + 0.005).L(x, B); return x; },
    2: ({ P, L, R, T, B, w }) => { const c = (L + R) / 2, ry = 0.235; P.M(...start(c, T + ry, w / 2, ry, -172)).A(c, T + ry, w / 2, ry, -172, 8).C(R - w * 0.02, T + 0.4, L + w * 0.06, B - 0.24, L + w * 0.02, B - 0.012).L(R + w * 0.03, B); },
    3: ({ P, L, R, T, B, w }) => { const c = L + w * 0.46, m = 0.474, t = (m - T) / 2, b = (B - m) / 2; P.M(...start(c, T + t, w * 0.47, t, -162)).A(c, T + t, w * 0.5, t, -162, 74).L(L + w * 0.4, m).thin((x, y) => y > m - 0.05 && x < c + w * 0.3 ? 0.84 : 1); P.M(L + w * 0.66, m + 0.012).A(c, m + b, w * 0.55, b, -68, 162).thin((x, y) => y < m + 0.05 ? 0.9 : 1); },
    4: ({ P, L, R, T, B, w }) => { const y = 0.655, x = R - w * 0.02; P.M(L + w * 0.16, T).C(L + w * 0.1, T + 0.2, L + w * 0.02, y - 0.26, L - w * 0.02, y - 0.1).C(L - w * 0.05, y + 0.004, L + w * 0.08, y, L + w * 0.26, y).L(R + w * 0.5, y).thin((a, b) => b > y - 0.05 ? (a > x ? 0.94 : 0.88) : 0.97); P.M(x, 0.33).L(x, B); return 'wide'; },
    5: ({ P, L, R, T, B, w }) => { const c = L + w * 0.46, m = 0.4, b = (B - m) / 2; P.M(R - w * 0.02, T).L(L + w * 0.2, T).C(L + w * 0.08, T, L + w * 0.06, T + 0.02, L + w * 0.05, T + 0.08).L(L + w * 0.02, 0.45).C(L + w * 0.14, m + 0.025, L + w * 0.3, m, c, m).A(c, m + b, w * 0.55, b, -90, 158).thin((x, y) => x < L + w * 0.2 && y > 0.4 && y < 0.5 ? 0.9 : 1); },
    6: ({ P, L, R, T, B, w }) => { const c = (L + R) / 2, m = 0.405, b = (B - m) / 2; P.M(R - w * 0.06, T + 0.06).C(R - w * 0.2, T - 0.012, c + w * 0.14, T - 0.014, c - w * 0.06, T + 0.035).C(L + w * 0.08, T + 0.14, L, T + 0.28, L, m + b).A(c, m + b, w / 2, b, 180, -150, 2.35).buried(1).thin((x, y) => y > T + 0.1 && y < m + 0.12 && x < c ? 0.95 : 1); },
    7: ({ P, L, R, T, B, w }) => { P.M(L - w * 0.02, T).L(R - w * 0.1, T).C(R + w * 0.03, T, R + w * 0.05, T + 0.05, R - w * 0.02, T + 0.13).C(R - w * 0.2, 0.42, L + w * 0.36, 0.62, L + w * 0.32, B); },
    8: ({ P, L, R, T, B, w }) => { const c = (L + R) / 2, m = 0.474, t = (m - T) / 2, b = (B - m) / 2, waist = (x, y) => Math.abs(y - m) < 0.05 && Math.abs(x - c) < w * 0.34 ? 0.72 : 0.97; P.M(...start(c, T + t, w * 0.485, t, -50)).A(c, T + t, w * 0.485, t, -50, -410).Z().thin(waist); P.M(...start(c, m + b, w * 0.53, b, -50)).A(c, m + b, w * 0.53, b, -50, -410).Z().thin(waist); },
    9: ({ P, L, R, T, B, w }) => { const c = (L + R) / 2, m = 0.595, t = (m - T) / 2; P.M(L + w * 0.06, B - 0.06).C(L + w * 0.2, B + 0.012, c - w * 0.14, B + 0.014, c + w * 0.06, B - 0.035).C(R - w * 0.08, B - 0.14, R, B - 0.28, R, m - t).A(c, m - t, w / 2, t, 0, -330, 2.35).buried(1).thin((x, y) => y < B - 0.1 && y > m - 0.12 && x > c ? 0.95 : 1); }
  };

  /* ---- turning a path into 28 weighted points ---- */
  function sample(strokes, r, as) {
    const s = r / J.SOFT, out = [], lens = strokes.map(k => { const p = k.closed ? [...k.pts, k.pts[0]] : k.pts, l = [0]; for (let i = 1; i < p.length; i++) l.push(l[i - 1] + Math.hypot(p[i][0] - p[i - 1][0], p[i][1] - p[i - 1][1])); k.p = p; k.l = l; return l.slice(-1)[0]; });
    // points per stroke by its length; an open stroke has one more point than gaps
    const open = strokes.filter(k => !k.closed).length, total = lens.reduce((a, b) => a + b, 0), gap = total / (N - open), count = strokes.map((k, i) => Math.max(2, Math.round(lens[i] / gap) + (k.closed ? 0 : 1)));
    if (as) as.forEach((n, i) => { count[i] = n; }); // both masters deal their points out alike, or a width between them would be a mess
    while (count.reduce((a, b) => a + b, 0) > N) count[count.indexOf(Math.max(...count))]--;
    while (count.reduce((a, b) => a + b, 0) < N) count[lens.indexOf(Math.max(...lens))]++;
    if (!as && count.length === 2 && count[0] % 2) { count[0]++; count[1]--; } // shadows are worked out from pairs of points
    strokes.forEach((k, i) => {
      const n = count[i], h = lens[i] / (k.closed ? n : n - 1);
      for (let j = 0, q = 0; j < n; j++) {
        const at = Math.min(lens[i], j * h); while (q < k.l.length - 2 && k.l[q + 1] < at) q++;
        const t = (at - k.l[q]) / ((k.l[q + 1] - k.l[q]) || 1), a = k.p[q], b = k.p[q + 1];
        // the ends of an open stroke carry more, so they come out round instead of pointed
        const end = k.closed ? 1 : j === (k.buried === 1 ? n - 1 : k.buried === 0 ? 0 : -1) ? 0.6 : j === 0 || j === n - 1 ? 1.42 : 1, x = a[0] + (b[0] - a[0]) * t, y = a[1] + (b[1] - a[1]) * t;
        // level strokes a little thinner than upright ones, so the counters stay open and the colour stays even
        const e = Math.hypot(b[0] - a[0], b[1] - a[1]) || 1, level = Math.abs(b[0] - a[0]) / e, f = (1 - 0.085 * level * level) * (k.thin ? k.thin(x, y) : 1);
        out.push(x, y, end * h / (s * SQ) * Math.exp((f * f - 1) * J.SOFT * J.SOFT / 2));
      }
    });
    out.count = count; return out;
  }
  /** Blobs: each is [x, y, radius]; its share of the points sits on a small ring so that it can melt out of a stroke. */
  function blobs(list, r) {
    const s = r / J.SOFT, out = []; let left = N;
    list.forEach(([x, y, R], i) => {
      const n = i === list.length - 1 ? left : Math.round(N / list.length); left -= n;
      const ring = Math.min(R * 0.62, s * 1.15), k = ring * ring / (2 * s * s);
      // total weight so that the edge falls at R: mean of exp(-|p - ring|^2 / 2s^2) round the ring, solved at distance R
      let m = 0; for (let a = 0; a < 32; a++) m += Math.exp(-((R - ring * Math.cos(a * Math.PI / 16)) ** 2 + (ring * Math.sin(a * Math.PI / 16)) ** 2) / (2 * s * s)) / 32;
      const W = Math.exp(-J.SOFT * J.SOFT / 2) / m;
      for (let j = 0; j < n; j++) { const a = j / n * 2 * Math.PI - 1; out.push(x + ring * Math.cos(a), y + ring * Math.sin(a), W / n); }
      void k;
    });
    return out;
  }

  const GAP = 0.022, cache = {};
  function master(ch, k, as) {
    const { w, r } = MASTERS[k], L = r, R = r + w, T = r, B = 1 - r; let fat = r;
    let pts, adv = w + 2 * r + GAP;
    if (ch in DRAW) { const P = new Path(), g = { P, L, R, T, B, w, r }; const x = DRAW[ch](g); if (ch === '1') adv = x + r + GAP; if (x === 'wide') adv += w * 0.36; pts = sample(P.strokes, r, as); }
    else if (ch === ':') { const q = r * 1.12; adv = q * 2 + GAP * 1.6; pts = blobs([[q + GAP * 0.3, 0.335, q], [q + GAP * 0.3, 0.715, q]], r); }
    else if (ch === ',') { const q = r * 1.02, P = new Path(); P.M(q * 1.05, 1 - r * 1.05).C(q * 1.2, 1 - r * 0.4, q * 1.0, 1 + r * 0.3, q * 0.55, 1 + r * 0.75); adv = q * 2 + GAP * 0.6; pts = sample(P.strokes, r); for (let i = 0; i < N; i++) pts[i * 3 + 2] *= i < 5 ? 1.5 : 1.15 - i / N * 0.75; }
    else if (ch === '.') { const q = r * 1.05; adv = q * 2 + GAP * 1.4; pts = blobs([[q + GAP * 0.2, 1 - q, q]], r); }
    else if (ch === '/') { const P = new Path(); P.M(L + w * 0.62, T - 0.02).L(L + w * 0.02, B + 0.02); adv = w * 0.62 + 2 * r + GAP; pts = sample(P.strokes, r); }
    else if (ch === '-') { const P = new Path(); P.M(L, 0.5).L(L + w * 0.7, 0.5); adv = w * 0.7 + 2 * r + GAP; pts = sample(P.strokes, r); }
    else if (ch === 'o') { const q = fat = (w + 2 * r) * 0.41; pts = blobs([[adv / 2 - GAP / 2, 0.5, q]], r); } // an amount that is hidden
    else { adv = 0.2; pts = blobs([[0.1, 0.5, 0.001]], r); }
    return { pts: Float32Array.from(pts), adv, fat, count: pts.count };
  }
  /** The figure ch at width t, 0 narrow to 1 wide: 28 points of x, y, weight, and how far to the next figure. */
  J.glyph = (ch, t = 0) => {
    const c = cache[ch] ||= (a => [a, master(ch, 1, a.count)])(master(ch, 0));
    if (t === 0) return c[0]; if (t === 1) return c[1];
    const a = c[0], b = c[1], pts = new Float32Array(N * 3); for (let i = 0; i < pts.length; i++) pts[i] = a.pts[i] + (b.pts[i] - a.pts[i]) * t;
    return { pts, adv: a.adv + (b.adv - a.adv) * t, fat: Math.max(a.fat, b.fat) };
  };
  J.radius = t => MASTERS[0].r + (MASTERS[1].r - MASTERS[0].r) * t;
  /** Width of a text at width t, in heights. */
  J.width = (text, t) => { let x = -GAP; for (const c of text) x += J.glyph(c, t).adv; return x; };

  /* ---- which point becomes which when a figure changes: the pairing with the least movement, so gel flows and never crosses ---- */
  function pair(cost, n) { // Hungarian method, small and exact
    const u = new Float64Array(n + 1), v = new Float64Array(n + 1), p = new Int32Array(n + 1), way = new Int32Array(n + 1);
    for (let i = 1; i <= n; i++) {
      p[0] = i; let j0 = 0; const minv = new Float64Array(n + 1).fill(Infinity), used = new Uint8Array(n + 1);
      do { used[j0] = 1; const i0 = p[j0]; let d = Infinity, j1 = 0; for (let j = 1; j <= n; j++) if (!used[j]) { const c = cost(i0 - 1, j - 1) - u[i0] - v[j]; if (c < minv[j]) { minv[j] = c; way[j] = j0; } if (minv[j] < d) { d = minv[j]; j1 = j; } } for (let j = 0; j <= n; j++) if (used[j]) { u[p[j]] += d; v[j] -= d; } else minv[j] -= d; j0 = j1; } while (p[j0] !== 0);
      do { const j1 = way[j0]; p[j0] = p[j1]; j0 = j1; } while (j0);
    }
    const out = new Uint8Array(n); for (let j = 1; j <= n; j++) out[p[j] - 1] = j - 1; return out;
  }
  const pairs = {};
  /** to[i]: the point of figure b that point i of figure a turns into. */
  J.match = (a, b) => pairs[a + b] ||= (() => {
    const p = J.glyph(a, 0).pts, q = J.glyph(b, 0).pts;
    return pair((i, j) => (p[i * 3] - q[j * 3]) ** 2 + (p[i * 3 + 1] - q[j * 3 + 1]) ** 2, N);
  })();
})();
