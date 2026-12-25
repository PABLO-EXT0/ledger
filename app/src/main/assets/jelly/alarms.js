/* Jelly: alarms. Today as drops on a string, groups with gel switches, a group's own times, and a time that is set by pulling its figures. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, L = window.Ledger, A = J.app, { $, icon, make } = J, { clamp, Spring } = K, acts = J.acts;

  /* ---- the head every area shares: back, the number, one more button, a line of words ---- */
  J.head = (right = '') => `<header class="head"><button data-do="home" class="round" aria-label="Back to the start">${icon('down')}</button><div class="hold" role="img"></div>${right || '<i class="round"></i>'}<p class="cap"></p></header>`;
  J.dressHead = r => { for (const b of r.querySelectorAll('.head button.round')) J.gummy(b, 'mild', { r: 30, bevel: 19 }); };
  J.cap = (r, bold, line, area) => { const c = $('.cap', r); if (!c.firstChild) c.append(make('<b></b>'), make('<span></span>')); const key = [bold, line, A.cut].join('|'); if (c._t !== key) { c._t = key; J.text(c.firstChild, bold); J.text(c.lastChild, line); c.classList.add('measure'); J.fitText(c, 0.8); c.classList.remove('measure'); } $('.hold', r).setAttribute('aria-label', J.spoken(area)); };
  /** The last row of an area: the page of the app that has everything. */
  J.rest = area => `<button data-do="page:full/${area}" class="allopt">All options</button>`;
  /** A headline with a way to the page where its things are set up. */
  J.title = (text, route, link, cls = '') => `<div class="ttl ${cls}"><h2>${text}</h2>${route ? `<button class="link plain" data-do="page:${route}" aria-label="${text}, ${link.toLowerCase()}"><span>${link}</span>${icon('right')}</button>` : ''}</div>`;
  /** A number that can be poked and pulled. o: run(), down(), up(), left(), right(), tap(q). */
  J.holdable = (el, o) => {
    let gone = false; const at = q => { const [x, y] = A.rect(el); return [x + q.x, y + q.y]; };
    K.drag(el, {
      down(q) { gone = false; o.run().grab(...at(q)); J.sound?.touch(); K.buzz(5); }, tap: o.tap,
      move(q) { if (gone) return; o.run().pull(...at(q)); const go = f => { gone = true; o.run().letGo(q.vx, q.vy); f(); }; if (o.up && q.dy < -90 && -q.dy > Math.abs(q.dx)) go(o.up); else if (o.down && q.dy > 90 && q.dy > Math.abs(q.dx)) go(o.down); },
      up(q) { if (gone) return; o.run().letGo(q.vx, q.vy); J.sound?.release(Math.hypot(q.dx, q.dy)); if (o.down && q.moved && q.vy > 650 && q.dy > 26) o.down(); }
    });
  };
  J.headBox = (r, o = {}) => { const [x, y, w, h] = A.still($('.hold', r)); return [x, y + 4, w, h - 8, { max: 0.55, tall: 1, ...o }]; };

  /** While a name is typed the low screen over the keyboard shows only what is needed. */
  const typing = J.typing = i => { const on = v => () => $('#app').classList.toggle('typing', v); i.addEventListener('focus', on(true)); i.addEventListener('blur', on(false)); };

  /* ---- alarms ---- */
  let root, picked = null; const beads = new Map();
  const dayOf = f => f ? new Date(f.ms) : null;
  const front = () => { const a = L.alarms(), p = picked && a.today.find(r => r.key === picked && !r.past && !r.skipped); if (!p) picked = null; return p || a.next; };

  /* ---- the week, at the very top: today sits in a ring of jelly ---- */
  /** shown: the day of the alarm the large number speaks of, marked thinly when it is another day of this week. */
  function week(shown) {
    const box = $('.week', root), now = new Date(), mon = new Date(now.getFullYear(), now.getMonth(), now.getDate() - (now.getDay() + 6) % 7);
    const days = Array.from({ length: 7 }, (_, i) => new Date(mon.getFullYear(), mon.getMonth(), mon.getDate() + i));
    J.list(box, days, d => d.getDay(), () => make('<span><small></small><b></b></span>'), (el, d) => {
      J.text($('small', el), d.toLocaleDateString('en-GB', { weekday: 'short' })); J.text($('b', el), String(d.getDate()));
      const today = d.toDateString() === now.toDateString(); el.classList.toggle('today', today); el.classList.toggle('shown', !today && !!shown && d.toDateString() === shown.toDateString());
    });
    box.setAttribute('aria-label', `Today is ${now.toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' })}`);
    ring(box, $('.today', box));
  }
  /** One strand of gel closed round today's cell. It wobbles when the page opens. */
  function ring(box, cell) {
    if (!cell.offsetWidth) return; const w = cell.offsetWidth + 4, h = cell.offsetHeight + 2, key = [w, h, cell.offsetLeft].join();
    let holder = box._ring; if (!holder) { holder = box._ring = make('<i aria-hidden="true"></i>'); box.append(holder); }
    holder.style.cssText = `left:${cell.offsetLeft - 2}px;top:${cell.offsetTop - 1}px;width:${w}px;height:${h}px`;
    if (box._key !== key) { box._key = key; holder.textContent = ''; box._goo = new J.Goo(holder, { w, h, R: 4.5, pad: 14, k: 280, d: 14, skin: () => J.skinOn('gel', 'alarms') }); box._goo.aim(loop(w, h, 4.5), true); }
    box._goo.wake();
  }
  /** Where the masses of the ring lie: evenly round a rounded rectangle just inside w by h. */
  function loop(w, h, R) {
    const n = J.N, r = Math.min(w, h) / 2 - 3, a = w - 4 - 2 * r, b = h - 4 - 2 * r, arc = Math.PI / 2 * r, length = 2 * a + 2 * b + 4 * arc, weight = J.strand(length * n / (n - 1), n, R);
    const sides = [[a, t => [2 + r + t, 2]], [arc, t => turn(w - 2 - r, 2 + r, -Math.PI / 2, t)], [b, t => [w - 2, 2 + r + t]], [arc, t => turn(w - 2 - r, h - 2 - r, 0, t)],
      [a, t => [w - 2 - r - t, h - 2]], [arc, t => turn(2 + r, h - 2 - r, Math.PI / 2, t)], [b, t => [2, h - 2 - r - t]], [arc, t => turn(2 + r, 2 + r, Math.PI, t)]];
    function turn(x, y, from, t) { const q = from + t / r; return [x + r * Math.cos(q), y + r * Math.sin(q)]; }
    return i => { let t = length * i / n, k = 0; while (k < 7 && t > sides[k][0]) t -= sides[k++][0]; return [...sides[k][1](t), weight]; };
  }

  J.scene('alarms', {
    area: 'alarms', notice: 'bottom', say: 'Alarms', text: () => front()?.time.h || '--:--',
    up(r) {
      root = r; r.innerHTML = `${J.head()}<div class="roll"><div class="fixes" hidden></div>
        <div class="string up" style="--i:1"><div class="line"><svg aria-hidden="true"><path/></svg></div></div>
        <div class="two up" style="--i:2"><button data-do="skip"></button><button data-do="new-alarm">${icon('plus')}<span>New alarm</span></button></div>
        ${J.title('One day only', '', '', 'once-h')}<div class="once"></div>${J.title('Groups', 'groupEdit/0', 'New group', 'groups-h')}<div class="none groups-none"><b>No groups yet</b><p>A group is a set of alarms for certain days, like work days.</p><button data-do="page:groupEdit/0">${icon('plus')}<span>Make a group</span></button></div><div class="groups up" style="--i:4"></div>${J.rest('alarms')}</div>`;
      J.dress($('.none', r), { mode: 'hollow', r: 34, bevel: 13, skin: J.hollow }); J.gummy($('.none button', r), 'strong', { r: 28, bevel: 21, seed: 3 }); J.gummy($('.allopt', r), 'mild', { r: 28, bevel: 21, seed: 8 });
      $('.head', r).prepend(make('<div class="week" role="img"></div>')); J.dressHead(r); const [s, n] = r.querySelectorAll('.two button'); J.gummy(s, 'mild', { r: 28, bevel: 22, seed: 2 }); J.gummy(n, 'strong', { r: 28, bevel: 22, seed: 5 });
      J.holdable($('.hold', r), { run: () => A.runs.alarms, down: acts.home });
    },
    enter() { picked = null; },
    show(r, d, enter) {
      const a = L.alarms(), f = front(); J.cap(r, f ? f.title : 'No alarm set', f ? `${f.until}, ${J.whenText(f)}` : 'nothing will ring', 'alarms'); A.runs.alarms.set(f ? f.time.h : '--:--'); J.fixes($('.fixes', r), L.problems); week(dayOf(f));
      const s = $('[data-do^="skip"]', r); s.hidden = !a.next; if (!$('span', s)) s.append(make('<span></span>')); $('span', s).textContent = a.next && a.next.day !== 'Today' ? 'Skip the next' : 'Skip once';
      string(a, enter); groups(a.groups);
      const one = a.oneDay.filter(x => !x.skipped); $('.once-h', r).hidden = !one.length; $('.groups-none', r).hidden = !!a.groups.length; $('.groups-h', r).hidden = !a.groups.length;
      J.list($('.once', r), one, x => x.id, x => make(`<div class="row"><button class="name plain" data-do="edit:${x.id}"><b><span></span></b><small></small></button><button class="del" data-do="delete:${x.id}">${icon('bin')}</button></div>`), (el, x) => { J.text($('b span', el), x.title); $('.del', el).setAttribute('aria-label', `Delete ${x.title}`); $('small', el).textContent = `${x.day} at ${x.time.text}`; if (!$('.del', el)._gel) J.gummy($('.del', el), 'mild', { r: 30, bevel: 17 }); });
    },
    place() { return { alarms: J.headBox(root) }; },
    tick: dt => swing(dt)
  });
  acts.pick = key => { picked = key; const r = A.runs.alarms; r.set(front()?.time.h || '--:--'); r.knock(2.5); J.sound?.plop(0.8); const f = front(); if (f) J.cap(root, f.title, `${f.until}, ${J.whenText(f)}`, 'alarms'); week(dayOf(f)); string(L.alarms()); };

  /* ---- today on a string ---- */
  let line = { w: 0, list: [] };
  function string(a, enter) {
    $('.string', root).hidden = !a.today.length && !a.skipped.length; if ($('.string', root).hidden) { for (const k of [...beads.keys()]) beads.delete(k); $('.line', root).querySelectorAll('.bead').forEach(e => e.remove()); line.list = []; return; }
    const box = $('.line', root), day = a.today, extra = a.skipped.filter(s => !day.some(d => d.key === s.key)), items = [...day, ...extra], now = front(); let x = 22;
    J.list(box, items, i => i.key, i => { const el = make(`<button class="bead plain"><span class="drop"></span><span class="at"></span></button>`); const b = { el, y: new Spring(0, 260, 11), x: 0 }; beads.set(i.key, b); hang(el, i.key); return el; }, (el, i) => {
      const b = beads.get(i.key), state = i.past ? 'past' : i.skipped ? 'gone' : i.key === now?.key ? 'big' : 'on', date = i.day === 'Today' || (i.day === 'Tomorrow' && i.min < 300) ? '' : new Date(i.ms).toLocaleDateString('en-GB', { weekday: 'short' }) + ' ', w = (state === 'past' ? 30 : state === 'big' ? 96 : state === 'gone' ? 92 : 74) + (date ? 28 : 0) + (state === 'past' ? 0 : (L.fontScale - 1) * 50);
      b.x = x + w / 2; x += w; b.state = state; b.key = i.key; el.style.width = w + 'px'; el.className = `bead plain ${state}`; el.disabled = state === 'past'; b.y.to = state === 'gone' ? 30 : 0; if (enter && !K.calm) { b.y.x = -30; b.y.kick(-60 * Math.random()); }
      if (state === 'past') delete el.dataset.do; else el.dataset.do = (state === 'gone' ? 'unskip:' : 'pick:') + i.key;
      const at = $('.at', el); at.textContent = state === 'past' ? '' : date + i.time.text; if (state === 'gone') at.append(make('<b>Bring back</b>')); el.setAttribute('aria-label', state === 'gone' ? `Bring back ${i.title}, ${i.time.text}` : `${i.title}, ${i.time.text}`);
      const d = $('.drop', el), size = state === 'past' ? 15 : state === 'big' ? 62 : 44; d.style.cssText = `width:${size}px;height:${size}px`; J.dress(d, { kind: 'drop', bevel: size * (state === 'past' ? 0.3 : 0.32), mode: state === 'gone' ? 'skin' : 'gel', skin: () => J.skinOn('gel', 'alarms'), seed: i.id % 7 });
    });
    for (const k of [...beads.keys()]) if (!items.some(i => i.key === k)) beads.delete(k);
    line.w = Math.max(x + 22, $('.string', root).clientWidth); box.style.width = line.w + 'px'; line.list = items.map(i => beads.get(i.key)); line.on = true;
    if (enter) { const big = line.list.find(b => b.state === 'big'), s = $('.string', root); if (big) s.scrollLeft = Math.max(0, big.x - s.clientWidth * 0.36); }
  }
  function swing(dt) {
    if (!line.on && !line.held) return false; let busy = false; const pts = [[-10, 14]];
    line.list.forEach((b, i) => { b.y.step(dt); if (!b.y.still) busy = true; const sag = 16 + 10 * Math.sin(b.x / line.w * Math.PI) + (i % 2 ? 3 : 0); b.el.style.transform = `translate(${b.x - b.el.offsetWidth / 2}px, ${sag + b.y.x}px)`; pts.push([b.x, sag + Math.max(-14, b.y.x) * (b.state === 'gone' ? 0.25 : 1)]); });
    pts.push([line.w + 10, 14]); let d = `M${pts[0]}`; for (let i = 1; i < pts.length; i++) { const [a, b] = pts[i - 1], [c, e] = pts[i], m = (a + c) / 2, dip = Math.min(7, (c - a) * 0.08); d += `C${m},${b + dip} ${m},${e + dip} ${c},${e}`; }
    const svg = $('.line svg', root); svg.setAttribute('width', line.w); svg.setAttribute('height', 90); $('path', svg).setAttribute('d', d); if (!busy) line.on = false; return busy;
  }
  /** A drop can be flicked off the string, and an empty skin pushed back up. */
  function hang(el, key) {
    let off = false; K.drag(el, { axis: 'y', down() { off = false; const b = beads.get(key); b.y.kick(90); line.on = true; },
      move(q) { const b = beads.get(key); if (!b || off) return; const gone = b.state === 'gone', base = gone ? 30 : 0; b.y.x = base + clamp(q.dy, -34, 70) * 0.8; b.y.v = 0; line.on = true; if (!gone && q.dy > 58) { off = true; J.sound?.pop(0.3); L.skip(key); } else if (gone && q.dy < -30) { off = true; J.act('unskip:' + key); } },
      up() { line.on = true; } });
  }

  /* ---- groups ---- */
  /** By the day each runs next, today first; within a day, in the order they were put in. */
  function groups(list) {
    const items = []; let at = null;
    for (const g of [...list].sort((a, b) => a.wait - b.wait)) { if (g.wait !== at) items.push({ day: at = g.wait, head: g.head }); items.push(g); }
    J.list($('.groups', root), items, g => g.id ?? 'day' + g.day, g => g.id === undefined ? make('<h3 class="dayh"></h3>') : make(`<div class="row"><button class="name plain" data-do="open-group:${g.id}"><b><span></span>${icon('right')}</b><small><span></span><span></span></small></button><button data-do="group:${g.id}"></button></div>`), (el, g) => {
      if (g.id === undefined) { el.classList.toggle('first', !g.day); return J.text(el, g.head); }
      const t = g.count ? `${g.first.time.text} to ${g.last.time.text}` : 'No times yet'; const [d1, d2] = $('small', el).children; J.text($('b span', el), g.name); d1.textContent = g.quiet ? `${g.daysText}, quiet today` : g.only ? `${g.daysText}, only this today` : g.daysText; d2.textContent = g.shift ? `${t}, ${Math.abs(g.shift)} min ${g.shift > 0 ? 'later' : 'earlier'} today` : t; $('[data-do^="group:"]', el).setAttribute('aria-label', g.name); el.classList.toggle('dim', !g.on || !!g.quiet); J.toggle($('[data-do^="group:"]', el), g.on, { area: 'alarms', seed: g.id });
    });
  }
  acts.group = id => L.toggleGroup(+id);
  acts.unskip = key => { L.unskip(key); J.sound?.plop(1.1); };
  acts.delete = id => L.deleteAlarm(+id);

  /* ---- one group ---- */
  let gid = 0, groot; const groupNow = () => L.alarms().groups.find(g => g.id === gid);
  acts['open-group'] = (id, el) => { gid = +id; A.go('group', A.mid(el)); J.sound?.open(); };
  J.scene('group', {
    area: 'alarms', notice: 'bottom', say: 'Group', text: () => front()?.time.h || '--:--', escape: () => A.go('alarms'),
    up(r) { groot = r; r.innerHTML = `<header class="bar"><button data-do="close" class="round" aria-label="Close">${icon('close')}</button><div><h2></h2><p></p></div><button class="all"></button></header><div class="roll"><div class="none"><b>No times yet</b><p>Add the first one and it rings on these days.</p></div><div class="times"></div><div class="two"><button data-do="add-to">${icon('plus')}<span>Add a time</span></button></div><div class="two"><button data-do="only-today"></button><button data-do="page:"><span>Days and name</span></button></div><button class="allopt">All options</button></div>`; J.dress($('.none', r), { mode: 'hollow', r: 34, bevel: 13, skin: J.hollow }); for (const [k, s] of [['only-today', 2], ['page:', 5]]) J.gummy($(`[data-do="${k}"]`, r), 'mild', { r: 28, bevel: 21, seed: s }); J.gummy($('.allopt', r), 'mild', { r: 28, bevel: 21, seed: 8 }); $('[data-do="only-today"]', r).append(make('<span></span>')); J.gummy($('.round', r), 'mild', { r: 30, bevel: 19 }); J.gummy($('[data-do="add-to"]', r), 'strong', { r: 28, bevel: 22 }); },
    show(r) {
      const g = groupNow(); if (!g) { if (A.scene === 'group') A.go('alarms'); return; } J.text($('h2', r), g.name); $('.bar p', r).textContent = g.daysText; $('.none', r).hidden = !!g.alarms.length; const o = $('[data-do="only-today"]', r); o.hidden = !g.on || (!g.runsToday && !g.only) || (!g.only && L.alarms().groups.length < 2); $('span', o).textContent = g.only ? 'All groups today' : 'Only this today'; const ed = $('[data-do^="page:"]:not(.allopt)', r); ed.dataset.do = 'page:groupEdit/' + g.id; $('.allopt', r).dataset.do = 'page:group/' + g.id; const all = $('.all', r); all.dataset.do = 'group:' + g.id; all.setAttribute('aria-label', g.name); J.toggle(all, g.on, { redraw: r._p !== gid }); r._p = gid;
      J.list($('.times', r), g.alarms, a => a.id, a => make(`<div class="row"><button class="time plain" data-do="edit:${a.id}"><span class="f"></span><em></em><b></b></button><button data-do="alarm:${a.id}"></button></div>`), (el, a) => {
        J.fig($('.f', el), a.time.h, 46, { skin: () => a.on && g.on ? J.skinOn('gel', 'alarms') : J.skinOn('rest', 'alarms') }); $('em', el).textContent = a.time.ap; J.text($('b', el), a.title); $('.time', el).setAttribute('aria-label', `${a.title}, ${a.time.text}, change the time`);
        const t = $('[data-do^="alarm:"]', el); t.setAttribute('aria-label', a.title); J.toggle(t, a.on, { seed: a.id });
      });
    },
    place: () => ({})
  });
  acts['only-today'] = () => { const g = groupNow(); if (g) L.onlyToday(g.only ? null : g.id); };
  acts.close = () => A.back();
  acts.alarm = id => L.toggleAlarm(+id);
  acts['add-to'] = (x, el) => compose({ g: gid, min: 480, title: '', back: 'group' }, el);
  acts.edit = (id, el) => { const l = L.alarms(), one = l.oneDay.find(q => q.id === +id), g = !one && l.groups.find(q => q.alarms.some(x => x.id === +id)), a = one || (g && g.alarms.find(x => x.id === +id)); if (a) compose({ id: a.id, g: g ? g.id : 0, min: a.min % 1440, title: a.title, back: A.scene }, el); };
  acts['new-alarm'] = (x, el) => { const t = Math.ceil((L.minute + 30) / 15) * 15 % 1440; compose({ g: 0, min: t, title: '', back: A.scene === 'home' ? 'home' : 'alarms' }, el); };

  /* ---- setting a time: the number itself, taken apart ---- */
  let set = null, sroot; const COMMON = [390, 420, 450, 480, 540, 720, 1080, 1260, 1320, 1380];
  function compose(d, el) { set = d; A.runs.x.set(L.fmt.time(d.min).h, true); A.go('set', { ...(el ? A.mid(el) : {}), data: d }); J.sound?.open(); }
  J.scene('set', {
    area: 'alarms', notice: 'top', say: 'Set a time', escape: () => A.go(set?.back || 'alarms'),
    up(r) {
      sroot = r; r.innerHTML = `<header class="bar"><button data-do="close" class="round" aria-label="Close">${icon('close')}</button><div><h2></h2><p></p></div><i class="round"></i></header><div class="hold up" tabindex="0" role="slider" aria-label="Time"></div>
        <div class="half up" style="--i:1"><button class="plain" data-do="am">AM</button><button class="ap" data-do="ampm" aria-label="Afternoon"></button><button class="plain" data-do="pm">PM</button></div>
        <div class="side"><div class="chips up" style="--i:2"></div><label class="field up" style="--i:3"><input type="text" maxlength="40" placeholder="Name, if you like" enterkeyhint="done" autocomplete="off"></label><div class="chips for up" style="--i:4"></div><div class="two tools up" style="--i:3"><button data-do="drop-alarm">${icon('bin')}<span>Delete</span></button><button data-do="page:"><span>All options</span></button></div><button class="save up" style="--i:5" data-do="save-alarm"></button></div>`;
      J.gummy($('.round', r), 'mild', { r: 30, bevel: 19 }); J.gummy($('.save', r), 'strong', { r: 32, bevel: 25, seed: 4 }); J.dress($('.field', r), { mode: 'hollow', r: 26, bevel: 9, skin: () => { const l = A.look; return l._tray ||= { ...l.gel, shade: l.hollow.shade, lite: l.hollow.lite }; } });
      for (const b of r.querySelectorAll('.tools button')) J.gummy(b, 'mild', { r: 28, bevel: 21, seed: 4 });
      typing($('input', r)); $('input', r).addEventListener('keydown', e => { if (e.key === 'Enter') e.target.blur(); e.stopPropagation(); if (e.key === 'Escape') acts.close(); }); puller($('.hold', r));
    },
    show(r, d, enter) {
      if (!set) return; const g = L.alarms().groups.find(x => x.id === set.g); J.text($('h2', r), set.id ? set.title : 'New alarm'); $('.tools', r).hidden = !set.id; $('.tools [data-do^="page:"]', r).dataset.do = g ? `page:alarmEdit/${g.id}/${set.id}` : 'page:full/alarms';
      J.list($('.chips', r), COMMON, m => `${m}${L.is24}`, m => { const b = make(`<button data-do="at:${m}">${L.fmt.time(m).text}</button>`); J.gummy(b, 'mild', { r: 24, bevel: 17 }); return b; }); $('.bar p', r).textContent = set.id ? (g ? g.name : 'One day only') : 'Pull a figure up or down';
      if (enter) { $('input', r).value = set.title || ''; $('.field', r).hidden = $('.for', r).hidden = !!set.id; }
      J.list($('.for', r), [{ id: 0, name: 'Once' }, ...L.alarms().groups], x => x.id, x => make(`<button data-do="for:${x.id}"><span></span></button>`), (el, x) => { const on = set.g === x.id; J.text($('span', el), x.name); if (el._on === on) return; el._on = on; el.className = ''; J.gummy(el, on ? 'strong' : 'mild', { r: 24, bevel: 17 }); el.setAttribute('aria-pressed', on); });
      time(enter);
    },
    leave() { $('input', sroot).blur(); },
    place() { const [x, y, w, h] = A.still($('.hold', sroot)), top = Math.min(h - 26, 250); return { x: [x + 8, y + (h - top) / 2, w - 16, top, { max: 0.8, skin: J.skinOn('gel', 'alarms'), from: [A.W / 2 - 60, A.H * 0.7, 120, 40] }] }; },
    tick: dt => runOn(dt)
  });
  // the large number is shared: a screen that is only made ready behind another one leaves it alone
  function time(first) { const t = L.fmt.time(set.min); if (A.scene === 'set') A.runs.x.set(t.h); J.toggle($('.ap', sroot), t.ap === 'PM'); $('.half', sroot).dataset.ap = t.ap; $('.half', sroot).hidden = L.is24; $('.hold', sroot).setAttribute('aria-valuetext', t.text); const s = $('.save', sroot), say = `${set.id ? 'Move to' : 'Set for'} ${t.text}`; if (!s._say) { s._say = make('<span></span>'); s.append(s._say); } s._say.textContent = say; void first; }
  const change = (unit, by) => { const m = set.min, h = Math.floor(m / 60), n = m % 60; let H = h, M = n; if (unit === 0) H = (h + by + 24) % 24; else if (unit === 1) M = (n + by * 10 + 60) % 60; else M = Math.floor(n / 10) * 10 + (n % 10 + by + 10) % 10; set.min = H * 60 + M; time(); };
  acts.at = m => { set.min = +m; A.runs.x.knock(2); time(); J.sound?.plop(1); }; acts.am = () => { set.min %= 720; time(); }; acts.pm = () => { set.min = set.min % 720 + 720; time(); }; acts.ampm = () => { set.min = (set.min + 720) % 1440; time(); };
  acts.for = id => { set.g = +id; A.refresh(); };
  acts['save-alarm'] = () => { const d = set, back = d.back, ok = d.id ? L.moveAlarm(d.id, d.min) : L.addAlarm({ min: d.min, title: $('input', sroot).value.trim(), g: d.g }); if (!ok) return; J.sound?.land(); K.buzz([12, 30, 18]); if (A.scene === 'set') { const label = notice(); A.go(back); if (label) J.note(label); } };
  acts['drop-alarm'] = () => { const d = set; if (!d || !d.id || !L.deleteAlarm(d.id)) return; const label = notice(); A.go(d.back); if (label) J.note(label); };
  const notice = () => $('#notice span')?.textContent;

  /* pulling: the figure stretches with the finger, gives way after a while into the next one, and runs on while it is held far out */
  let hold = null;
  const unitAt = i => { const t = A.runs.x.text, c = t.indexOf(':'); return i <= c ? 0 : i - c; };
  const plop = by => { change(hold.unit, by); hold.n++; const r = A.runs.x; if (r.touch) r.regrab(hold.x, hold.y, 0.4); const i = hold.unit === 0 ? 0 : r.text.length - 3 + hold.unit; r.figs.forEach((f, s) => f.kick(s === i ? -3 : -0.7, 0)); J.sound?.step(hold.n * by); K.buzz(7); };
  function puller(el) {
    K.drag(el, {
      down(q) { const [ox, oy] = A.rect(el), x = ox + q.x, y = oy + q.y, r = A.runs.x; r.grab(x, y, 0.4); hold = { unit: unitAt(r.at(x, y)), y0: y, a: y, x, y, n: 0, run: 0 }; J.sound?.touch(); },
      move(q) { if (!hold) return; const [ox, oy] = A.rect(el), x = ox + q.x, y = oy + q.y; hold.x = x; hold.y = y; const step = hold.n ? 30 : 40; let d = hold.a - y; while (Math.abs(d) > step) { const s = Math.sign(d); hold.a = y + s * step * 0.12; d = hold.a - y; plop(s); if (Math.abs(hold.a - y) >= step) break; } A.runs.x.pull(x, y, 1); },
      tap(q) { change(hold?.unit ?? 0, q.y < el.offsetHeight / 2 ? 1 : -1); J.sound?.step(1); },
      up(q) { const h = hold; A.runs.x.letGo(q.vx, q.vy); if (h && q.moved && Math.abs(q.vy) > 420) { const by = q.vy < 0 ? 1 : -1, n = Math.min(4, Math.round(Math.abs(q.vy) / 480)); for (let i = 1; i <= n; i++) J.later(() => { if (set && A.scene === 'set' && !A.runs.x.touch) { change(h.unit, by); J.sound?.step(i); } }, i * 75); } setTimeout(() => { if (hold === h) hold = null; }, 0); }
    });
    el.addEventListener('keydown', e => { const by = { ArrowUp: 1, ArrowDown: -1 }[e.key]; if (by) { e.preventDefault(); change(+(el.dataset.u || 0), by); } const mv = { ArrowRight: 1, ArrowLeft: -1 }[e.key]; if (mv) { e.preventDefault(); el.dataset.u = clamp(+(el.dataset.u || 0) + mv, 0, 2); A.runs.x.knock(2, el.dataset.u === '0' ? 0 : A.runs.x.text.length - 3 + +el.dataset.u); } });
  }
  function runOn(dt) { if (!hold || !A.runs.x.touch) return false; const far = hold.y0 - hold.y; if (Math.abs(far) > 105) { hold.run += dt * K.map(Math.abs(far), 105, 220, 5, 14); if (hold.run > 1) { hold.run = 0; plop(Math.sign(far)); } } return true; }
})();
