/* Jelly: gel that is drawn once and then moved: buttons, moulds, small shapes and small figures. Same light as the big numbers.
   A shape is a distance function; its bevel gives height and slope, and gel() from jelly-gel.js does the rest. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit;
  J.SHAPES = ['box', 'drop', 'heart', 'star', 'flower', 'ring', 'moon', 'bean', 'neck'];

  const FRAG = `
precision highp float; varying vec2 q; uniform vec4 size; uniform float kind, mode, px, soft, alpha, seed, fill, wave; uniform vec3 shade, spot;
${J.LIGHT}
float box(vec2 p, vec2 b, float r) { vec2 d = abs(p) - b + r; return length(max(d, 0.)) + min(max(d.x, d.y), 0.) - r; }
float two(vec2 v) { return dot(v, v); }
float join(float a, float b, float k) { float h = max(k - abs(a - b), 0.) / k; return min(a, b) - h * h * k * .25; }
float shape(vec2 p) {
  float s = min(size.x, size.y);
  if (kind < .5) return box(p, size.xy, size.z);
  vec2 u = p / s;
  if (kind < 1.5) { // drop
    vec2 v = vec2(abs(u.x), .26 - u.y); float r1 = .64, r2 = .17, h = .9, b = (r1 - r2) / h, a = sqrt(1. - b * b), k = dot(v, vec2(-b, a));
    return s * (k < 0. ? length(v) - r1 : k > a * h ? length(v - vec2(0., h)) - r2 : dot(v, vec2(a, b)) - r1);
  }
  if (kind < 2.5) { // heart
    vec2 v = vec2(abs(u.x), .80 - u.y) / 1.42; float d = v.y + v.x > 1. ? sqrt(two(v - vec2(.25, .75))) - .35355 : sqrt(min(two(v - vec2(0., 1.)), two(v - .5 * max(v.x + v.y, 0.)))) * sign(v.x - v.y);
    return s * (d * 1.42 - .12);
  }
  if (kind < 3.5) { // star, five soft points
    float an = .628318, n = mod(atan(u.x, -u.y), 2. * an) - an, l = length(u); vec2 v = l * vec2(cos(n), abs(sin(n))) - .80 * vec2(cos(an), sin(an)), e = vec2(cos(1.12), sin(1.12));
    v += e * clamp(-dot(v, e), 0., .80 * sin(an) / e.y); return s * (length(v) * sign(v.x) - .2);
  }
  if (kind < 4.5) { // flower, five petals
    float d = length(u) - .42; for (int i = 0; i < 5; i++) { float a = float(i) * 1.256637 - 1.5708; d = join(d, length(u - .54 * vec2(cos(a), sin(a))) - .42, .1); } return s * d;
  }
  if (kind < 5.5) return s * (abs(length(u) - .6) - .36); // ring
  if (kind < 6.5) { // moon
    float d = length(u + vec2(.02, 0.)) - .95, c = length(u - vec2(.5, -.24)) - .66; return s * -join(-d, c, .28);
  }
  if (kind > 7.5) { float r = size.y, b = size.x - r; vec2 v = abs(p); return join(length(v - vec2(b, 0.)) - r, box(p, vec2(b, r * size.z), 2.), r * .9); } // two wells and a narrow neck
  { float c = cos(.7), z = sin(.7); vec2 v = vec2(c * u.x + z * u.y, -z * u.x + c * u.y); return s * (box(v, vec2(1.0, .58), .58)); } // bean
}
float smooth_(vec2 p) { float d = 0.; for (int i = 0; i < 8; i++) { float a = float(i) * .7854; d += shape(p + soft * vec2(cos(a), sin(a))); } return (d + shape(p) * 2.) / 10.; }
void main() {
  float d = smooth_(q), e = max(soft * .35, .4); vec2 g = vec2(smooth_(q + vec2(e, 0.)) - smooth_(q - vec2(e, 0.)), smooth_(q + vec2(0., e)) - smooth_(q - vec2(0., e))) / (2. * e);
  float a = clamp(.5 - d / px, 0., 1.), t = clamp(1. + d / size.w, 0., 1.);
  vec4 o = vec4(0.);
  if (mode < .5) { // a piece of gel and what it does to the ground
    float R = size.w; vec2 off = -sun * R * .62; float s1 = smooth_(q - off), s2 = smooth_(q - off * .55);
    float dark = smoothstep(R * .62, -R * .5, s1) * .5 * (1. - night), lit = smoothstep(R * .34, -R * .3, s2) * .9; lit = mix(lit, exp(-max(d, 0.) / (R * .55)) * .62, night);
    vec3 c = shade * dark; float al = dark; c = c * (1. - lit) + spot * lit; al = al * (1. - lit) + lit; o = vec4(c, al);
    vec2 half_ = size.xy; float tilt = smoothstep(-.2, 1.5, dot(q / half_, vec2(.35, .95)));
    vec2 nx = g * t + q / half_ * .16; vec3 k = gel(nx, sqrt(max(1. - t * t, 0.)) + .0001, q / R * .12 + seed, tilt);
    o = o * (1. - a) + vec4(k, 1.) * a;
  } else if (mode < 1.5) { // a hollow pressed into the ground
    vec2 u = g / max(length(g), .001); float face = dot(u, sun), k = size.w;
    float inShade = smoothstep(-k * 1.15, k * .55, smooth_(q + sun * k)), wall = t * t * (3. - 2. * t);
    float dark = clamp(.13 + inShade * .34 + wall * smoothstep(-.1, .9, face) * .22, 0., 1.), lit = wall * smoothstep(.0, .85, -face) * .62;
    vec4 c = vec4(shade * dark, dark); c = c * (1. - lit) + vec4(lite, 1.) * lit; o = c * a;
    float lip = clamp(1. - abs(d - .9) / 1.1, 0., 1.) * smoothstep(.15, .9, -face) * .75; o = o * (1. - lip) + vec4(lite, 1.) * lip;
  } else { // the empty skin of a piece: thin clear gel
    float rim = smoothstep(.45, 1., t); float face = dot(g / max(length(g), .001), sun); float al = .16 + rim * .4;
    vec3 c = mix(body, glow, smoothstep(.1, -.8, face)); o = vec4(c * al, al) * a; float hi = smoothstep(.12, .02, abs(t - .7)) * smoothstep(.35, .8, face) * .8 * a; o = o * (1. - hi) + vec4(1.) * hi;
  }
  gl_FragColor = o * alpha;
}`;

  /* ---- the workshop: one hidden canvas that everything small is drawn on ---- */
  let shop = null, prog = null, failed = false;
  function workshop() { if (!shop && !failed) try { shop = new J.Painter(document.createElement('canvas')); shop.canvas.width = 1200; shop.canvas.height = 700; prog = J.program(shop.gl, J.VERT, FRAG); } catch (e) { failed = true; shop = null; if (e.message !== 'no WebGL') console.warn(e.message); } return shop; }
  J.DPR = () => Math.min(2, window.devicePixelRatio || 1);
  function onto(w, h, fn, into) { // w, h in CSS pixels; draws into a 2D context, or returns a fresh canvas
    const s = workshop(), dpr = J.DPR(), W = Math.ceil(w * dpr), H = Math.ceil(h * dpr);
    if (!s) { const c = into ? into.canvas : document.createElement('canvas'); if (!into) { c.width = W; c.height = H; } const f = new J.FlatPainter(c); f.w = w; f.h = h; f.dpr = dpr; f.g.setTransform(dpr, 0, 0, dpr, 0, 0); fn(f, null); f.g.setTransform(1, 0, 0, 1, 0, 0); return c; }
    const gl = s.gl, c = s.canvas, out = into ? null : document.createElement('canvas'); if (out) { out.width = W; out.height = H; }
    if (c.width < W) c.width = W; if (c.height < H) c.height = H;
    gl.viewport(0, c.height - H, W, H); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT); s.w = W / dpr; s.h = H / dpr; s.dpr = dpr; fn(s, gl); (into || out.getContext('2d')).drawImage(c, 0, 0, W, H, 0, 0, W, H); return out;
  }
  /** Clears w by h CSS pixels at the top left of the workshop canvas and lets fn draw there; fn also gets the canvas height in pixels. */
  J.sheet = (w, h, fn) => { const s = workshop(), dpr = J.DPR(), W = Math.ceil(w * dpr), H = Math.ceil(h * dpr), c = s.canvas, gl = s.gl; if (c.width < W) c.width = W; if (c.height < H) c.height = H; gl.viewport(0, c.height - H, W, H); gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT); s.w = W / dpr; s.h = H / dpr; s.dpr = dpr; fn(s, gl, c.height); };
  J.onto = onto; J.workshop = workshop;
  const kept = new Map(); let ids = 0; const name = new WeakMap(), idOf = o => { if (!name.has(o)) name.set(o, ++ids); return name.get(o); };
  function keep(key, make) { let c = kept.get(key); if (c) { kept.delete(key); kept.set(key, c); return c; } c = make(); kept.set(key, c); if (kept.size > 160) kept.delete(kept.keys().next().value); return c; }

  /** One piece: { kind, w, h, r corner, bevel, skin, mode: 'gel' | 'hollow' | 'skin', seed }. The picture has J.pad(o) extra on every side. */
  J.pad = o => Math.ceil(o.mode === 'hollow' ? 3 : (o.bevel || Math.min(o.w, o.h) / 2) * (o.skin.night ? 1.25 : 0.95) + 2);
  J.sprite = o => {
    const kind = Math.max(0, J.SHAPES.indexOf(o.kind || 'box')), mode = o.mode === 'hollow' ? 1 : o.mode === 'skin' ? 2 : 0, w = Math.round(o.w * 2) / 2, h = Math.round(o.h * 2) / 2, r = kind === 8 ? o.r ?? 0.4 : Math.min(o.r ?? 99, w / 2, h / 2), bevel = o.bevel || Math.min(w, h) / 2, seed = o.seed || 0, skin = o.skin;
    return keep([kind, mode, w, h, r, bevel, seed, idOf(skin), J.DPR()].join(), () => {
      if (!workshop()) return J.flatSprite(o, w, h, r, bevel);
      const pad = J.pad({ ...o, w, h, bevel });
      return onto(w + pad * 2, h + pad * 2, (s, gl) => {
        const { p, u } = prog, k = skin; gl.useProgram(p);
        gl.uniform4f(u.box, -w / 2 - pad, -h / 2 - pad, w / 2 + pad, h / 2 + pad); gl.uniform4f(u.M, 1, 0, 0, 1); gl.uniform2f(u.O, w / 2 + pad, h / 2 + pad); gl.uniform2f(u.res, s.w, s.h);
        gl.uniform4f(u.size, w / 2, h / 2, r, bevel); gl.uniform1f(u.kind, kind); gl.uniform1f(u.mode, mode); gl.uniform1f(u.px, 1 / s.dpr); gl.uniform1f(u.soft, kind ? Math.min(w, h) * 0.055 : Math.min(3, bevel * 0.12)); gl.uniform1f(u.alpha, 1); gl.uniform1f(u.seed, seed);
        for (const n of ['deep', 'body', 'glow', 'lite', 'shade', 'spot']) if (u[n]) gl.uniform3fv(u[n], k[n] || k.shade); if (u.floorc) gl.uniform3fv(u.floorc, k.ground || k.shade);
        gl.uniform1f(u.night, k.night ? 1 : 0); gl.uniform1f(u.wet, k.wet ?? 0.95); gl.uniform2f(u.sun, -0.55, -0.835); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
      });
    });
  };
  /** A small number as a still picture: { text, h, w (widest), skin }. The picture has .pad extra on every side and a .wide in CSS pixels. */
  J.figures = ({ text, h, w = 999, skin, max = 1 }) => keep(['fig', text, h, w, max, idOf(skin), J.DPR()].join(), () => {
    const a0 = J.width(text, 0), a1 = J.width(text, 1); let S = h, t = Math.min(max, (w / S - a0) / (a1 - a0)); if (t < 0) { t = 0; S = w / a0; }
    const W = (a0 + (a1 - a0) * t) * S, pad = Math.ceil(S * (skin.night ? 0.3 : 0.22) + 1);
    const draw = s => { let x = pad; const rnd = K.random(text.length * 7 + 3), list = []; for (const ch of text) { const g = J.glyph(ch, t); list.push({ pts: g.pts, fat: g.fat, r: J.radius(t), m: [S, 0, 0, S], x, y: pad + (h - S) / 2, skin, bubbles: J.bubbles(rnd) }); x += g.adv * S; } for (const g of list) s.draw(g, 'shade'); for (const g of list) s.draw(g, 'body'); };
    const c = onto(W + pad * 2, h + pad * 2, draw);
    c.pad = pad; c.wide = W; c.tall = h; return c;
  });

  /* ---- gel under real elements ---- */
  const dressed = new Set();
  /** Lays a piece of gel under an element: o as for J.sprite without w and h; look is a function giving the skin, asked again when colours change. */
  J.dress = (el, o) => {
    let c = el._gel; if (!c) { c = document.createElement('canvas'); c.className = 'gel'; c.setAttribute('aria-hidden', 'true'); el.prepend(c); el._gel = c; }
    el._dress = o; dressed.add(el); J.redress(el); return el;
  };
  J.redress = (el, w = el.offsetWidth, h = el.offsetHeight) => {
    const o = el._dress; if (!w || !h) return false; const skin = typeof o.skin === 'function' ? o.skin() : o.skin; if (!skin) return false;
    const key = `${w},${h},${idOf(skin)},${J.DPR()}`; if (el._drawn === key && el._made === o) return false; el._drawn = key; el._made = o; el._ink?.();
    const p = { ...o, w: w - (o.inset || 0) * 2, h: h - (o.inset || 0) * 2, skin }, s = J.sprite(p), pad = J.pad({ ...p, bevel: p.bevel || Math.min(p.w, p.h) / 2 }) - (o.inset || 0), c = el._gel, d = J.DPR();
    c.width = s.width; c.height = s.height; c.style.cssText = `left:${-pad}px;top:${-pad}px;width:${s.width / d}px;height:${s.height / d}px`; c.getContext('2d').drawImage(s, 0, 0); return true;
  };
  /** After a change of colours or size: everything visible is drawn again, the rest when it is shown. */
  J.redressAll = root => { const list = sizes(root); for (const [el, w, h] of list) J.redress(el, w, h); };
  // all sizes are read before anything is written, so the page is laid out once and not once for each button
  const sizes = root => { const list = []; for (const el of dressed) if (!el.isConnected) dressed.delete(el); else if (!root || root.contains(el)) list.push([el, el.offsetWidth, el.offsetHeight]); return list; };
  /** The same a little at a time: draws at most n pieces under root that need it, and returns how many it drew. */
  J.redressSome = (root, n) => { let k = 0; for (const [el, w, h] of sizes(root)) if (J.redress(el, w, h) && ++k >= n) break; return k; };
})();
