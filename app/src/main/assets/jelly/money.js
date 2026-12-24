/* Jelly: money. Limits are upright tubes filling with gel, accounts are figures, and an expense is an amount that melts into its category. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, esc, make, hollow } = J, { clamp, Spring } = K, acts = J.acts;
  const m = v => L.fmt.masked(v), hid = () => L.money().hidden, fig = v => hid() ? 'oooo' : (v < 0 ? '-' : '') + L.fmt.num(v);
  let root, open = 0;

  J.scene('money', {
    area: 'money', notice: 'bottom',
    up(r) {
      root = r; r.innerHTML = `${J.head(`<button data-do="hide" class="round" aria-label="Hide amounts">${icon('eye')}</button>`)}<div class="roll">
        <div class="two up" style="--i:1"><button data-do="spend">${icon('plus')}<span>Expense</span></button><button data-do="income">${icon('plus')}<span>Money in</span></button></div>
        <div class="up" style="--i:2"><h2 class="perday"></h2><div class="bar1"><span class="lane"></span><i></i></div><p class="of"></p></div>
        <div class="limits up" style="--i:3"></div>
        <h2>Accounts</h2><div class="accounts"></div><h2>Coming up</h2><div class="due"></div><h2>Log</h2><div class="log"></div></div>`;
      J.dressHead(r); const [a, b] = r.querySelectorAll('.two button'); J.gummy(a, 'strong', { r: 28, bevel: 22, seed: 1 }); J.gummy(b, 'mild', { r: 28, bevel: 22, seed: 6 });
      J.holdable($('.hold', r), { run: () => A.runs.money, down: acts.home });
      const lane = $('.lane', r); J.dress(lane, { mode: 'hollow', r: 99, bevel: 10, skin: hollow });
    },
    enter() { open = 0; },
    show(r, d, enter) {
      const t = L.money(), eye = $('[data-do="hide"]', r); J.cap(r, `${m(t.free)} free`, `after ${m(t.coming)} coming up`); if (eye._h !== t.hidden) { eye._h = t.hidden; const s = $('svg', eye); s && s.remove(); eye.insertAdjacentHTML('beforeend', icon(t.hidden ? 'shut' : 'eye')); eye.setAttribute('aria-label', t.hidden ? 'Show amounts' : 'Hide amounts'); eye.setAttribute('aria-pressed', t.hidden); }
      $('.perday', r).textContent = `${m(t.perDay)} a day left`; $('.of', r).textContent = `${m(t.spent)} of ${m(t.limit)} spent, ${t.daysLeft} ${t.daysLeft === 1 ? 'day' : 'days'} to go in ${t.month}`; J.fitText($('.of', r), A.W - 40);
      month(t, enter); limits(t, enter); accounts(t); due(t); log(t);
    },
    place() { const [x, y, w, h, o] = J.headBox(root); return { money: [x, y - 2, w, h - 12, o] }; }
  });
  acts.hide = () => { L.toggleHidden(); J.sound?.melt?.(); };

  /* ---- the month: one long tube, with a mark where today is ---- */
  function month(t, enter) {
    const lane = $('.lane', root), w = lane.offsetWidth; if (!w) return; if (!root._month || root._month.w !== w) { root._month?.c.remove(); root._month = new J.Goo(lane, { w, h: 40, R: 15, pad: 24, k: 120, d: 9, skin: () => J.skinOn(L.money().all.over ? 'gel' : 'gel', L.money().all.over ? 'alarms' : 'money') }); enter = true; root._month.is = ''; }
    const g = root._month, len = (w - 40) * clamp(t.part, 0.01, 1), key = len.toFixed(1) + L.part; $('.bar1 i', root).style.left = clamp(t.monthPart * 100, 2, 98) + '%'; if (g.is === key) return; g.is = key; if (enter && !K.calm) g.aim((i, f) => [20 + len * 0.35 * f, 20, J.strand(len * 0.35, 28, 15), 0], true); g.aim((i, f) => [20 + len * f, 20, Math.max(J.strand(len, 28, 15), 1 / 28), 0]);
  }

  /* ---- limits: tubes that fill, bulge at the rim, and run over ---- */
  const TW = 54, TH = 116, R = 21, DR = 8.5;
  /** Aims the gel of an upright tube at a level: 1 is the rim. */
  function fill(g, part, jump) {
    const x = TW / 2, foot = TH - 5 - R, near = part >= 0.8, over = part > 1, top = Math.min(foot, 5 + R + (TH - 10 - 2 * R) * (1 - Math.min(part, 1)) - (over ? 9 : near ? 5 : 0)), len = foot - top, small = clamp(part / 0.22, 0.12, 1);
    g.aim((i, f) => {
      if (over && i > 19) { const j = (i - 20) / 7; return [x - 15 + 30 * j, 3 + 5 * (2 * j - 1) ** 2, 1.25 * J.strand(30, 8, R), 0]; } // the cap that hangs over the rim
      const n = over ? 20 : 28, q = i / (n - 1), y = foot - len * q, w = Math.max(J.strand(len, n, R), small / n), bulge = near && !over && q > 0.82 ? (i % 2 ? 1 : -1) * 6 : 0; return [x + bulge, y, w * (near && !over && q > 0.82 ? 1.25 : 1), 0];
    }, jump);
  }
  /** What runs down the outside of a tube that is over: a thin run with a heavy drop at its end. */
  function drip(g, on, more, jump) {
    const x = TW / 2, far = 46 + 26 * clamp(more * 4, 0, 1); g.aim((i, f) => { if (!on) return [x + 16, 10, 0.004, 0]; const y = 2 + far * Math.min(1, f * 1.28), side = x + 33.5 - 14 * Math.exp(-y / 7), end = f > 0.78; return [side + (end ? (i % 2 ? 1.6 : -1.6) : 0), y, J.strand(far * 1.28, 28, DR) * (end ? 1.9 : 0.72), 260 * f]; }, jump);
  }
  J.fillTube = fill;
  function limits(t, enter) {
    J.list($('.limits', root), t.limits, l => l.name, l => {
      const el = make(`<div class="limit"><span class="tube"></span><b>${esc(l.name)}</b><small></small></div>`), tube = $('.tube', el), of = () => J.skinOn('gel', el._over ? 'alarms' : 'money'); J.dress(tube, { mode: 'hollow', r: 27, bevel: 11, skin: hollow });
      el._drip = new J.Goo(null, { w: TW, h: TH, R: DR, pad: 34, k: 90, d: 11, skin: of });
      el._goo = new J.Goo(tube, { w: TW, h: TH, R, pad: 34, k: 150, d: 8.5, skin: of }); el._goo.under = el._drip; el._goo.bubbles = J.bubbles(K.random(l.name.length)); return el;
    }, (el, l) => {
      el._over = l.over; el.classList.toggle('over', l.over); el.classList.toggle('near', l.near); $('small', el).textContent = l.over ? `${m(-l.left)} over` : l.near ? `Only ${m(l.left)}` : `${m(l.left)} left`; el.setAttribute('aria-label', `${l.name}: ${m(l.spent)} of ${m(l.limit)}`);
      const key = l.part.toFixed(3) + L.part; if (el._is === key && !enter) return; if (enter && !K.calm) { fill(el._goo, 0.08, true); drip(el._drip, false, 0, true); } el._is = key; fill(el._goo, l.part); drip(el._drip, l.over, l.part - 1);
    });
  }

  /* ---- accounts, what is due, the log ---- */
  const accounts = t => J.list($('.accounts', root), t.accounts, a => a.id, a => make(`<div class="account"><span class="f"></span><b>${esc(a.name)}</b><small></small></div>`), (el, a) => { J.fig($('.f', el), fig(a.balance), 40, { w: (A.W - 90) / 3, max: 0.3 }); $('small', el).textContent = a.invested ? `${m(a.invested)} invested` : ''; el.setAttribute('aria-label', `${a.name}: ${m(a.balance)}`); });
  function due(t) {
    const stock = L.routine().buyCost, items = [...t.due.map(d => ({ k: 'd' + d.id, d })), ...t.bills.map(b => ({ k: 'b' + b.name, name: b.name, sub: b.text, v: b.amount })), ...(stock ? [{ k: 'stock', name: 'Things running low', sub: 'from your routine', v: stock }] : [])];
    J.list($('.due', root), items, x => x.k, x => {
      if (!x.d) return make(`<div class="row plainrow"><div class="name"><b>${esc(x.name)}</b><small>${esc(x.sub)}</small></div><strong></strong></div>`);
      const el = make(`<div class="sweet"><div class="wrap"><span class="twist l"></span><span class="twist r"></span><span class="candy"></span></div><div class="name"><b>${esc(x.d.name)} <u></u></b><small>${esc(x.d.text)}, from ${esc(x.d.account)}</small></div><div class="two"><button data-do="skip-due:${x.d.id}">Not now</button><button data-do="log-due:${x.d.id}">Paid</button></div></div>`);
      J.dress($('.candy', el), { kind: 'box', r: 99, bevel: 20, skin: () => J.skinOn('gel', 'money') }); for (const w of el.querySelectorAll('.twist')) J.dress(w, { kind: 'flower', bevel: 9, skin: () => J.skinOn('mild', 'money') }); const [a, b] = el.querySelectorAll('button'); J.gummy(a, 'mild', { r: 26, bevel: 20 }); J.gummy(b, 'strong', { r: 26, bevel: 20 }); return el;
    }, (el, x) => { if (x.d) $('u', el).textContent = m(x.d.amount); else $('strong', el).textContent = m(x.v); });
  }
  acts['log-due'] = id => { J.sound?.crackle?.(); L.logDue(+id); }; acts['skip-due'] = id => { L.skipDue(+id); };
  function log(t) {
    J.list($('.log', root), t.log.flatMap(d => [{ k: 'h' + d.d, d }, ...d.items.map(i => ({ k: i.id, i }))]), x => x.k, x => x.d ? make('<h3></h3>') : make(`<div class="entry"><button class="plain" data-do="entry:${x.i.id}"><span><b>${esc(x.i.title)}</b><small></small></span><strong></strong></button><button class="kill" data-do="delete-entry:${x.i.id}">Delete</button></div>`), (el, x) => {
      if (x.d) { el.innerHTML = `${esc(x.d.day)}${x.d.spent ? `<span>${m(x.d.spent)}</span>` : ''}`; return; } const i = x.i; $('small', el).textContent = [i.category && i.category !== i.title ? i.category : '', i.to ? `${i.account} to ${i.to}` : i.account, i.time].filter(Boolean).join(', '); $('strong', el).textContent = i.text; el.classList.toggle('open', open === i.id); $('.plain', el).setAttribute('aria-expanded', open === i.id); const k = $('.kill', el); k.inert = open !== i.id; if (open === i.id && !k._gel) J.gummy(k, 'strong', { r: 24, bevel: 17 });
    });
  }
  acts.entry = id => { open = open === +id ? 0 : +id; log(L.money()); J.redressAll($('.log', root)); if (open) J.sound?.touch(); }; acts['delete-entry'] = id => { open = 0; L.deleteEntry(+id); J.sound?.pop(0.5); };

  /* ---- spending: type, tap a category, done ---- */
  let sroot, amount = '', acc = 0, from = 'home', add = false, leaving = null; const cups = new Map(), KEYS = ['1', '2', '3', '4', '5', '6', '7', '8', '9', '00', '0', 'del'];
  acts.spend = (x, el) => enterSpend(false, el); acts.income = (x, el) => enterSpend(true, el);
  function enterSpend(more, el) { from = A.scene === 'money' ? 'money' : 'home'; add = more; amount = ''; acc = 0; A.runs.x.set('0', true); A.go('spend', el ? A.mid(el) : {}); J.sound?.open(); }
  const back = () => { leaving?.(); leaving = null; A.go(from, { x: A.W / 2, y: A.H * 0.3 }); };
  J.scene('spend', {
    area: 'money', notice: 'later', escape: back,
    up(r) {
      sroot = r; r.innerHTML = `<header class="bar"><button data-do="close" class="round" aria-label="Close">${icon('close')}</button><div class="total"></div><button data-do="account" class="acc" aria-label="Account"><span></span></button></header><div class="hold"></div><div class="chips quick up" style="--i:1"></div><div class="cups up" style="--i:2"></div><div class="keys up" style="--i:3"></div>`;
      J.gummy($('.round', r), 'mild', { r: 30, bevel: 19 }); J.gummy($('.acc', r), 'mild', { r: 26, bevel: 18 }); J.holdable($('.hold', r), { run: () => A.runs.x });
      const keys = $('.keys', r); KEYS.forEach((k, i) => { const b = make(`<button data-do="key:${k}" ${k === 'del' ? 'aria-label="Delete the last figure"' : ''}>${k === 'del' ? icon('del') : k}</button>`); keys.append(b); J.gummy(b, 'mild', { r: 24, bevel: 18, seed: i }); });
    },
    show(r, d, enter) {
      const t = L.money(); $('.acc span', r).textContent = t.accounts[acc].name; const names = add ? L.INCOME : L.CATS;
      J.list($('.cups', r), names, n => (add ? '+' : '') + n, n => {
        const b = make(`<button class="cup soft plain" data-do="${add ? 'tag' : 'cat'}:${n}"><span class="pan"><span class="fill"></span></span><b>${esc(n)}</b><small></small></button>`); J.dress(b, { mode: 'hollow', r: 24, bevel: 11, skin: hollow }); const f = $('.fill', b);
        J.dress(f, { r: 20, bevel: 15, seed: n.length, skin: () => { const l = A.look; return l._pour ||= { ...l.mild.gel, deep: J.blendHex(l.ground, l.hue, l.dark ? 0.5 : 0.5), body: J.blendHex(l.ground, l.hue, l.dark ? 0.62 : 0.34), glow: J.hex(K.mix(l.ground, l.dark ? l.hue : '#FFFFFF', l.dark ? 0.62 : 0.6)), lite: J.blendHex(l.ground, l.dark ? l.hue : '#FFFFFF', l.dark ? 0.8 : 0.7), wet: 0.1 }; } }); cups.set(n, { f, b, y: new Spring(0, 150, 7), t: new Spring(0, 90, 5) }); return b;
      }, (b, n) => { const c = t.categories.find(x => x.name === n), p = add ? 0.12 : c?.limit ? clamp(c.part, 0.06, 1.02) : c?.spent ? 0.3 : 0.1, k = cups.get(n); k.y.to = p; if (enter) { k.y.x = 0; k.y.v = 0; } $('small', b).textContent = add ? '' : c?.limit ? c.over ? `${m(-c.left)} over` : `${m(c.left)} left` : ''; });
      const q = add ? [] : t.quick; $('.quick', r).classList.toggle('none', add); J.list($('.quick', r), q, x => `${x.amount}${x.note}${x.category}`, x => { const b = make(`<button data-do="quick"><span>${esc(x.note || x.category)} <b></b></span></button>`); b._q = x; J.gummy(b, 'mild', { r: 24, bevel: 17 }); return b; }, (b, x) => { $('b', b).textContent = m(x.amount); }); type(true);
    },
    leave() { leaving?.(); leaving = null; },
    place() { const [x, y, w, h] = A.still($('.hold', sroot)), top = Math.min(h - 18, 176), [a, b, c, e] = A.still($('.total', sroot)); return { money: [a, b + 4, c, e - 8, { max: 0.3 }], x: [x + 6, y + (h - top) / 2, w - 12, top, { max: 0.7, tall: 1.2, skin: amount || A.runs.x.pours ? J.skinOn('gel', 'money') : J.skinOn('mild', 'money'), from: [A.W / 2 - 30, A.H * 0.4, 60, 40] }] }; },
    tick(dt) { let busy = false; for (const c of cups.values()) { c.y.step(dt); c.t.step(dt); if (!c.b.isConnected) continue; c.f.style.transform = `translateY(${((1 - c.y.x) * 100).toFixed(2)}%) rotate(${(c.t.x * 3).toFixed(2)}deg)`; if (!c.y.still || !c.t.still) busy = true; } return busy; }
  });
  J.blendHex = (a, b, t) => J.hex(K.mix(a, b, t));
  const value = () => +amount || 0, type = quiet => { const r = A.runs.x, now = amount ? L.fmt.num(value()) : '0'; if (r.pours && !amount) return; r.set(now); $('.quick', sroot).classList.toggle('used', !!amount); if (!quiet) A.place(); };
  acts.key = k => {
    if (leaving) { leaving(); leaving = null; amount = ''; } const r = A.runs.x, had = amount;
    if (k === 'del') amount = amount.slice(0, -1); else if ((amount + k).length <= 6) amount = (amount + k).replace(/^0+/, ''); if (had === amount) { r.knock(1.4); return; } type();
    const f = r.figs.slice(-1)[0]; if (k !== 'del' && f) { f.Y.x -= A.H * 0.12; f.Y.v = 700; f.kick(3); r.figs.slice(0, -1).forEach(g => g.kick(-1.2, -1)); J.sound?.key(+k || 0); } else { r.knock(1.6); J.sound?.pop(0.8); }
  };
  acts.account = () => { acc = (acc + 1) % L.money().accounts.length; $('.acc span', sroot).textContent = L.money().accounts[acc].name; J.redress($('.acc', sroot)); };
  acts.cat = (name, el) => save(name, el, ''); acts.tag = (name, el) => save(name, el, '');
  acts.quick = (x, el) => { const q = el._q; amount = String(q.amount); type(); save(q.category, cups.get(q.category)?.b, q.note); };
  function save(name, el, note) {
    const v = value(); if (!v) { A.runs.x.knock(5); K.buzz([10, 40, 10]); J.sound?.no?.(); return; } if (leaving) return;
    // the data changes now; the pour is only how it looks
    const run = A.runs.x, c = cups.get(name), mid = A.mid(el); if (run.pours) run.set('0', true); run.pour(mid.x, mid.y - el.offsetHeight * 0.32); amount = ''; leaving = J.later(() => { leaving = null; if (A.scene === 'spend') back(); }, K.calm ? 60 : 610);
    if (add) L.addMoney({ amount: v, tag: name, account: acc }); else L.spend({ amount: v, category: name, account: acc, note }); if (c) { c.y.kick(K.calm ? 0 : -1.4); J.later(() => { c.y.kick(4.2); c.t.kick((Math.random() - 0.5) * 26); J.squash(el, 13, 3); }, 230); } A.runs.money.knock(7); J.sound?.pour?.(0.6); K.buzz([8, 60, 14]);
  }
})();
