/* node shot.js <page.html> <outdir> [--size 390x844,360x640] [--time morning,night] [--steps file.js] [--dpr 1] [--real] [--dark]
   Opens the page once for each size and time, waits, takes home.png, then runs the steps: module.exports = async ({ page, snap, run, L, size, time }) => {...}
   The page's clock is stepped by hand (run(ms) moves it on, so frames are exact even without a graphics card); --real lets it run by itself.
   Prints every console error and failed request. */
const { chromium } = require('playwright'), path = require('path'), fs = require('fs'), http = require('http');
const arg = (k, d) => { const i = process.argv.indexOf('--' + k); return i < 0 ? d : (process.argv[i + 1] || '').startsWith('--') || process.argv[i + 1] === undefined ? true : process.argv[i + 1]; };
const [, , file, out] = process.argv, sizes = String(arg('size', '390x844')).split(','), times = String(arg('time', 'morning')).split(','), steps = arg('steps', ''), real = !!arg('real', false);
(async () => {
  fs.mkdirSync(out, { recursive: true });
  const root = path.dirname(path.resolve(file)), TYPE = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.svg': 'image/svg+xml', '.png': 'image/png', '.json': 'application/json', '.woff2': 'font/woff2' };
  const srv = http.createServer((q, r) => { const f = path.join(root, decodeURIComponent(q.url.split('?')[0])); fs.readFile(f, (e, b) => { if (e) { r.writeHead(404); r.end(); } else { r.writeHead(200, { 'content-type': (TYPE[path.extname(f)] || 'application/octet-stream') + ';charset=utf-8', 'cache-control': 'no-store' }); r.end(b); } }); });
  await new Promise(ok => srv.listen(0, '127.0.0.1', ok));
  const base = `http://127.0.0.1:${srv.address().port}/`, browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--autoplay-policy=no-user-gesture-required'] });
  let bad = 0;
  for (const size of sizes) for (const time of times) {
    const [w, h] = size.split('x').map(Number), tag = `${size}-${time}`;
    const ctx = await browser.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: +arg('dpr', 1), hasTouch: true, isMobile: w < 700, colorScheme: arg('dark', false) ? 'dark' : 'light' });
    const page = await ctx.newPage();
    page.on('console', m => { if (m.type() === 'error') { bad++; console.log(`[${tag}] console error: ${m.text()} ${m.location().url || ''}`); } });
    page.on('pageerror', e => { bad++; console.log(`[${tag}] page error: ${e.stack || e}`); });
    page.on('requestfailed', r => console.log(`[${tag}] failed: ${r.url()} ${r.failure()?.errorText}`));
    if (!real) await page.clock.install({ time: new Date('2026-12-23T14:20:00') });
    await page.goto(base + path.basename(file), { waitUntil: 'load' });
    await page.evaluate(() => document.fonts.ready);
    const run = async ms => { if (real) await page.waitForTimeout(ms); else { await page.clock.runFor(ms); await page.waitForTimeout(Math.min(ms, 400)); } };
    await run(300);
    await page.evaluate(t => window.Ledger?.demo.time(t), time);
    await run(1500);
    const snap = async n => { const f = path.join(out, `${tag}-${n}.png`); await page.screenshot({ path: f }); console.log(f); return f; };
    await snap('home');
    const L = (fn, ...a) => page.evaluate(([f, a]) => { const o = f.split('.').reduce((x, k) => x[k], window.Ledger); return typeof o === 'function' ? o(...a) : o; }, [fn, a]);
    if (steps) try { await require(path.resolve(steps))({ page, snap, run, L, size, time, w, h }); } catch (e) { bad++; console.log(`[${tag}] steps stopped: ${e.message}`); await snap('stopped'); }
    await ctx.close();
  }
  await browser.close(); srv.close(); console.log(bad ? `${bad} problem(s)` : 'no errors');
})();
