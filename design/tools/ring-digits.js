// draws the ringing digits with the mockup's own painter: node render.js <outdir>
module.exports = async ({ page, time }) => {
  const fs = require('fs'), out = '/tmp/nring/png'; fs.mkdirSync(out, { recursive: true });
  const info = await page.evaluate(() => { const J = Jelly, o = {}; for (const s of ['00:00', '12:00', '7:20', '88:88', '11:11']) o[s] = [J.width(s, 0), J.width(s, .3), J.width(s, 1)]; return [o, J.radius(0), J.radius(1), J.N]; });
  console.log(JSON.stringify(info));
  const T = 0, S = 400;
  const res = await page.evaluate(([T, S]) => {
    const J = Jelly, K = Kit, r = J.radius(T), out = [];
    const c = document.createElement('canvas'), P = new J.Painter(c);
    for (const area of ['alarms', 'timer']) for (const part of ['morning', 'night']) for (const ch of '0123456789:') {
      const g = { ...J.glyph(ch, T) }; { const q = Float32Array.from(g.pts); if (ch !== ':' ) for (let i = 1; i < q.length; i += 3) q[i] = r + (q[i] - r) * 1.28; else for (let i = 1; i < q.length; i += 3) q[i] += 0.8 * 0.28 * (q[i] < .5 ? .335 : .715); g.pts = q; }
      const pad = Math.ceil(S * 0.03), adv = g.adv * S, W = Math.ceil(adv + pad * 2), H = Math.ceil(S * 1.224) + pad * 2;
      P.begin(W, H, 1); const rnd = K.random(ch.charCodeAt(0) * 7 + 3);
      P.draw({ pts: g.pts, fat: g.fat, r, m: [S, 0, 0, S], x: pad, y: pad, skin: J.look(area, part).gel, bubbles: J.bubbles(rnd) }, 'body');
      out.push([area + '_' + part + '_' + (ch === ':' ? 'colon' : ch), g.adv, W, H, c.toDataURL('image/png')]);
    }
    return out;
  }, [T, S]);
  const adv = {}; for (const [n, a, w, h, url] of res) { fs.writeFileSync(`${out}/${n}.png`, Buffer.from(url.split(',')[1], 'base64')); adv[n.split('_')[2]] = [a, w, h]; }
  console.log(JSON.stringify(adv));
};
