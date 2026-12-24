/* node shot.js <outdir> [--size 390x844,360x640] [--time morning,night] [--case empty,24h;many] [--steps file.js] [--dpr 1] [--flat] [--calm]
   Opens the app's Jelly page once for each size, time and case (; between cases, a comma joins several into one), takes home.png, then runs the steps:
   module.exports = async ({ page, snap, run, act, L, size, time, name }) => {...}. The clock is stepped by hand (run(ms)), so frames are exact without a graphics card.
   Prints every console error and failed request. --flat takes WebGL away. */
const { chromium } = require('playwright'), path = require('path'), fs = require('fs'), { serve, TIMES, ARGS } = require('./serve.js');
const arg = (k, d) => { const i = process.argv.indexOf('--' + k); return i < 0 ? d : (process.argv[i + 1] || '').startsWith('--') || process.argv[i + 1] === undefined ? true : process.argv[i + 1]; };
const out = process.argv[2], sizes = String(arg('size', '390x844')).split(','), times = String(arg('time', 'morning')).split(','), cases = String(arg('case', '')).split(';'), steps = arg('steps', '');
(async () => {
  fs.mkdirSync(out, { recursive: true }); const { srv, base } = await serve(), browser = await chromium.launch({ args: ARGS }); let bad = 0;
  for (const size of sizes) for (const time of times) for (const name of cases) {
    const [w, h] = size.split('x').map(Number), tag = `${size}-${time}${name ? '-' + name.replace(/,/g, '+') : ''}`;
    const ctx = await browser.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: +arg('dpr', 1), hasTouch: true, isMobile: true, reducedMotion: arg('calm', false) ? 'reduce' : 'no-preference' }), page = await ctx.newPage();
    page.on('console', m => { if (m.type() === 'error') { bad++; console.log(`[${tag}] console error: ${m.text()} ${m.location().url || ''}`); } });
    page.on('pageerror', e => { bad++; console.log(`[${tag}] page error: ${e.stack || e}`); });
    page.on('requestfailed', r => { bad++; console.log(`[${tag}] failed: ${r.url()} ${r.failure()?.errorText}`); });
    if (arg('flat', false)) await page.addInitScript(() => { const g = HTMLCanvasElement.prototype.getContext; HTMLCanvasElement.prototype.getContext = function (k, ...a) { return /webgl/.test(k) ? null : g.call(this, k, ...a); }; });
    await page.clock.install({ time: new Date(`2026-12-23T${TIMES[time] || time}:00`) });
    await page.goto(base + (name ? '?case=' + encodeURIComponent(name) : ''), { waitUntil: 'load' }); await page.evaluate(() => document.fonts.ready);
    const run = async ms => { await page.clock.runFor(ms); await page.waitForTimeout(Math.min(ms, 300)); };
    await run(1800);
    const snap = async n => { const f = path.join(out, `${tag}-${n}.png`); await page.screenshot({ path: f }); return f; };
    await snap('home');
    const L = (fn, ...a) => page.evaluate(([f, a]) => { const o = f.split('.').reduce((x, k) => x[k], window.Ledger); return typeof o === 'function' ? o(...a) : o; }, [fn, a]);
    const act = async (hook, wait = 900) => { await page.evaluate(k => { const l = [...document.querySelectorAll('.scene.on [data-do], #notice [data-do]')], b = l.find(e => e.dataset.do === k) || l.find(e => e.dataset.do.startsWith(k)); if (!b) throw new Error('no ' + k); b.scrollIntoView({ block: 'center', inline: 'center' }); b.click(); }, hook); await run(wait); };
    if (steps) try { await require(path.resolve(steps))({ page, snap, run, act, L, size, time, name, w, h }); } catch (e) { bad++; console.log(`[${tag}] steps stopped: ${e.message}`); await snap('stopped'); }
    await ctx.close();
  }
  await browser.close(); srv.close(); console.log(bad ? `${bad} problem(s)` : 'no errors');
})();
