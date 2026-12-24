/* Jelly: the colours. One ground from edge to edge for each area and part of the day, and the gel that belongs on it. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, mix = K.mix, hex = J.hex;
  // ground, ink, softer ink, gel: deep, body, glow (where light gathers), lite; shadow, light on the floor
  const TABLE = {
    morning: {
      alarms:  ['#FFCDB2', '#3A0F00', '#7A3312', '#D42C00', '#FF5410', '#FFB03A', '#FFF1DA', '#D2622F', '#FFA04A'],
      routine: ['#FFC4DC', '#3D0019', '#85204F', '#C40052', '#F5186F', '#FF8FA8', '#FFEFF2', '#D04A86', '#FF7FA6'],
      money:   ['#C6F0CF', '#00291A', '#1D5E3C', '#007A3E', '#0FAE5A', '#B8F05A', '#F4FFE0', '#3FA868', '#86E07A'],
      timer:   ['#BBDDFF', '#04184A', '#25508F', '#0A3FD6', '#1F6BFF', '#5AD4FF', '#EAFBFF', '#3F7FD6', '#6DB8FF'] },
    day: {
      alarms:  ['#FFB184', '#330C00', '#6B2807', '#CC2A00', '#FF4E0C', '#FFB83E', '#FFF3DC', '#C64E1C', '#FF9238'],
      routine: ['#FFA6CA', '#380017', '#741341', '#B80050', '#F01069', '#FF94A4', '#FFF0F2', '#C62E72', '#FF6C9C'],
      money:   ['#9FE6B2', '#002215', '#0F4D2F', '#006C38', '#07A052', '#BFF04E', '#F6FFE0', '#239453', '#6CD869'],
      timer:   ['#93C8FF', '#03133D', '#163F7C', '#0836C6', '#175FFA', '#5EDCFF', '#ECFCFF', '#2768C6', '#4FAAFF'] },
    evening: {
      alarms:  ['#A82E08', '#FFF0E2', '#FFD3B4', '#D83200', '#FF7114', '#FFD056', '#FFF6DE', '#5E1300', '#FF7A26'],
      routine: ['#960A46', '#FFECF3', '#FFC2D9', '#D20A56', '#FF4288', '#FFB3A6', '#FFF2F0', '#4A0021', '#FF4585'],
      money:   ['#075A36', '#EAFFEA', '#B4EDC1', '#0A9450', '#26CB70', '#E2FF6A', '#FBFFE6', '#002B14', '#46D06C'],
      timer:   ['#133C9C', '#ECF5FF', '#BCD9FF', '#1A5CF0', '#4391FF', '#8BF0FF', '#F0FEFF', '#04164A', '#4E9CFF'] },
    night: {
      alarms:  ['#1C0A03', '#FFE9D6', '#E0AE8E', '#B32200', '#FF5A10', '#FFB53C', '#FFF3D6', '#000000', '#B23405'],
      routine: ['#1E040E', '#FFE3ED', '#E3A0BB', '#A00343', '#FA2074', '#FF8CA6', '#FFEDF0', '#000000', '#A00A45'],
      money:   ['#031A0F', '#E2FBE4', '#96CDA5', '#00642F', '#10B45E', '#BDF556', '#F6FFE0', '#000000', '#08763D'],
      timer:   ['#050F28', '#E2F0FF', '#9CBCEB', '#0A34B8', '#2673FF', '#66DEFF', '#ECFCFF', '#000000', '#1649C0'] }
  };
  const gel = (o, more) => ({ ground: hex(o.ground), deep: hex(o.deep), body: hex(o.body), glow: hex(o.glow), lite: hex(o.lite), shade: hex(o.shade), spot: hex(o.spot), night: 0, wet: 0.95, ...more });
  const made = {};
  J.AREAS = ['alarms', 'routine', 'money', 'timer'];
  /** Everything about how an area looks at a part of the day. gel: the numbers; strong, mild, quiet: gummy buttons with the ink that goes on them. */
  J.look = (area, part = window.Ledger.part) => made[part + area] ||= (() => {
    const [ground, ink, soft, deep, body, glow, lite, shade, spot] = TABLE[part][area], o = { ground, deep, body, glow, lite, shade, spot }, dark = part === 'evening' || part === 'night', night = part === 'night', black = TABLE.day[area][1];
    const lamp = night ? 1 : 0, L = { area, part, ground, ink, soft, dark, night, hue: body, gel: gel(o, { night: lamp }) };
    if (!dark) {
      L.strong = { ink: '#FFFFFF', gel: gel({ ...o, deep: mix(deep, ink, 0.34), body: mix(body, deep, 0.95), glow: mix(glow, body, 0.12), spot: mix(spot, ground, 0.2) }) };
      L.mild = { ink, gel: gel({ ...o, deep: mix(ground, body, 0.3), body: mix(ground, body, 0.2), glow: mix(ground, '#FFFFFF', 0.72), lite: '#FFFFFF', shade: mix(shade, ground, 0.35), spot: mix(ground, '#FFFFFF', 0.35) }) };
    } else {
      L.strong = { ink: black, gel: gel({ ...o, deep: mix(body, glow, night ? 0.3 : 0.4), body: mix(body, glow, night ? 0.5 : 0.62), glow: mix(glow, lite, 0.45) }) };
      L.mild = { ink, gel: gel({ ...o, deep: mix(ground, body, night ? 0.16 : 0.1), body: mix(ground, body, night ? 0.24 : 0.24), glow: mix(ground, body, 0.72), lite: mix(body, lite, 0.6), spot: mix(ground, body, 0.35) }, { wet: 0.5 }) };
    }
    L.hollow = { shade: hex(night ? '#000000' : mix(shade, ink === '#FFFFFF' ? shade : TABLE.day[area][1], dark ? 0.2 : 0.15)), lite: hex(night ? mix(ground, body, 0.55) : dark ? mix(ground, body, 0.6) : mix(ground, '#FFFFFF', 0.85)), dark, night };
    return L;
  })();
  /** A skin part of the way from one to another, for grounds that are changing. */
  J.blend = (a, b, t) => { const o = {}; for (const k in a) o[k] = Array.isArray(a[k]) && a[k].length === 3 ? a[k].map((v, i) => v + (b[k][i] - v) * t) : typeof a[k] === 'number' ? a[k] + (b[k] - a[k]) * t : b[k]; return o; };
  /** Contrast between two #rrggbb colours. */
  J.contrast = (a, b) => { const l = c => { const [r, g, v] = hex(c).map(x => x <= 0.03928 ? x / 12.92 : ((x + 0.055) / 1.055) ** 2.4); return 0.2126 * r + 0.7152 * g + 0.0722 * v; }, x = l(a), y = l(b); return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05); };
})();
