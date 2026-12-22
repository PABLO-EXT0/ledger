/* Words: one page. A sentence says where you stand, the day runs under it, and one line at the bottom takes anything you type. */
const Words = (() => {
  const w = (area, t, a = 'go', v = area) => `<button type="button" class="w w-${area}" data-a="${a}" data-v="${esc(v)}">${t}</button>`;
  const GUESS = [[/metro|taxi|bus|uber|fuel|train|parking/i, 'Transport'], [/pharm|doctor|dentist|gym|vitamin|medicine/i, 'Health'], [/rent|internet|electric|water|phone|bill/i, 'Bills'], [/shoe|shirt|gift|present|clothes|book/i, 'Shopping'], [/./, 'Food']];
  const cap = s => s ? s[0].toUpperCase() + s.slice(1) : s;
  function read(app, q) { // what the typed line could mean, best guess first
    q = q.trim(); if (!q) return []; const out = [], T = clock.T() % 1440;
    const t = q.match(/\b(\d{1,2})[:.](\d{2})\s*(am|pm)?\b|\b(\d{1,2})\s*(am|pm)\b|^(\d{1,2})(\d{2})\b/i), len = q.match(/\b(\d+)\s*(min|mins|minutes?|m|h|hours?|sec|s)\b/i), n = q.match(/\d+/);
    const alarm = () => { let h = +(t[1] || t[4] || t[6]), m = +(t[2] || t[7] || 0), ap = (t[3] || t[5] || '').toLowerCase(); if (h > 23 || m > 59) return; if (ap) h = h % 12 + (ap === 'pm' ? 12 : 0); else if (h < 12 && h * 60 + m <= T && (h + 12) * 60 + m > T) h += 12; const min = h * 60 + m, tom = /tomorrow/i.test(q) || min <= T, label = cap(q.replace(t[0], '').replace(/\b(tomorrow|today|at|alarm|wake me)\b/gi, '').replace(/\s+/g, ' ').trim()) || 'Alarm'; return ['alarms', `Alarm ${tom ? 'tomorrow' : 'today'} at ${timeText(min)}`, `${label}, one day only`, 'addOne', `${tom ? 1 : 0}|${min}|${label}`]; };
    const spend = () => { const note = cap(q.replace(n[0], '').trim()), cat = GUESS.find(([r]) => r.test(note || 'x'))[1]; return +n[0] ? ['money', `Spend ${num(+n[0])}`, [note, cat].filter(Boolean).join(', '), 'addSpend', `${n[0]}|${cat}|${note}`] : 0; };
    if (len) { const u = len[2][0].toLowerCase(), s = +len[1] * (u === 'h' ? 3600 : u === 's' ? 1 : 60), nm = cap(q.replace(len[0], '').replace(/\btimer\b/i, '').trim()); if (s) out.push(['timer', `Start ${durName(s)}`, nm || 'Timer', 'addTimer', s + ':' + nm.replace(/:/g, ' ')]); }
    const loose = t && t[6]; if (t && !loose) out.push(alarm()); if (n && !len && !(t && !loose)) out.push(spend()); if (loose) out.push(alarm());
    if (!n) { const s = q.toLowerCase(); for (const [k, name] of SLOTS) for (const p of app.items(k)) if (p.name.toLowerCase().includes(s) && !app.log(p, k)) out.push(['routine', `Tick ${esc(p.name)}`, name, 'addTick', p.id + ':' + k]); for (const g of app.s.groups) if (g.name.toLowerCase().includes(s)) out.push(['alarms', `Turn ${g.on ? 'off' : 'on'} ${esc(g.name)}`, 'Alarm group', 'addGroup', g.id]); for (const e of app.s.entries) if (e.note.toLowerCase().includes(s) && out.length < 4) out.push(['money', `${esc(e.note)}, ${num(e.amt)}`, shortDate(e.d), 'editEntry', e.id]); }
    return out.filter(Boolean).slice(0, 3);
  }
  const ev = (cls, k, t, main, right = '') => `<div class="ev ${cls}" data-k="e${k}"><span class="at">${t}</span><i class="pin"></i><div class="what">${main}</div>${right}</div>`;
  function day(app) {
    const T = clock.T(), nx = app.upcoming()[0], list = app.ringsOn(0).map(r => [r.min, ev(`alarms ${r.min <= T ? 'past' : ''} ${r.skip ? 'skip' : ''} ${r.key === nx?.key ? 'next' : ''}`, r.key, time(r.min), `<button type="button" class="main" data-a="${r.g.id ? 'open' : 'editAlarm'}" data-v="${r.g.id ? 'group:' + r.g.id : r.a.id}"><b>${esc(r.a.label)}</b><small>${r.skip ? 'Skipped' : r.g.id ? esc(r.g.name) : 'One day only'}</small></button>`, r.min > T ? btn('skip', r.key, r.skip ? 'Unskip' : 'Skip', 'mini') : '')]);
    for (const [k, name] of SLOTS) { if (!app.items(k).length) continue; const [a, b] = app.progress(k), at = app.s.remind[k][0], full = a === b, open = app.ui.slot === undefined ? app.nextItem()?.k === k : app.ui.slot === k; list.push([at, ev(`routine ${full ? 'past' : ''}`, 'slot' + k, time(at), `<button type="button" class="main" data-a="slot" data-v="${k}" aria-expanded="${open}"><b>${name} routine</b><small>${full ? 'All done' : `${a} of ${b} done`}</small></button>${open ? `<div class="items">${BODY.slot(app, k)}</div>` : ''}`, full ? '' : btn('allDone', k, 'All done', 'mini'))]); }
    for (const t of app.s.timers) { const e = t.paused != null ? T : t.end; list.push([e, ev('timer', 't' + t.id, `<span class="run">${dur(app.left(t))}</span>`, `<button type="button" class="main" data-a="go" data-v="timer"><b>${esc(t.name || durName(t.total))}</b><small>${t.paused != null ? 'Paused' : 'Ends ' + timeText(e)}</small></button>`, btn('pause', t.id, t.paused != null ? 'Resume' : 'Pause', 'mini'))]); }
    list.sort((a, b) => a[0] - b[0]);
    const gone = list.filter(x => x[0] <= T && x[1].includes(' past')); // what is over folds into one line
    if (gone.length > 1) { if (!app.ui.past) list.splice(0, list.length, ...list.filter(x => !gone.includes(x))); list.unshift([-1, `<div class="ev done" data-k="gone"><span class="at">Earlier</span><i class="pin"></i><div class="what"><button type="button" class="main" data-a="past" aria-expanded="${!!app.ui.past}"><b>${gone.length} things behind you</b><small>${app.ui.past ? 'Tap to fold away' : 'Tap to see them'}</small></button></div></div>`]); } const i = list.findIndex(x => x[0] > T), at = i < 0 ? list.length : i;
    const [a, b] = hm(T); list.splice(at, 0, [T, `<div class="ev nowline" data-k="now"><span class="at">${a}<small> ${b}</small></span><i></i></div>`]);
    const due = app.s.due.map(x => ev('money', 'due' + x.id, 'Today', `<div class="main"><b>${x.name} is due</b><small>${app.m(x.amt)} from ${app.accName(x.acc)}</small></div>`, btn('logDue', x.id, 'Log it', 'mini'))).join('');
    return due + list.map(x => x[1]).join('');
  }
  const TITLE = {
    alarms: L => L.alarms.n ? `${w('alarms', L.alarms.t, 'none')} rings ${L.alarms.l}, at ${L.alarms.f} ${L.alarms.u}.` : 'No alarm is coming up.',
    routine: (L, app) => { const [a, b] = app.progress(); return a === b ? `Everything is ${w('routine', 'done', 'none')} for today.` : `${w('routine', `${b - a} of ${b}`, 'none')} still to do today.`; },
    money: (L, app) => `You have ${w('money', app.m(app.total()), 'none')}, and ${app.m(app.total() - app.coming())} of it is free after what is coming up.`,
    timer: L => L.timer.n ? `${L.timer.t} has ${w('timer', L.timer.f, 'none')} left.` : `Tap ${w('timer', 'a length', 'none')} and it starts.`
  };
  return {
    ui: () => ({ page: '' }),
    act(app, a, v) {
      if (a === 'go') { app.do_tab(v); app.ui.page = v; return true; }
      if (a === 'home') { app.ui.page = ''; app.stack = []; return true; }
      if (a === 'slot') { const now = app.ui.slot === undefined ? app.nextItem()?.k : app.ui.slot; app.ui.slot = now === v ? '' : v; return true; }
      if (a === 'past') { app.ui.past = !app.ui.past; return true; }
      if (a === 'try') { app.cmd = v; app.root.querySelector('#words-cmd').value = v; return true; }
      if (/^add(One|Spend|Timer|Tick|Group)$/.test(a)) {
        app.cmd = ''; const i = app.root.querySelector('#words-cmd'); i.value = ''; i.blur(); const p = v.split('|');
        if (a === 'addOne') app.undoable(`Alarm set for ${timeText(+p[1])}`, () => app.s.alarms.push({ id: app.s.uid++, g: 0, min: +p[1], label: p[2], on: true, next: false, snooze: 10, rep: 'once', once: +p[0], days: '0000000', vib: 'On' }));
        if (a === 'addSpend') { app.draft = { expr: p[0], type: 'pay', acc: 1, to: 3, cat: p[1], note: p[2], d: 0 }; app.stack.push({ v: 'entry' }); app.do_saveEntry(); }
        if (a === 'addTimer') { app.tab = ''; app.do_timer(v); app.tab = 'alarms'; }
        if (a === 'addTick') app.do_tick(v); if (a === 'addGroup') app.do_group(v); return true;
      }
      if (a === 'editEntry' && app.cmd) { app.cmd = ''; app.root.querySelector('#words-cmd').value = ''; }
    },
    holding(app, p) { app.root.querySelector('.ringing')?.style.setProperty('--p', p); },
    render(app) {
      if (app.ring) { const r = app.ring, [a, b] = hm(r.min); return `<div class="ringing" data-k="ring" data-live="1"><button type="button" class="snz" data-a="snooze"><span class="cry">It is ${a}&nbsp;${b}.<br>${esc(r.title)}.</span><small>${esc(r.sub)}</small><b>${r.kind === 'timer' ? 'Tap for one more minute' : `Tap to snooze ${r.snooze} min`}</b></button><button type="button" class="hold" data-hold="1"><i></i><b>Hold to stop</b></button></div>`; }
      const L = live(app), [a, b] = app.progress(), pg = app.ui.page, sug = read(app, app.cmd), t = L.timer.n;
      const body = pg ? `<div class="page scroll" data-k="p${pg}"><div class="hd">${btn('home', '', ic('back'), 'arrow', 'Back to today')}${btn('open', 'settings', ic('gear'), 'arrow', 'Settings')}</div><div class="say">${TITLE[pg](L, app)}</div>${BODY[pg](app)}</div>`
        : `<div class="page scroll" data-k="today"><div class="hd"><span>Monday 21 December</span>${btn('open', 'settings', ic('gear'), 'arrow', 'Settings')}</div><div class="say">${L.alarms.n ? `${w('alarms', L.alarms.t)} rings ${L.alarms.l}.` : `${w('alarms', 'No alarm')} coming up.`} ${a === b ? `${w('routine', 'All done')} in your routine.` : `${w('routine', `${b - a} thing${b - a > 1 ? 's' : ''}`)} left in your routine.`} ${w('money', app.m(app.perDay()))} to spend today. ${t ? `${w('timer', L.timer.t)} has ${L.timer.f} left.` : `${w('timer', 'No timer')} running.`}</div><div class="day">${day(app)}</div></div>`;
      return body + `<div class="cmd" data-k="cmd">${sug.map(([k, m, s, x, v]) => btn(x, v, `<i class="w-${k}"></i><b>${m}</b><small>${s}</small>`, 'sug')).join('')}${!app.cmd && !pg ? `<div class="tries">${['9:30 bank', '45 metro', '10 min tea', 'sunscreen'].map(x => btn('try', x, x, 'try')).join('')}</div>` : ''}<label class="line"><input data-i="cmd" id="words-cmd" value="${esc(app.cmd)}" placeholder="Type an alarm, a price, a timer" aria-label="Type an alarm, a price, a timer" autocomplete="off">${app.cmd ? btn('try', '', ic('x'), 'arrow', 'Clear') : btn('newAlarm', '', ic('bell'), 'arrow', 'New alarm') + btn('newEntry', 'pay', ic('wallet'), 'arrow', 'New expense')}</label></div>` + over(app);
    },
    after(app) { const n = app.root.querySelector('.nowline'), s = app.root.querySelector('[data-k=today]'); if (n && s && s.dataset.at !== String(clock.at)) { s.dataset.at = clock.at; s.scrollTop = 0; } }
  };
})();
