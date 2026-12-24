/* Draws the launcher icon with the mockup's own painter: node design/app/icon.js <outdir>. 432 px is 108 dp; launchers show the middle 72 dp or less. */
const { chromium } = require('playwright'), fs = require('fs'), path = require('path'), out = process.argv[2];
(async () => {
  fs.mkdirSync(out, { recursive: true });
  const b = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] }), page = await b.newPage();
  await page.goto('file://' + path.join(__dirname, '../alive/jelly.html')); await page.waitForTimeout(500);
  const res = await page.evaluate(() => {
    const J = Jelly, K = Kit, c = document.createElement('canvas'), P = new J.Painter(c), T = 1, S = 226, o = [];
    for (const parts of [['shade', 'body'], ['body']]) {
      const g = J.glyph('7', T), w = J.width('7', T) * S; P.begin(432, 432, 1);
      for (const part of parts) P.draw({ pts: g.pts, fat: g.fat, r: J.radius(T) * 1.12, m: [S, 0, 0, S], x: 216 - w / 2, y: 216 - S / 2, skin: J.look('alarms', 'morning').gel, bubbles: J.bubbles(K.random(5)) }, part);
      o.push(c.toDataURL('image/png'));
    }
    return o;
  });
  res.forEach((u, i) => fs.writeFileSync(path.join(out, i ? 'body.png' : 'icon.png'), Buffer.from(u.split(',')[1], 'base64'))); await b.close();
})();
