/* Jelly: the gel itself. A figure is 28 soft points; every pixel adds them up into one smooth body of gel and lights it.
   All light is worked out in one pass from the height and slope of that body, so nothing is painted on. WebGL 1. */
(() => {
  'use strict';
  const J = window.Jelly, N = J.N;

  /* ---- colours: ground, and four tones of the gel lying on it ---- */
  const hex = c => { const n = parseInt(c.slice(1), 16); return [(n >> 16) / 255, (n >> 8 & 255) / 255, (n & 255) / 255]; };
  J.hex = hex;

  /* ---- shaders ---- */
  const VERT = `
attribute vec2 a; uniform vec4 box; uniform vec4 M; uniform vec2 O; uniform vec2 res; varying vec2 q;
void main() { q = mix(box.xy, box.zw, a); vec2 p = vec2(M.x * q.x + M.z * q.y, M.y * q.x + M.w * q.y) + O; gl_Position = vec4(p.x / res.x * 2. - 1., 1. - p.y / res.y * 2., 0., 1.); }`;

  /* The one light of the whole app. nx: slope away from the axis, 0 to 1 at the outline; h: height, 1 on the axis of a stroke. */
  const LIGHT = `
uniform vec3 deep, body, glow, lite, floorc; uniform float night, wet, tint; uniform vec2 sun; float air = 0.;
vec3 gel(vec2 nx, float h, vec2 q, float tilt) {
  // cast sweets are never perfectly even: the surface swells a little
  nx += .045 * vec2(sin(q.y * 17. + q.x * 9.), sin(q.x * 15. - q.y * 11. + 2.)) * clamp(h, 0., 1.);
  float l = length(nx), t = l / sqrt(l * l + h * h + 1e-6); vec2 u = nx / max(l, .0001);
  float e = t * mix(t, 1., .55);                                      // flatter on top, rounder at the shoulder
  vec3 n = vec3(u * e, sqrt(1. - e * e)); float face = dot(u, sun) * smoothstep(0., .34, l), thick = clamp(h, 0., 1.4);
  // colour through the body: thin gel is clear and bright, thick gel is deep, and deepest where the light goes in
  float core = thick * thick * thick;
  vec3 c = mix(body, deep, core * .5);
  c = mix(c, mix(body, glow, .45), clamp(tilt, 0., 1.) * .5);
  c = mix(c, deep, smoothstep(.1, 1., face * t) * .55);
  // the light that went in at the top left gathers across the lower right half
  float side = smoothstep(.1, -.75, face), pool = side * smoothstep(.0, .92, t);
  c = mix(c, body, pool * .8);
  c = mix(c, glow, smoothstep(.22, .95, pool));
  c = mix(c, lite, smoothstep(.72, 1., pool) * smoothstep(1., .9, t) * .55);
  // night: lit from inside
  float heart = smoothstep(.25, 1.25, thick) * (.8 + .35 * tilt);
  vec3 lamp = mix(mix(deep, body, smoothstep(.0, .55, thick)), glow, heart * .8);
  c = mix(c, mix(lamp, glow, pool * .35), night);
  // above the liquid only the clear skin is left
  c = mix(c, mix(mix(floorc, body, tint), mix(body, deep, tint), smoothstep(.5, .95, t) * mix(.62, .5, night)), air);
  // just inside the outline the gel turns away and darkens, except where the light leaves
  c = mix(c, deep * .8, smoothstep(.8, 1., t) * mix(.5, .1, side) * (1. - air * .6));
  // a large dim pane mirrored in the upper left half
  float pane = smoothstep(.08, .3, face) * smoothstep(.22, .27, e) * smoothstep(.93, .86, e);
  c += (lite - c) * pane * .13;
  // the bright window: crisp on the outside, a little soft inside, thick where it faces the light
  float w = mix(.015, .15, smoothstep(.35, .97, face)), hi = smoothstep(.70, .665, e) * smoothstep(.665 - w * 1.5 - .05, .665 - w * 1.1, e) * smoothstep(.24, .5, face);
  c = mix(c, vec3(1.), hi * wet * mix(.55, 1., smoothstep(.4, .85, face)));
  float dash = smoothstep(.03, .07, face) * smoothstep(.24, .19, face) * smoothstep(.55, .58, e) * smoothstep(.69, .66, e);
  c = mix(c, vec3(1.), dash * wet * .8);
  // a second, weak one at the far shoulder, thrown back by the floor
  float back = smoothstep(.76, .8, e) * smoothstep(.9, .86, e) * smoothstep(-.55, -.9, face);
  c = mix(c, lite, back * .6);
  c = mix(c, floorc, pow(t, 10.) * .22);
  return c;
}`;

  const BODY = `
precision highp float; uniform vec3 P[${N}]; uniform vec3 B[4]; uniform vec4 box0; uniform float K, R, S2, px, alpha; uniform vec2 level; varying vec2 q;
${LIGHT}
void main() {
  float s = 0.; vec2 m = vec2(0.);
  for (int i = 0; i < ${N}; i++) { vec2 d = q - P[i].xy; float w = P[i].z * exp(-dot(d, d) * K); s += w; m += w * d; }
  float h2 = 1. + 2. * S2 * log(max(s, 1e-8)) / (R * R);           // 1 on the axis, 0 at the outline, more where strokes run together
  float dist = R * (1. - sqrt(max(1. - h2, 0.)));                    // how far inside the outline
  float a = clamp(.5 + dist / px, 0., 1.); if (a <= 0.) discard;
  vec2 nx = m / s / R; float h = sqrt(max(h2, 0.));
  // how far toward the lower right of the figure: more light has gathered there
  vec2 g = (q - (box0.xy + box0.zw) * .5) / max(box0.zw - box0.xy, vec2(R * 2.)) + .5; float tilt = smoothstep(.55, 1.5, dot(g, vec2(.45, 1.05)));
  float top = level.x + .013 * sin(q.x * 8. + level.y) + .007 * sin(q.x * 19. - level.y * 1.7), wet_ = q.y - top; air = smoothstep(px, -px, wet_);
  vec3 c = gel(nx, h, q, tilt); c = mix(c, lite, smoothstep(px * 2.6, 0., abs(wet_ - px)) * .75 * step(-5., level.x));
  // air bubbles deep inside: dark where the light comes from, bright on the other side
  for (int i = 0; i < 4; i++) {
    vec2 d = (q - B[i].xy) / B[i].z; float l = length(d), f = dot(d, sun), e = smoothstep(1., 1. - px / B[i].z * 1.5, l) * h;
    c = mix(c, mix(glow, lite, .35), e * smoothstep(.35, 1., l) * smoothstep(.35, -.75, f) * .9);
    c = mix(c, deep * .8, e * smoothstep(.5, 1., l) * smoothstep(.1, .9, f) * .7);
    c = mix(c, vec3(1.), smoothstep(.34, .2, length(d - sun * .42)) * e * .85);
  }
  gl_FragColor = vec4(c, 1.) * a * alpha;
}`;

  const HALF = N / 2, GX = 22, GY = 26;
  /* The shadow is soft, so its two sums are worked out at the corners of a coarse grid only; that is a hundredth of the work per pixel. */
  const SHADE_VERT = `
precision highp float; attribute vec2 a; uniform vec4 box; uniform vec4 M; uniform vec2 O; uniform vec2 res; uniform vec3 P[${HALF}]; uniform float K; uniform vec2 off; varying vec2 sums;
void main() {
  vec2 q = mix(box.xy, box.zw, a), p = vec2(M.x * q.x + M.z * q.y, M.y * q.x + M.w * q.y) + O; gl_Position = vec4(p.x / res.x * 2. - 1., 1. - p.y / res.y * 2., 0., 1.);
  float s = 0., s2 = 0.;
  for (int i = 0; i < ${HALF}; i++) { vec2 d = q - P[i].xy - off, f = q - P[i].xy - off * .62; s += P[i].z * exp(-dot(d, d) * K); s2 += P[i].z * exp(-dot(f, f) * K * 1.5); }
  sums = vec2(s, s2);
}`;
  const SHADE = `
precision mediump float; uniform float alpha, night; uniform vec3 shade, spot; varying vec2 sums;
void main() {
  float s = sums.x, s2 = sums.y;
  // a soft coloured shadow, and in it the light that came through, brightest close to the gel; at night only the light
  float a = smoothstep(.0, .8, s) * .5 * (1. - night), b = smoothstep(.0, 1.1, s2); b = b * b * .95;
  float halo = s / (s + 1.1); b = mix(b, halo * halo * 1.25, night);
  vec3 c = shade * a; float al = a; c = c * (1. - b) + spot * b; al = al * (1. - b) + b;
  gl_FragColor = vec4(c, al) * alpha;
}`;

  J.LIGHT = LIGHT; J.VERT = VERT;
  const program = J.program = function (gl, vs, fs) {
    const make = (type, src) => { const s = gl.createShader(type); gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s)); return s; };
    const p = gl.createProgram(); gl.attachShader(p, make(gl.VERTEX_SHADER, vs)); gl.attachShader(p, make(gl.FRAGMENT_SHADER, fs)); gl.bindAttribLocation(p, 0, 'a'); gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p));
    const u = {}; for (let i = 0, n = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS); i < n; i++) { const name = gl.getActiveUniform(p, i).name.replace('[0]', ''); u[name] = gl.getUniformLocation(p, name); }
    return { p, u };
  };

  const SUN = J.sun = [-.55, -.835], HP = new Float32Array(HALF * 3), AIR = new Float32Array(12), NONE = [[0, 0, 0, 0.001], [0, 0, 0, 0.001], [0, 0, 0, 0.001], [0, 0, 0, 0.001]];
  /** Four bubbles somewhere in a figure: which point they travel with, where beside it, and how big, all in tube radii. */
  J.bubbles = rnd => [0.13, 0.085, 0.1, 0.06].map(z => [Math.floor(rnd() * N), (rnd() - 0.5) * 0.9, (rnd() - 0.5) * 0.9, z * (0.8 + rnd() * 0.6)]);

  /** All shadows of a list of runs first, then all bodies, so no figure throws its shadow over the one before it. */
  J.paint = (painter, runs) => { for (const part of ['shade', 'body']) for (const r of runs) if (r.shown && r.alpha > 0.01) r.eachDrawn(f => { if (f.m[3] < 0.5) return; f.pts = f.p; f.r = J.radius(r.t); f.skin = r.skin; f.alpha = r.alpha; f.level = r.level; painter.draw(f, part); }); };

  // four corners for a body, then the grid for a shadow as one strip
  const STRIP = GY * (GX + 1) * 2 + (GY - 1) * 2;
  const grid = () => { const v = [0, 0, 1, 0, 0, 1, 1, 1]; for (let j = 0; j < GY; j++) { if (j) v.push(0, j / GY); for (let i = 0; i <= GX; i++) v.push(i / GX, j / GY, i / GX, (j + 1) / GY); if (j < GY - 1) v.push(1, (j + 1) / GY); } return new Float32Array(v); };
  /** Draws figures of gel on a canvas. */
  J.Painter = class {
    constructor(canvas) {
      this.canvas = canvas;
      const gl = this.gl = canvas.getContext('webgl', { alpha: true, premultipliedAlpha: true, antialias: false, depth: false, stencil: false, powerPreference: 'high-performance' });
      if (!gl) throw new Error('no WebGL');
      this.body = program(gl, VERT, BODY); this.shade = program(gl, SHADE_VERT, SHADE);
      gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, grid(), gl.STATIC_DRAW);
      gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0);
      gl.enable(gl.BLEND); gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    }
    begin(w, h, dpr) {
      const W = Math.round(w * dpr), H = Math.round(h * dpr), c = this.canvas; if (c.width !== W || c.height !== H) { c.width = W; c.height = H; }
      this.dpr = dpr; this.gl.viewport(0, 0, W, H); this.gl.clearColor(0, 0, 0, 0); this.gl.clear(this.gl.COLOR_BUFFER_BIT); this.w = w; this.h = h;
    }
    /** g: { pts, r, m: [a, b, c, d], x, y, skin, alpha } with m taking heights to pixels. */
    draw(g, part) {
      const gl = this.gl, { p, u } = this[part], s = g.r / J.SOFT, k = g.skin; gl.useProgram(p);
      let x0 = 9, y0 = 9, x1 = -9, y1 = -9; const P = g.pts;
      for (let i = 0; i < N * 3; i += 3) { if (P[i] < x0) x0 = P[i]; if (P[i] > x1) x1 = P[i]; if (P[i + 1] < y0) y0 = P[i + 1]; if (P[i + 1] > y1) y1 = P[i + 1]; }
      const lamp = k.night || 0, wide = 1.75 + lamp * (g.tight ? .45 : 1.6), drop = 1 - lamp, fat = Math.max(g.r, g.fat || 0), pad = part === 'body' ? fat * 1.35 : fat + g.r * (1.1 + lamp * 1.7), ox = part === 'body' ? 0 : g.r * .55 * drop, oy = part === 'body' ? 0 : g.r * .85 * drop;
      gl.uniform4f(u.box, x0 - pad + ox, y0 - pad + oy, x1 + pad + ox, y1 + pad + oy); gl.uniform4fv(u.M, g.m); gl.uniform2f(u.O, g.x, g.y); gl.uniform2f(u.res, this.w, this.h);
      gl.uniform1f(u.alpha, g.alpha ?? 1);
      if (part === 'body') {
        gl.uniform3fv(u.P, P); gl.uniform1f(u.R, g.r); gl.uniform1f(u.S2, s * s);
        gl.uniform1f(u.K, 1 / (2 * s * s)); gl.uniform1f(u.px, 1 / (Math.sqrt(Math.abs(g.m[0] * g.m[3] - g.m[1] * g.m[2])) * this.dpr));
        gl.uniform3fv(u.deep, k.deep); gl.uniform3fv(u.body, k.body); gl.uniform3fv(u.glow, k.glow); gl.uniform3fv(u.lite, k.lite); gl.uniform3fv(u.floorc, k.ground);
        gl.uniform4f(u.box0, x0, y0, x1, y1); const b = g.bubbles || NONE; for (let i = 0; i < 4; i++) { const o = b[i], j = o[0] * 3; AIR[i * 3] = P[j] + o[1] * g.r; AIR[i * 3 + 1] = P[j + 1] + o[2] * g.r; AIR[i * 3 + 2] = o[3] * g.r; } gl.uniform3fv(u.B, AIR);
        gl.uniform1f(u.night, k.night || 0); gl.uniform1f(u.tint, g.m[3] < 60 ? .52 : g.m[3] < 130 ? .4 : .3); gl.uniform1f(u.wet, k.wet ?? .95); gl.uniform2fv(u.sun, k.sun || SUN); gl.uniform2f(u.level, g.level ? g.level[0] : -9, g.level ? g.level[1] : 0);
      } else {
        for (let i = 0, j = 0; i < N * 3; i += 6, j += 3) { HP[j] = (P[i] + P[i + 3]) / 2; HP[j + 1] = (P[i + 1] + P[i + 4]) / 2; const e = Math.hypot(P[i] - P[i + 3], P[i + 1] - P[i + 4]); HP[j + 2] = (P[i + 2] + P[i + 5]) * (e < .3 ? 1 : Math.max(0, 1 - (e - .3) * 5)); } // a pair torn apart throws none
        const q = s * wide; gl.uniform3fv(u.P, HP); gl.uniform1f(u.K, 1 / (2 * q * q)); gl.uniform2f(u.off, ox, oy); gl.uniform3fv(u.shade, k.shade); gl.uniform3fv(u.spot, k.spot); gl.uniform1f(u.night, k.night || 0); }
      if (part === 'body') gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); else gl.drawArrays(gl.TRIANGLE_STRIP, 4, STRIP);
    }
  };
})();
