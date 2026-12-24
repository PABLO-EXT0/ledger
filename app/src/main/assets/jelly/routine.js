/* Jelly: the routine. A sweet box for each part of the day with a mould for every step, a jar with one candy a day, and what runs low. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, make } = J, { clamp, Spring } = K, acts = J.acts;
  // every product keeps its shape: the family of eight, dealt out by its number
  const ANY = ['drop', 'flower', 'bean', 'star', 'ring', 'box', 'moon', 'heart'], kindOf = s => ANY[Math.abs(s.pid || s.id || 0) % ANY.length], SIZE = 60;
  const hollow = () => { const l = A.look; return l._tray ||= { ...l.gel, shade: l.hollow.shade, lite: l.hollow.lite }; }; J.hollow = hollow;
  let root; const cells = new Map();

  J.scene('routine', {
    area: 'routine', notice: 'bottom', say: 'Routine',
    up(r) {
      root = r; r.innerHTML = `${J.head()}<div class="roll"><div class="none"><span class="moulds"></span><b></b><p></p><button data-do="page:product/0">${icon('plus')}<span>Add a step</span></button></div><div class="boxes"></div><p class="hint">Hold a step to see more</p>
        <div class="streak up" style="--i:4"><div class="jar soft" aria-hidden="true"></div><div class="say"><span class="n"></span><b></b><p></p></div></div>
        ${J.title('Last 28 days', 'history', 'History', 'month-h')}<div class="month" role="img"></div>${J.title('Running low', 'shopping', 'Shopping', 'low-h')}<div class="low"></div>${J.rest('routine')}</div>`;
      J.dress($('.none', r), { mode: 'hollow', r: 34, bevel: 13, skin: hollow }); J.gummy($('.none button', r), 'strong', { r: 28, bevel: 21, seed: 3 }); J.gummy($('.allopt', r), 'mild', { r: 28, bevel: 21, seed: 8 });
      for (const [i, kind] of ['drop', 'flower', 'star'].entries()) { const p = make('<span class="pit"></span>'); $('.moulds', r).append(p); J.dress(p, { kind, mode: i ? 'hollow' : 'gel', bevel: i ? 9 : SIZE * 0.29, skin: i ? hollow : () => J.skinOn('gel', 'routine') }); }
      J.dressHead(r); J.holdable($('.hold', r), { run: () => A.runs.routine, down: acts.home }); jar.up($('.jar', r)); J.dress($('.month', r), { mode: 'hollow', r: 30, bevel: 11, skin: hollow });
    },
    show(r, d, enter) {
      const t = L.routine(); const none = !t.steps.length, bare = none && !t.stock.length; J.cap(r, t.next ? t.next.name : t.due ? 'All done' : bare ? 'No steps yet' : 'A free day', t.next ? `next, ${t.left === 1 ? 'the last one' : `${t.left} to go`}` : t.due ? 'for today' : bare ? '' : 'nothing is due', 'routine');
      $('.none', r).hidden = !none; $('.hint', r).hidden = none; $('.streak', r).hidden = $('.month', r).hidden = $('.month-h', r).hidden = bare; if (none) { $('.none b', r).textContent = bare ? 'Your daily steps live here' : 'No steps today'; $('.none p', r).textContent = bare ? 'Skin care, supplements, anything you do every day. Tick them off as you go.' : 'The next ones come on another day.'; $('.none button', r).hidden = !bare; }
      J.list($('.boxes', r), t.slots, s => s.id, (s, i) => { const b = make(`<section class="box up" style="--i:${i + 1}"><header><h2></h2><span class="k"></span><button data-do="slot-done:${s.id}">All done</button></header><div class="cells"></div></section>`); J.dress(b, { mode: 'hollow', r: 34, bevel: 13, skin: hollow }); J.gummy($('button', b), 'mild', { r: 24, bevel: 17 }); return b; }, (el, s) => box(el, s, enter));
      if (!bare) { streak(t); month(t.history); } low(t);
    },
    place() { return { routine: J.headBox(root) }; },
    tick(dt) { let busy = false; for (const c of cells.values()) if (c.on && run(c, dt)) busy = true; if (jar.on) jar.step(dt); return busy; }
  });

  /* ---- a box and its moulds ---- */
  function box(el, s, enter) {
    const all = s.done === s.due; J.text($('h2', el), s.name); $('.k', el).textContent = s.due ? `${s.done} of ${s.due}` : 'if you like'; const b = $('[data-do^="slot-done"]', el); b.classList.toggle('gone', all); b.disabled = all; b.setAttribute('aria-label', `${s.name} all done`);
    J.list($('.cells', el), s.steps, x => x.key, x => {
      const c = make(`<div class="cell"><button class="mould plain" data-do="tick:${x.key}"><span class="pit"></span><span class="piece"></span><span class="nm"><b></b><i></i></span></button>${x.timer ? `<button class="go plain" data-do="step-timer:${x.key}">${icon('play')}${L.fmt.length(x.timer)}</button>` : ''}</div>`), kind = kindOf(x), o = kind === 'box' ? { r: 15 } : {};
      J.dress($('.pit', c), { kind, mode: 'hollow', bevel: 9, skin: hollow, ...o }); J.dress($('.piece', c), { kind, bevel: SIZE * 0.29, skin: () => J.skinOn('gel', 'routine'), seed: x.pid % 9, ...o });
      cells.set(x.key, { el: $('.piece', c), y: new Spring(0, 420, 21), s: new Spring(1, 340, 11), a: 0, t: new Spring(0, 260, 9), is: null, on: true }); holdMould($('.mould', c), x.key); return c;
    }, (c, x) => {
      const p = cells.get(x.key), done = x.state === 'done', out = x.state === 'skip', m = $('.mould', c); J.text($('.nm b', c), x.name); const go = $('.go', c); if (go) go.setAttribute('aria-label', `Start ${L.fmt.length(x.timer)}, ${x.name}`); $('.nm', c).classList.toggle('tight', /\S{11}/.test(x.name)); $('.nm i', c).textContent = out ? 'skipped' : x.optional ? 'if you like' : ''; c.classList.toggle('out', out); m.setAttribute('aria-pressed', done); m.setAttribute('aria-label', `${x.name}, ${done ? 'done' : out ? 'skipped' : 'to do'}`); c.classList.toggle('done', done); if (p.is === done && !enter) return; const first = p.is === null || enter; p.is = done; p.on = true;
      if (first || K.calm) { p.y.set(0); p.s.set(done ? 1 : 0); p.a = done ? 1 : 0; p.t.set(0); run(p, 0.001); }
      else if (done) { const wait = p.wait || 0; p.wait = 0; p.y.x = -74; p.y.v = 500; p.y.to = 0; p.s.x = 0.86; p.s.to = 1; p.s.v = 0; p.a = 1; p.hit = false; p.t.kick((Math.random() - 0.5) * 9); p.hold = wait; }
      else { p.y.x = 0; p.y.to = -46; p.y.v = -300; p.s.x = 1; p.s.to = 0; p.a = 1; p.t.kick(5); J.sound?.pop(0.7); }
    });
  }
  function run(p, dt) {
    if (p.hold > 0) { p.hold -= dt; p.el.style.opacity = 0; return true; }
    p.y.step(dt); p.s.step(dt); p.t.step(dt); const land = p.is && !p.hit && p.y.x > -3;
    if (land) { p.hit = true; p.s.x = 1; p.s.v = 0; p.s.kick(-5.5); J.sound?.plop(0.75 + Math.random() * 0.3); K.buzz(9); }
    const q = p.s.x - 1, flat = p.is && p.hit !== false ? q : 0, s = p.is ? (p.hit === false ? 1 : 1) : clamp(p.s.x, 0, 1.2); // set pieces squash, taken ones shrink
    p.el.style.transform = `translateY(${p.y.x.toFixed(2)}px) rotate(${(p.t.x * 5).toFixed(2)}deg) scale(${(s * (1 - flat * 0.7)).toFixed(4)},${(s * (1 + flat)).toFixed(4)})`; p.el.style.opacity = p.is ? 1 : p.a * clamp(p.s.x * 2.2, 0, 1);
    const moving = !(p.y.still && p.s.still && p.t.still); if (!moving) { p.on = false; if (!p.is) p.el.style.opacity = 0; } return moving;
  }
  /* a mould that is held opens the step: what it is, what is left, and what else can be done with it */
  let held = '';
  function holdMould(el, key) { let t = 0; const off = () => { clearTimeout(t); t = 0; }; el.addEventListener('pointerdown', e => { off(); const x = e.clientX, y = e.clientY; t = setTimeout(() => { t = 0; held = key; K.buzz(12); step(key, el); }, 420); const mv = q => { if (Math.hypot(q.clientX - x, q.clientY - y) > 10) off(); }; el.addEventListener('pointermove', mv); const end = () => { off(); el.removeEventListener('pointermove', mv); removeEventListener('pointerup', end); removeEventListener('pointercancel', end); setTimeout(() => { held = ''; }, 60); }; addEventListener('pointerup', end); addEventListener('pointercancel', end); }); }
  acts.tick = key => { if (held !== key) L.tick(key); };
  let skey = '', proot; const stepNow = () => L.routine().steps.find(x => x.key === skey);
  function step(key, el) { skey = key; A.go('step', el ? A.mid(el) : {}); J.sound?.open(); }
  J.scene('step', {
    area: 'routine', notice: 'bottom', say: 'Step', escape: () => A.go('routine'),
    up(r) {
      proot = r; r.innerHTML = `<header class="bar"><button data-do="close" class="round" aria-label="Close">${icon('close')}</button><div><h2></h2><p></p></div><i class="round"></i></header><div class="roll"><div class="big soft"><span class="pit"></span><span class="piece"></span></div><p class="note1"></p><div class="two"><button data-do="step-skip"><span></span></button><button data-do="step-tick"><span></span></button></div><div class="two"><button data-do="step-go">${icon('play')}<span></span></button></div><button class="allopt">All about it</button></div>`;
      J.gummy($('.round', r), 'mild', { r: 30, bevel: 19 }); for (const [k, w, s] of [['step-skip', 'mild', 2], ['step-tick', 'strong', 5], ['step-go', 'mild', 6]]) J.gummy($(`[data-do="${k}"]`, r), w, { r: 28, bevel: 22, seed: s }); J.gummy($('.allopt', r), 'mild', { r: 28, bevel: 21, seed: 8 });
    },
    show(r, d, enter) {
      const x = stepNow(); if (!x) { if (A.scene === 'step') A.go('routine'); return; } const s = L.routine().stock.find(q => q.id === x.pid), done = x.state === 'done', kind = kindOf(x), pit = $('.pit', r), piece = $('.piece', r); J.text($('h2', r), x.name); $('.bar p', r).textContent = [x.slotName, x.optional ? 'if you like' : '', s && s.left != null ? `${J.days(s.left)} left` : ''].filter(Boolean).join(', '); J.text($('.note1', r), x.note || ''); $('.note1', r).hidden = !x.note;
      if (pit._kind !== kind || enter) { pit._kind = kind; J.dress(pit, { kind, mode: 'hollow', bevel: 20, r: 40, skin: hollow }); J.dress(piece, { kind, bevel: 44, r: 40, seed: x.pid % 9, skin: () => J.skinOn('gel', 'routine') }); } if (piece._in !== done) { piece._in = done; piece.classList.toggle('here', done); if (!enter) J.squash($('.big', r), done ? 14 : -6); }
      $('[data-do="step-tick"] span', r).textContent = done ? 'Take it back' : 'Done'; $('[data-do="step-skip"] span', r).textContent = x.state === 'skip' ? 'Bring back' : 'Skip today'; const g = $('[data-do="step-go"]', r); g.hidden = !x.timer; $('span', g).textContent = x.timer ? `Start ${L.fmt.length(x.timer)}` : ''; $('.allopt', r).dataset.do = 'page:product/' + x.pid;
    },
    place: () => ({})
  });
  acts['step-tick'] = () => { const x = stepNow(); if (!x) return; const was = x.state; if (L.tick(skey) && was !== 'done') { J.sound?.plop(0.9); K.buzz(9); } };
  acts['step-skip'] = () => { if (stepNow()) L.skipStep(skey); }; acts['step-go'] = () => acts['step-timer'](skey);
  acts['slot-done'] = id => { const s = L.routine().slots.find(x => x.id === id); let n = 0; for (const x of s.steps) if (x.state === 'todo' && !x.optional) { const p = cells.get(x.key); if (p) p.wait = 0.09 * n++; } L.slotDone(id); };
  acts['step-timer'] = key => { const x = L.routine().steps.find(y => y.key === key); if (x) { if (!L.startTimer(x.timer, x.name)) return; J.sound?.land(); A.setFront('timer'); J.later(() => A.go('timer', { x: A.W / 2, y: A.H * 0.8 }), K.calm ? 0 : 120); } };

  /* ---- the jar: one candy a day in a real little heap ---- */
  const COL = ['routine', 'alarms', 'timer', 'money'];
  const jar = {
    on: false, list: [], W: 148, H: 158, count: 0,
    up(el) {
      this.el = el; const back = document.createElement('span'); back.className = 'glass'; el.append(back); J.dress(back, { mode: 'hollow', r: 44, bevel: 14, skin: hollow }); this.heap = document.createElement('span'); this.heap.className = 'heap'; el.append(this.heap);
      const lid = document.createElement('span'); lid.className = 'glass'; el.append(lid); J.dress(lid, { mode: 'skin', r: 44, bevel: 15, skin: () => J.skinOn('mild', 'routine') });
      K.drag(el, { axis: 'x', down: q => { this.push(q.x, q.y, 0, -260); J.sound?.rattle?.(); }, move: q => this.push(q.x, q.y, q.vx * 0.5, q.vy * 0.4) });
    },
    fill(days) {
      const n = Math.min(days, 52);
      if (n === this.count && this.part === L.part) return; const fresh = this.count === 0 || n < this.count; this.count = n; this.part = L.part;
      if (fresh || this.list.length > n) { this.list = []; this.heap.replaceChildren(); }
      const rnd = K.random(9 + n), many = n > 40 ? 7.6 : n > 26 ? 9 : n > 16 ? 12 : 15;
      for (let i = this.list.length; i < n; i++) { const e = document.createElement('span'), r = many + rnd() * 2.5, kind = i % 5 === 3 ? 'heart' : i % 7 === 5 ? 'star' : 'box'; e.style.cssText = `width:${r * 2}px;height:${r * 2}px`; this.heap.append(e); J.dress(e, { kind, bevel: r * 0.8, r: 99, skin: () => J.skinOn('gel', COL[(i * 7 + (i >> 2)) % 4]), seed: i }); this.list.push({ e, r, x: 30 + rnd() * 88, y: 100 - i * 14, ox: 0, oy: 0, a: rnd() * 6 }); const c = this.list.slice(-1)[0]; c.ox = c.x; c.oy = c.y; }
      for (let i = 0; i < 160; i++) this.sim(1 / 60); this.draw(); this.on = false;
    },
    push(x, y, vx, vy) { for (const c of this.list) { const d = Math.hypot(c.x - x, c.y - y); if (d < 46) { const k = (1 - d / 46) / 60; c.ox -= vx * k + (c.x - x) * k * 5; c.oy -= vy * k * 1.4 + (c.y - y) * k * 5; } } this.on = true; this.calm = 0; },
    sim(h) {
      const l = this.list, W = this.W, Hh = this.H; let most = 0;
      for (const c of l) { const vx = (c.x - c.ox) * 0.985, vy = (c.y - c.oy) * 0.985; c.ox = c.x; c.oy = c.y; c.x += clamp(vx, -9, 9); c.y += clamp(vy, -9, 9) + 1500 * h * h; }
      for (let k = 0; k < 5; k++) {
        for (let i = 0; i < l.length; i++) for (let j = i + 1; j < l.length; j++) { const a = l[i], b = l[j], dx = b.x - a.x, dy = b.y - a.y, d = Math.hypot(dx, dy) || 0.01, o = (a.r + b.r) * 0.94 - d; if (o > 0) { const u = dx / d * o * 0.45, v = dy / d * o * 0.45; a.x -= u; a.y -= v; b.x += u; b.y += v; } }
        for (const c of l) { const m = 9, R = 38; c.x = clamp(c.x, m + c.r, W - m - c.r); c.y = Math.min(c.y, Hh - m - c.r); if (c.y > Hh - m - R) { const cx = c.x < W / 2 ? m + R : W - m - R; if (Math.abs(c.x - W / 2) > W / 2 - m - R) { const dx = c.x - cx, dy = c.y - (Hh - m - R), d = Math.hypot(dx, dy), q = R - c.r; if (d > q) { c.x = cx + dx / d * q; c.y = Hh - m - R + dy / d * q; } } } }
      }
      for (const c of l) { c.a += (c.x - c.ox) / c.r; most = Math.max(most, Math.abs(c.x - c.ox) + Math.abs(c.y - c.oy)); } return most;
    },
    draw() { for (const c of this.list) c.e.style.transform = `translate(${(c.x - c.r).toFixed(2)}px,${(c.y - c.r).toFixed(2)}px) rotate(${(Math.sin(c.a) * 20).toFixed(1)}deg)`; },
    step(dt) { const m = this.sim(Math.min(dt, 1 / 50)); this.draw(); this.calm = m < 0.06 ? (this.calm || 0) + dt : 0; if (this.calm > 0.4) this.on = false; }
  };
  function streak(t) { const s = $('.say', root); J.fig($('.n', s), String(t.streak), 66, { max: 0.6 }); $('b', s).textContent = t.streak === 1 ? 'day in a row' : 'days in a row'; $('p', s).textContent = t.left ? (t.streak ? 'Finish today and one more drops in.' : 'Finish today and the first one drops in.') : t.due ? 'Today is in the jar.' : 'Nothing is due today.'; jar.fill(t.streak); }

  /* ---- 28 days: whole, bitten, or an empty hollow ---- */
  function month(h) {
    const m = $('.month', root), full = h.filter(d => d.mark === 'full').length; m.setAttribute('aria-label', `${full} of the last ${h.length} days complete`); J.list(m, [...h.slice(0, 7).map((d, i) => ({ k: 'h' + i, t: String(d.day || ' ')[0] })), ...h.map(d => ({ k: d.d, d }))], x => x.k, x => x.t ? make(`<em>${x.t}</em>`) : make('<span class="day"></span>'), (el, x) => {
      if (x.t || el._m === x.d.mark + x.d.done + L.part) return; el._m = x.d.mark + x.d.done + L.part; const { mark, done, due } = x.d, full = mark === 'full', part = mark === 'part' || (mark === 'today' && done); el.classList.toggle('off', !due); el.classList.toggle('today', mark === 'today');
      if (el._gel) { el._gel.remove(); el._gel = el._drawn = null; } J.dress(el, full ? { kind: 'box', r: 99, bevel: 11, seed: x.d.d % 7, skin: () => J.skinOn('gel', 'routine') } : part ? { kind: 'moon', bevel: 7, skin: () => J.skinOn('gel', 'routine') } : { kind: 'box', r: 99, mode: 'hollow', bevel: 7, skin: hollow });
    });
  }

  /* ---- what runs low: a tube with a little left in it ---- */
  function low(t) {
    const list = t.buy; $('.low-h', root).hidden = !list.length;
    J.list($('.low', root), list, x => x.id, x => {
      const el = make(`<div class="row"><span class="tube"></span><button class="name plain" data-do="page:product/${x.id}"><b><span></span></b><small></small></button><button data-do="bought:${x.id}">Bought</button></div>`), tube = $('.tube', el);
      J.dress(tube, { mode: 'hollow', r: 99, bevel: 9, skin: hollow }); J.gummy($('[data-do^="bought"]', el), 'strong', { r: 26, bevel: 19, seed: x.id % 9 }); el._goo = new J.Goo(tube, { w: 84, h: 34, R: 12, pad: 12, k: 150, d: 9, skin: () => J.skinOn('gel', 'routine') }); return el;
    }, (el, x) => { J.text($('b span', el), x.name); $('small', el).textContent = x.left == null ? 'Not opened yet' : x.left ? `${J.days(x.left)} left` : 'Used up'; $('[data-do^="bought"]', el).setAttribute('aria-label', `${x.name} bought`); const mark = `${x.left}${x.part}${L.part}`; if (el._l === mark) return; el._l = mark; const len = 60 * clamp(x.part || 0, 0.02, 1); el._goo.aim((i, f) => [16 + len * f, 17, Math.max(J.strand(len, 28, 12), 1 / 28), 0]); });
  }
  acts.bought = J.once(id => { J.sound?.pour?.(0.4); L.buy(+id); });
})();
