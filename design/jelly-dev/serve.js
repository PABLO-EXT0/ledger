/* Serves the real page out of the app's assets, with the stand-in for LedgerApp put in before its own scripts. For shot.js and walk.js, or by hand:
   node serve.js  and open http://127.0.0.1:8123/index.html?case=empty,24h */
const http = require('http'), fs = require('fs'), path = require('path');
const HERE = __dirname, ASSETS = path.join(HERE, '../../app/src/main/assets/jelly'), CORE = path.join(HERE, '../alive/core.js');
const TYPE = { '.html': 'text/html;charset=utf-8', '.js': 'text/javascript;charset=utf-8', '.css': 'text/css;charset=utf-8', '.woff2': 'font/woff2' };
exports.TIMES = { morning: '07:05', afternoon: '14:20', evening: '19:35', night: '22:40' };
exports.serve = port => new Promise(ok => {
  const srv = http.createServer((q, r) => {
    const name = decodeURIComponent(q.url.split('?')[0]).slice(1) || 'index.html', f = name === 'dev/core.js' ? CORE : name === 'dev/stand-in.js' ? path.join(HERE, 'stand-in.js') : path.join(ASSETS, path.normalize('/' + name));
    fs.readFile(f, (e, b) => {
      if (e) { r.writeHead(404); return r.end(); }
      if (name === 'index.html') b = Buffer.from(String(b).replace('<script src="app.js">', '<script src="dev/core.js"></script>\n<script src="dev/stand-in.js"></script>\n<script src="app.js">'));
      r.writeHead(200, { 'content-type': TYPE[path.extname(f)] || 'application/octet-stream', 'cache-control': 'no-store' }); r.end(b);
    });
  });
  srv.listen(port || 0, '127.0.0.1', () => ok({ srv, base: `http://127.0.0.1:${srv.address().port}/index.html` }));
});
exports.ARGS = ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--autoplay-policy=no-user-gesture-required'];
if (require.main === module) exports.serve(8123).then(({ base }) => console.log(base));
