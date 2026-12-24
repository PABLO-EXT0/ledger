// node sheet.js out.png cols a.png b.png ...
const { chromium } = require('playwright'), fs = require('fs'), path = require('path');
(async () => { const [, , to, cols, ...pics] = process.argv, b = await chromium.launch(), p = await b.newPage({ viewport: { width: 1900, height: 400 } });
 await p.setContent(`<body style="margin:0;padding:6px;display:grid;grid-template-columns:repeat(${cols},1fr);gap:6px;background:#777;font:13px sans-serif;align-items:start">${pics.map(f => `<figure style="margin:0;background:#fff"><figcaption>${path.basename(f, '.png')}</figcaption><img style="width:100%;display:block" src="data:image/png;base64,${fs.readFileSync(f).toString('base64')}"></figure>`).join('')}</body>`);
 await p.screenshot({ path: to, fullPage: true }); await b.close(); })();
