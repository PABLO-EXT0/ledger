/* Jelly: the colours. One dark ground from edge to edge for each area, and the gel that belongs on it. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, mix = K.mix, hex = J.hex;
  // ground, ink, softer ink, gel: deep, body, glow (where light gathers), lite; shadow, light on the floor
  const TABLE = {
    alarms:  ['#1C0A03', '#FFE9D6', '#E0AE8E', '#B32200', '#FF5A10', '#FFB53C', '#FFF3D6', '#000000', '#B23405'],
    routine: ['#1E040E', '#FFE3ED', '#E3A0BB', '#A00343', '#FA2074', '#FF8CA6', '#FFEDF0', '#000000', '#A00A45'],
    money:   ['#031A0F', '#E2FBE4', '#96CDA5', '#00642F', '#10B45E', '#BDF556', '#F6FFE0', '#000000', '#08763D'],
    timer:   ['#050F28', '#E2F0FF', '#9CBCEB', '#0A34B8', '#2673FF', '#66DEFF', '#ECFCFF', '#000000', '#1649C0']
  };
  // the dark ink on each area's bright gummies
  const BLACK = { alarms: '#330C00', routine: '#380017', money: '#002215', timer: '#03133D' };
  const gel = (o, more) => ({ ground: hex(o.ground), deep: hex(o.deep), body: hex(o.body), glow: hex(o.glow), lite: hex(o.lite), shade: hex(o.shade), spot: hex(o.spot), night: 0, wet: 0.95, ...more });
  const made = {};
  J.AREAS = ['alarms', 'routine', 'money', 'timer'];
  /** Everything about how an area looks: always lit from inside on a dark ground. gel: the numbers; strong, mild: gummy buttons with the ink that goes on them. */
  J.look = area => made[area] ||= (() => {
    const [ground, ink, soft, deep, body, glow, lite, shade, spot] = TABLE[area], o = { ground, deep, body, glow, lite, shade, spot };
    const L = { area, ground, ink, soft, hue: body, gel: gel(o, { night: 1 }) };
    L.strong = { ink: BLACK[area], gel: gel({ ...o, deep: mix(body, glow, 0.3), body: mix(body, glow, 0.5), glow: mix(glow, lite, 0.45) }) };
    L.mild = { ink, gel: gel({ ...o, deep: mix(ground, body, 0.16), body: mix(ground, body, 0.24), glow: mix(ground, body, 0.72), lite: mix(body, lite, 0.6), spot: mix(ground, body, 0.35) }, { wet: 0.5 }) };
    L.hollow = { shade: hex('#000000'), lite: hex(mix(ground, body, 0.55)), dark: true, night: true };
    return L;
  })();
  /** A skin part of the way from one to another, for grounds that are changing. */
  J.blend = (a, b, t) => { const o = {}; for (const k in a) o[k] = Array.isArray(a[k]) && a[k].length === 3 ? a[k].map((v, i) => v + (b[k][i] - v) * t) : typeof a[k] === 'number' ? a[k] + (b[k] - a[k]) * t : b[k]; return o; };
  /** Contrast between two #rrggbb colours. */
  J.contrast = (a, b) => { const l = c => { const [r, g, v] = hex(c).map(x => x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4); return 0.2126 * r + 0.7152 * g + 0.0722 * v; }, x = l(a), y = l(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
})();
