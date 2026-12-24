/* Draws the digits the Android app shows without WebGL, with the mockup's own painter: node design/app/figures.js <outdir>
   Writes PNGs and prints how far each digit moves the next one on, in parts of the size, for GelFigure.kt.
   Digits keep their own proportions (3.0 stretched them to 1.28 of their height); the picture has 0.03 to spare on every side. */
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), out = process.argv[2];
const SETS = [['alarms', 400, '0123456789:'], ['timer', 400, '0123456789:'], ['routine', 260, '0123456789/'], ['money', 260, '0123456789,.-o']];
const NAME = { ':': 'colon', '/': 'slash', ',': 'comma', '.': 'dot', '-': 'minus', o: 'hidden' };
(async () => {
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] }), page = await b.newPage();
  await page.goto('file://' + path.join(__dirname, '../alive/jelly.html')); await page.waitForTimeout(500);
  const res = await page.evaluate(sets => {
    const J = Jelly, K = Kit, r = J.radius(0), out = [], c = document.createElement('canvas'), P = new J.Painter(c), mid = { ':': y => y < 0.5 ? 0.335 : 0.715 };
    for (const [area, S, chars] of sets) for (const part of ['morning', 'night']) for (const ch of chars) {
      const g = J.glyph(ch, 0), q = Float32Array.from(g.pts), low = ',.'.includes(ch), T = 1, e = T - 1;
      // round things keep their shape and only move to where the stretched line has them
      for (let i = 1; i < q.length; i += 3) q[i] = low ? q[i] + e * (1 - 2 * r) : ch === ':' ? q[i] + e * (1 - 2 * r) * mid[ch](q[i]) : ch === 'o' || ch === '-' ? q[i] + e / 2 : r + (q[i] - r) * T;
      const pad = Math.ceil(S * 0.03), W = Math.ceil(g.adv * S + pad * 2), H = Math.ceil(S * (low ? 1.18 : 1)) + pad * 2;
      P.begin(W, H, 1); P.draw({ pts: q, fat: g.fat, r, m: [S, 0, 0, S], x: pad, y: pad, skin: J.look(area, part).gel, bubbles: J.bubbles(K.random(ch.charCodeAt(0) * 7 + 3)) }, 'body');
      out.push([area, part === 'night' ? 'night' : 'day', ch, g.adv, W, H, c.toDataURL('image/png')]);
    }
    return out;
  }, SETS);
  const adv = {}; for (const [area, part, ch, a, w, h, url] of res) { fs.writeFileSync(path.join(out, `ring_${area}_${part}_${NAME[ch] || ch}.png`), Buffer.from(url.split(',')[1], 'base64')); adv[ch] = +a.toFixed(4); }
  console.log(JSON.stringify(adv)); await b.close();
})();
