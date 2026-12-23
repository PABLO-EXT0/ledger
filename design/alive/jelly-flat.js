/* Jelly without WebGL: the same bodies from plain canvas strokes, one over the other. Simpler light, same shapes and movement. */
(() => {
  'use strict';
  const J = window.Jelly, N = J.N, css = (c, a = 1) => `rgba(${c.map(v => Math.round(Math.min(1, v) * 255)).join()},${a})`;
  J.FlatPainter = class {
    constructor(canvas) { this.canvas = canvas; this.g = canvas.getContext('2d'); }
    begin(w, h, dpr) { const c = this.canvas, W = Math.round(w * dpr), H = Math.round(h * dpr); if (c.width !== W || c.height !== H) { c.width = W; c.height = H; } this.dpr = dpr; this.w = w; this.h = h; this.g.setTransform(dpr, 0, 0, dpr, 0, 0); this.g.clearRect(0, 0, w, h); }
    draw(o, part) {
      const g = this.g, P = o.pts, m = o.m, k = o.skin, one = Math.abs(P[2]) < 0.05, dots = (size, dx, dy, color) => {
        g.fillStyle = color; g.beginPath();
        for (let i = 0; i < N * 3; i += 3) { const r = o.r * size * Math.min(1.25, one ? 1 : Math.sqrt(Math.max(0, P[i + 2]) / 0.55)); if (r < 0.004) continue; const x = P[i] + dx * o.r, y = P[i + 1] + dy * o.r; g.moveTo(x + r, y); g.arc(x, y, r, 0, 7); } g.fill();
      };
      g.save(); g.globalAlpha = o.alpha ?? 1; g.transform(m[0], m[1], m[2], m[3], o.x, o.y);
      if (part === 'shade') { const at = k.night ? 0 : 0.6; dots(1.35, at, at * 1.5, css(k.night ? k.spot : k.shade, 0.14)); dots(1.1, at, at * 1.4, css(k.night ? k.spot : k.shade, 0.2)); }
      else { dots(1, 0, 0, css(k.deep)); dots(0.86, 0.08, 0.1, css(k.glow)); dots(0.8, -0.1, -0.13, css(k.body)); dots(0.34, -0.3, -0.38, css(k.lite, 0.3)); }
      g.restore();
    }
  };
  function outline(g, kind, w, h, r) {
    const s = Math.min(w, h) / 2; g.beginPath(); if (kind === 'box' || !kind) { g.roundRect ? g.roundRect(-w / 2, -h / 2, w, h, r) : g.rect(-w / 2, -h / 2, w, h); return; }
    if (kind === 'neck') { const q = h / 2; g.arc(-w / 2 + q, 0, q, 0, 7); g.moveTo(w / 2, 0); g.arc(w / 2 - q, 0, q, 0, 7); g.rect(-w / 2 + q, -q * 0.5, w - 2 * q, q); return; }
    if (kind === 'drop') { g.moveTo(0, -s); g.bezierCurveTo(s * 0.2, -s * 0.5, s * 0.66, -s * 0.1, s * 0.66, s * 0.3); g.arc(0, s * 0.3, s * 0.66, 0, Math.PI); g.bezierCurveTo(-s * 0.66, -s * 0.1, -s * 0.2, -s * 0.5, 0, -s); return; }
    if (kind === 'heart') { g.moveTo(0, s * 0.85); g.bezierCurveTo(-s * 1.7, -s * 0.2, -s * 0.7, -s * 1.3, 0, -s * 0.5); g.bezierCurveTo(s * 0.7, -s * 1.3, s * 1.7, -s * 0.2, 0, s * 0.85); return; }
    if (kind === 'bean') { g.ellipse(0, 0, s, s * 0.6, 0.7, 0, 7); return; } if (kind === 'ring') { g.arc(0, 0, s * 0.95, 0, 7); g.moveTo(s * 0.26, 0); g.arc(0, 0, s * 0.26, 0, 7, true); return; }
    if (kind === 'moon') { g.arc(0, 0, s * 0.95, 0.25, 4.5); g.quadraticCurveTo(-s * 0.25, s * 0.35, s * 0.92, s * 0.24); return; }
    const n = kind === 'star' ? 0.32 : 0.14; for (let i = 0; i <= 60; i++) { const a = i / 60 * 2 * Math.PI, l = s * (0.8 + n * Math.cos(5 * (a + Math.PI / 2)) - (kind === 'star' ? 0.12 : 0)); g.lineTo(l * Math.cos(a), l * Math.sin(a)); } g.closePath();
  }
  J.flatSprite = (o, w, h, r, bevel) => {
    const d = J.DPR(), k = o.skin, pad = J.pad({ ...o, w, h, bevel }), c = document.createElement('canvas'), g = c.getContext('2d'); c.width = Math.ceil((w + pad * 2) * d); c.height = Math.ceil((h + pad * 2) * d); g.setTransform(d, 0, 0, d, (w / 2 + pad) * d, (h / 2 + pad) * d);
    const shape = (dx, dy, dw, dh, color) => { g.save(); g.translate(dx, dy); outline(g, o.kind, w - dw, h - dh, Math.max(0, Math.min(r, (h - dh) / 2))); g.fillStyle = color; g.fill(); g.restore(); };
    if (o.mode === 'hollow') { shape(0, 0, 0, 0, css(k.shade, 0.26)); outline(g, o.kind, w - 2, h - 2, Math.max(0, r - 1)); g.strokeStyle = css(k.shade, 0.3); g.lineWidth = 2; g.stroke(); }
    else if (o.mode === 'skin') { shape(0, 0, 0, 0, css(k.body, 0.22)); shape(0, 0, 6, 6, css(k.glow, 0.25)); }
    else { shape(bevel * 0.18, bevel * 0.3, 0, 0, css(k.night ? k.spot : k.shade, 0.32)); shape(0, 0, 0, 0, css(k.deep)); shape(0.5, 1, 3, 3, css(k.glow)); const e = Math.min(9, bevel * 0.4); shape(-e * 0.2, -e * 0.35, e, e, css(k.body)); if (!o.kind || o.kind === 'box') { g.strokeStyle = css([1, 1, 1], 0.75); g.lineWidth = 2.4; g.lineCap = 'round'; g.beginPath(); g.moveTo(-w / 2 + Math.min(r, w * 0.4), -h / 2 + 6); g.lineTo(w / 2 - Math.min(r, w * 0.4) - 1, -h / 2 + 6); g.stroke(); } }
    return c;
  };
})();
