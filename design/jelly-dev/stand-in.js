/* A stand-in for the Kotlin half (LedgerApp), for work on the Jelly pages in a browser. Not shipped.
   The made-up data and rules of ../alive/core.js, handed over in the shapes of the contract. ?case=a,b puts it into odd states. */
(() => {
  'use strict';
  const E = window.Engine = window.Ledger; delete window.Ledger;
  const q = new URLSearchParams(location.search), cases = (q.get('case') || '').split(',').filter(Boolean), DAY = 1440;
  const opt = { is24: false, fontScale: 1, insets: { t: 0, r: 0, b: 0, l: 0 }, problems: [], refuse: '', fresh: false };
  const s = () => E.state, day0 = () => E.dateOf(0).getTime(), ms = min => day0() + Math.round(min) * 60000;
  window.__sent = { open: [], buzz: [], scene: [], ready: 0, acts: [] };

  /* ---- odd states ---- */
  const LONG = 'Take the car to the garage near the old post office and ask about the brakes', AR = 'الذهاب إلى صالة الألعاب الرياضية', BAD = '<img src=x onerror=alert(1)> & "co"';
  const pay = (ago, amt, cat, note = '', acc = 0) => ({ id: ++s().uid, d: E.today() - ago, at: 600, acc, type: 'pay', amt, cat, note, to: -1 });
  const setCats = l => { E.CATS.splice(0, 99, ...l); };
  const CASES = {
    empty() { const x = s(); x.groups = []; x.alarms = []; x.products = []; x.logs = {}; x.entries = []; x.limits = {}; x.due = []; x.bills = []; x.timers = []; x.saved = []; x.streak = 0; x.accounts = [{ id: 0, name: 'Main', open: 0, invested: 0 }]; opt.fresh = true; },
    noalarm() { for (const g of s().groups) g.on = false; s().alarms = s().alarms.filter(a => a.g); },
    quiet() { s().alarms = s().alarms.filter(a => a.g === 6); for (const g of s().groups) g.on = false; },
    noroutine() { s().products = []; }, dayoff() { for (const p of s().products) p.m = p.s = p.n = []; },
    done() { for (const x of E.routine().steps) s().logs[`${x.key}:${Math.floor((E.T() - 240) / DAY)}`] = 'done'; },
    nolimit() { s().limits = {}; }, notimer() { s().timers = []; }, onetimer() { s().timers = [{ id: 1, name: '', total: 300, end: E.T() + 4.2, paused: null }]; },
    onecat() { setCats(['Food']); s().limits = { '': 3000, Food: 2400 }; }, nocat() { setCats([]); s().limits = { '': 3000 }; for (const e of s().entries) if (e.type === 'pay') e.cat = ''; },
    cats() { setCats(['Food', 'Transport', 'Bills', 'Health', 'Shopping', 'Other', 'Coffee', 'Presents', 'Subscriptions and memberships', 'Kids', 'Pets', 'Books', 'Travel', 'Clothes', 'Garden', AR, 'Repairs', 'Taxes', 'Charity', BAD]); s().limits = Object.fromEntries(E.CATS.map((c, i) => [c, 200 + i * 130])); s().limits[''] = 9000; },
    oneacc() { s().accounts.length = 1; s().entries = s().entries.filter(e => e.acc === 0 && e.type !== 'move'); },
    accounts() { for (let i = 3; i < 8; i++) s().accounts.push({ id: i + 7, name: ['Savings with a long name', AR, 'Euro account', 'Joint', 'Old'][i - 3], open: [1234567, -45210, 0, 88, 900100][i - 3], invested: i === 3 ? 250000 : 0 }); },
    rich() { s().accounts[1].open = 7654321; s().limits[''] = 1500000; }, broke() { s().accounts[0].open = -1234567; s().limits[''] = 800; },
    many() { s().alarms = s().alarms.filter(a => a.g !== 5); for (let i = 0; i < 30; i++) s().alarms.push({ id: 100 + i, g: 5, min: 300 + i * 37, title: 'Alarm ' + (i + 1), on: true, next: false, snooze: 10 }); },
    names() { for (const a of s().alarms) if (a.id % 3 === 0) a.title = LONG; else if (a.id % 3 === 1) a.title = AR; else a.title = BAD; s().groups[0].name = LONG; s().groups[1].name = AR; s().groups[2].name = BAD; s().groups[3].name = ''; s().products.forEach((p, i) => { p.name = [LONG, AR, BAD, 'Hydroxypropyltrimonium'][i % 4]; p.note = LONG; }); s().timers[0].name = LONG; s().timers[1].name = AR; s().saved[0].name = LONG; s().saved[1].name = AR; s().saved[2].name = BAD; s().accounts[0].name = LONG; s().accounts[1].name = AR; s().entries.slice(-5).forEach((e, i) => { e.note = [LONG, AR, BAD][i % 3]; }); s().due[0].name = LONG; s().bills[0].name = AR; },
    '24h'() { opt.is24 = true; }, hour() { s().timers = [{ id: 1, name: 'Slow roast', total: 9000, end: E.T() + 65, paused: null }, { id: 2, name: 'Bread', total: 36000, end: 0, paused: 34215 }]; },
    hidden() { s().hidden = true; }, big() { opt.fontScale = 1.3; }, insets() { opt.insets = { t: 34, r: 0, b: 24, l: 0 }; }, sides() { opt.insets = { t: 24, r: 40, b: 0, l: 40 }; },
    problems() { opt.problems = [{ id: 'exact', text: 'Alarms may not ring. To set up: exact alarms, notifications', action: 'settings' }]; },
    problems3() { opt.problems = [{ id: 'a', text: 'Alarms may not ring on time. Allow exact alarms', action: 'settings' }, { id: 'b', text: 'Notifications are off', action: 'settings' }, { id: 'c', text: 'Battery saving can stop alarms', action: 'settings' }]; },
    refuse() { opt.refuse = 'This alarm is ringing now. Stop it first.'; }
  };

  /* ---- from the engine's shapes to the contract's ---- */
  const keys = new Map(), t24 = min => { const t = ((min % DAY) + DAY) % DAY, p = n => String(n).padStart(2, '0'); return { h: `${p(Math.floor(t / 60))}:${p(t % 60)}`, ap: '', text: `${p(Math.floor(t / 60))}:${p(t % 60)}` }; }, clock = min => opt.is24 ? t24(min) : E.fmt.time(min);
  const ring = r => { if (!r) return null; const key = `${r.snoozed ? 'z' : r.oneDay ? 'd' : ''}${r.id}:${ms(r.min)}`; keys.set(key, r.key); return { key, id: r.id, gid: r.gid, title: r.title, group: r.group, oneDay: r.oneDay, snooze: r.snooze, ms: ms(r.min), time: clock(r.min), skipped: r.skipped, snoozed: r.snoozed }; };
  const dayOf = g => { const t = (new Date().getDay() + 6) % 7, at = [0, 1, 2, 3, 4, 5, 6].find(k => g.days.includes((t + k) % 7)), wait = at ?? 7; return { wait, head: wait === 7 ? 'No days' : ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'][(t + wait) % 7] + (wait ? '' : ', today') }; };
  const alarm = a => a && { ...a, time: clock(a.min) };
  function state() {
    const a = E.alarms(), r = E.routine(), m = E.money(), T = E.T(), hid = m.hidden;
    if (opt.fresh && !s().products.length) { r.history = r.history.map(d => ({ ...d, due: 0, done: 0, mark: 'missed' })); r.streak = 0; }
    const out = {
      at: Date.now(), is24: opt.is24, fontScale: opt.fontScale, currency: 'EGP', hidden: hid, canUndo: E.canUndo, insets: opt.insets, problems: opt.problems,
      alarms: { next: ring(a.next), today: a.today.map(ring), later: a.later.map(ring), skipped: a.skipped.map(ring), oneDay: a.oneDay.map(ring), only: a.only, groups: a.groups.map(g => ({ ...g, ...dayOf(g), first: alarm(g.first), last: alarm(g.last), alarms: g.alarms.map(alarm) })) },
      routine: r, money: { ...m, log: m.log.map(d => ({ ...d, items: d.items.map(i => ({ ...i, time: '' })) })) },
      timers: { list: s().timers.map(t => ({ id: t.id, name: t.name, end: t.paused == null ? Math.round(day0() + t.end * 60000) : 0, left: t.paused == null ? 0 : Math.round(t.paused * 1000), total: t.total * 1000 })), saved: s().saved.map(p => ({ name: p.name, sec: p.sec })), main: null }
    };
    void T; return JSON.stringify(out);
  }
  const ALLOWED = 'skip unskip toggleGroup toggleAlarm onlyToday shiftGroup addAlarm moveAlarm deleteAlarm tick skipStep slotDone buy spend addMoney move deleteEntry logDue skipDue toggleHidden startTimer toggleTimer addMinute restartTimer cancelTimer saveTimer undo'.split(' ');
  const plainOf = d => JSON.parse(JSON.stringify(d && typeof d === 'object' ? d : {}));
  window.LedgerApp = {
    state, ready() { __sent.ready++; }, buzz(k) { __sent.buzz.push(k); }, scene(n) { __sent.scene.push(n); }, open(r) { if (typeof r !== 'string') throw new Error('open needs text'); __sent.open.push(r); },
    act(name, json) {
      const args = JSON.parse(json); __sent.acts.push([name, args]);
      if (!ALLOWED.includes(name)) return JSON.stringify({ ok: false, error: 'Unknown action ' + name, state: JSON.parse(state()) });
      if (opt.refuse) return JSON.stringify({ ok: false, error: opt.refuse, state: JSON.parse(state()) });
      if (name === 'skip' || name === 'unskip') args[0] = keys.get(args[0]) || args[0];
      let data; try { data = E[name](...args); } catch (e) { return JSON.stringify({ ok: false, error: 'Could not do that: ' + e.message, state: JSON.parse(state()) }); }
      return JSON.stringify({ ok: true, label: E.canUndo, data: plainOf(data), state: JSON.parse(state()) });
    }
  };
  /** For the scripts: put it into a state and tell the page, as the database flows would. */
  window.__case = (...names) => { for (const n of names) CASES[n](); };
  window.__push = type => window.LedgerPush && window.LedgerPush(state(), type || 'push'); window.__opt = opt;
  __case(...cases); E.on('stop', () => __push('stop')); E.on('ring', () => { E.stop(); }); setInterval(E.beat, 200);
})();
