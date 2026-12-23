/* Ledger, the "alive" mockups: made-up data, the clock, and every rule and action. Nothing here draws.
   Time is minutes from midnight of the day the page was opened (day 0), so 1500 is 1:00 AM tomorrow. */
(() => {
  'use strict';
  const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
  const DAYS_FULL = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  const SLOTS = [{ id: 'm', name: 'Morning', at: 450 }, { id: 's', name: 'Shower', at: 1140 }, { id: 'n', name: 'Night', at: 1350 }];
  const CATS = ['Food', 'Transport', 'Bills', 'Health', 'Shopping', 'Other'];
  const INCOME = ['Salary', 'Freelance', 'Gift', 'Refund', 'Other'];
  const CURRENCY = 'EGP', DAY = 1440, ROUTINE_START = 240; // a routine day starts at 4 AM

  /* ---- clock ---- */
  const midnight = d => new Date(d.getFullYear(), d.getMonth(), d.getDate());
  let day0 = midnight(new Date()), shift = 0;
  const T = () => (Date.now() + shift - day0.getTime()) / 60000;
  const today = () => Math.floor(T() / DAY);
  const routineDay = () => Math.floor((T() - ROUTINE_START) / DAY);
  const dateOf = d => new Date(day0.getFullYear(), day0.getMonth(), day0.getDate() + d);
  const weekday = d => (dateOf(d).getDay() + 6) % 7; // 0 is Monday

  /* ---- words and figures ---- */
  const pad = n => String(n).padStart(2, '0');
  const time = min => { const t = ((Math.floor(min) % DAY) + DAY) % DAY, h = Math.floor(t / 60); return { h: `${h % 12 || 12}:${pad(t % 60)}`, ap: h < 12 ? 'AM' : 'PM', text: `${h % 12 || 12}:${pad(t % 60)} ${h < 12 ? 'AM' : 'PM'}` }; };
  const until = min => {
    const m = Math.ceil(min - T());
    if (m <= 0) return 'now';
    const h = Math.floor(m / 60), r = m % 60;
    return h >= 48 ? `in ${Math.floor(h / 24)} days` : !h ? `in ${m} min` : r ? `in ${h} h ${r} min` : `in ${h} h`;
  };
  const dayName = d => { const k = d - today(); return k === 0 ? 'Today' : k === 1 ? 'Tomorrow' : k === -1 ? 'Yesterday' : k > 1 && k < 7 ? DAYS_FULL[weekday(d)] : dateOf(d).toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' }); };
  const daysText = list => list.length === 7 ? 'Every day' : list.length ? [...list].sort().map(i => DAYS[i]).join(', ') : 'No days';
  const num = n => Math.abs(Math.round(n)).toLocaleString('en-US');
  const plain = n => (n < 0 ? '−' : '') + num(n);
  const clock = sec => { const s = Math.max(0, Math.ceil(sec)), h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60; return h ? `${h}:${pad(m)}:${pad(s % 60)}` : `${m}:${pad(s % 60)}`; };
  const length = sec => sec % 60 ? sec < 60 ? `${sec} s` : clock(sec) : sec < 3600 ? `${sec / 60} min` : clock(sec);

  /* ---- events ---- */
  const subs = {};
  const on = (type, fn) => { (subs[type] ||= new Set()).add(fn); return () => subs[type].delete(fn); };
  const emit = (type, data = {}) => { for (const k of [type, '*']) for (const fn of [...subs[k] || []]) try { fn(data, type); } catch (e) { console.error(e); } };

  /* ---- made-up data, fitting the hour it is asked for ---- */
  const ALL = [0, 1, 2, 3, 4, 5, 6];
  function seed() {
    const now = T(), rd = routineDay(), hour = (now - rd * DAY) / 60; // 4 to 28
    let id = 1, eid = 1;
    const al = (g, h, m, title, o = {}) => ({ id: id++, g, min: h * 60 + m, title, on: true, next: false, snooze: 10, ...o });
    const pr = (name, cat, price, note, m, s, n, left, o = {}) => ({ id: id++, name, cat, price, note, m, s, n, left, per: 60, timer: 0, opt: false, ...o });
    const en = (ago, at, acc, type, amt, cat = '', note = '', to = -1) => ({ id: 0, d: today() - ago, at, acc, type, amt, cat, note, to });
    const groups = [
      { id: 1, name: 'Work days', days: [0, 1, 2, 6], on: true, shift: 0 },
      { id: 2, name: 'Thursday home early', days: [3], on: true, shift: 0 },
      { id: 3, name: 'Weekend', days: [4, 5], on: true, shift: 0 },
      { id: 4, name: 'Gym', days: [0, 2, 5], on: true, shift: 0 },
      { id: 5, name: 'Wind down', days: ALL, on: true, shift: 0 },
      { id: 6, name: 'Late start', days: [0, 1, 2, 3, 6], on: false, shift: 0 }
    ];
    const alarms = [
      al(1, 6, 30, 'Wake up'), al(1, 6, 45, 'Really, get up', { snooze: 5 }), al(1, 7, 20, 'Leave the house'), al(1, 13, 0, 'Lunch break'), al(1, 15, 30, 'Drink water'),
      al(2, 6, 30, 'Wake up'), al(2, 7, 20, 'Leave the house'), al(2, 14, 30, 'Head home'), al(2, 16, 0, 'Family lunch'),
      al(3, 9, 30, 'Slow wake up'), al(3, 12, 15, 'Get ready'), al(3, 16, 30, 'Call family'), al(3, 20, 0, 'Movie night'),
      al(4, 17, 30, 'Pack gym bag'), al(4, 18, 0, 'Gym'),
      al(5, 23, 0, 'Screens off'), al(5, 0, 30, 'Lights out', { next: true }),
      al(6, 8, 30, 'Wake up'), al(6, 9, 15, 'Leave the house'),
      { ...al(0, 16, 15, 'Call the dentist'), d: today() + (((now % DAY) + DAY) % DAY < 16 * 60 ? 0 : 1) }
    ];
    const products = [
      pr('Multivitamin', 'Supplements', 210, 'With breakfast', ALL, [], [], 57),
      pr('Face wash', 'Skin', 165, 'Massage for a minute', ALL, [], ALL, 31, { timer: 60 }),
      pr('Moisturiser', 'Skin', 240, 'While skin is damp', ALL, [], ALL, 22),
      pr('Sunscreen', 'Skin', 320, 'Two finger lengths', ALL, [], [], 9),
      pr('Shampoo', 'Hair', 185, 'Leave on for 5 minutes', [], [0, 2, 4, 6], [], 40, { timer: 300 }),
      pr('Body scrub', 'Body', 150, 'Not on shaved skin', [], [1, 3, 5], [], 64),
      pr('Retinol serum', 'Skin', 410, 'Pea-sized amount', [], [], [0, 2, 4, 6], 4),
      pr('Lip balm', 'Skin', 60, '', [], [], ALL, 80, { opt: true })
    ];
    const logs = {}, tick = (slot, n) => products.filter(p => p[slot].includes(weekday(rd)) && !p.opt).slice(0, n).forEach(p => logs[`${p.id}:${slot}:${rd}`] = 'done');
    tick('m', hour < 6.5 ? 0 : hour < 8 ? 2 : hour < 9.5 ? 3 : 9);
    if (hour >= 20) tick('s', 9);
    if (hour >= 23) tick('n', 1);
    const at = ((now % DAY) + DAY) % DAY;
    const entries = [
      en(0, 430, 2, 'pay', 15, 'Transport', 'Metro'), en(0, 790, 0, 'pay', 85, 'Food', 'Lunch'), en(0, 985, 0, 'pay', 45, 'Food', 'Coffee'), en(0, 1210, 2, 'pay', 60, 'Transport', 'Taxi'),
      en(1, 1200, 0, 'pay', 240, 'Food', 'Groceries'), en(1, 440, 2, 'pay', 15, 'Transport', 'Metro'), en(2, 1290, 0, 'pay', 310, 'Food', 'Dinner out'), en(3, 1020, 0, 'pay', 690, 'Shopping', 'Running shoes'),
      en(4, 900, 2, 'pay', 70, 'Transport', 'Taxi'), en(5, 1150, 0, 'pay', 195, 'Food', 'Groceries'), en(6, 1000, 0, 'add', 900, 'Freelance', 'Logo job'), en(7, 1100, 0, 'pay', 210, 'Health', 'Multivitamin'),
      en(8, 980, 1, 'move', 800, '', 'Cash for the week', 2), en(9, 1140, 2, 'pay', 180, 'Food', 'Weekend market'), en(11, 1210, 0, 'pay', 410, 'Health', 'Retinol serum'), en(12, 1180, 0, 'pay', 330, 'Food', 'Groceries'),
      en(13, 880, 0, 'pay', 260, 'Shopping', 'Birthday present'), en(15, 1000, 2, 'pay', 90, 'Transport', 'Taxi'), en(16, 1130, 0, 'pay', 150, 'Food', 'Pizza night'), en(18, 700, 0, 'pay', 380, 'Bills', 'Electricity'),
      en(20, 1090, 0, 'pay', 220, 'Food', 'Groceries'), en(22, 600, 0, 'salary', 9500, '', 'Salary'), en(25, 640, 0, 'pay', 1450, 'Bills', 'Rent share'), en(27, 1170, 0, 'pay', 640, 'Food', 'Big shop'), en(31, 1000, 0, 'pay', 520, 'Shopping', 'Jacket')
    ].filter(e => e.d < today() || e.at <= at).reverse().map(e => ({ ...e, id: eid++ }));
    return {
      groups, alarms, skips: [], only: null, snoozed: [], products, logs,
      accounts: [{ id: 0, name: 'Main', open: -1560, invested: 0 }, { id: 1, name: 'Bank', open: 3700, invested: 6000 }, { id: 2, name: 'Cash', open: 40, invested: 0 }],
      entries, limits: { '': 6000, Food: 2400, Transport: 500, Health: 800, Shopping: 900 },
      due: [{ id: 1, name: 'Internet', amt: 420, acc: 0, cat: 'Bills' }], bills: [{ name: 'Rent share', amt: 1450, days: 6 }],
      timers: [{ id: 1, name: 'Laundry', total: 2700, end: now + 760 / 60, paused: null }, { id: 2, name: 'Focus', total: 1500, end: 0, paused: 1085 }],
      saved: [{ name: 'Tea', sec: 240 }, { name: 'Face mask', sec: 900 }, { name: 'Focus', sec: 1500 }, { name: 'Laundry', sec: 2700 }],
      hidden: false, streak: 12, uid: 500
    };
  }

  let s, ringing = null, queue = [], checked = 0, picked = 0;
  const undoList = [];
  /** Runs one change, remembers how to take it back, and tells whoever listens. */
  function act(type, label, fn) {
    const before = structuredClone(s), data = fn() || {};
    undoList.push({ before, label }); if (undoList.length > 30) undoList.shift();
    emit(type, { ...data, label }); emit('change', { type });
    return data;
  }
  function undo() {
    const last = undoList.pop(); if (!last) return null;
    s = last.before; emit('undo', { label: last.label }); emit('change', { type: 'undo' });
    return last.label;
  }

  /* ---- alarms ---- */
  const group = id => s.groups.find(g => g.id == id), alarm = id => s.alarms.find(a => a.id == id);
  function makeRing(a, g, d, min, extra) {
    const key = `${a.id}:${d}`, day = Math.floor(min / DAY);
    return { key, id: a.id, gid: g ? g.id : 0, title: a.title, group: g ? g.name : 'One day only', oneDay: !g, snooze: a.snooze, d, min, time: time(min), day: dayName(day), mins: min - T(), until: until(min), past: min <= T(), skipped: s.skips.includes(key), snoozed: false, ...extra };
  }
  function ringsOn(d) {
    const live = s.only && s.only.d === d ? s.groups.filter(g => g.id === s.only.g) : s.groups.filter(g => g.on && g.days.includes(weekday(d)));
    const out = [];
    for (const g of live) for (const a of s.alarms) if (a.g === g.id && a.on) out.push(makeRing(a, g, d, d * DAY + a.min + (a.next ? DAY : 0) + (d === today() ? g.shift : 0)));
    for (const a of s.alarms) if (a.g === 0 && a.d === d && a.on) out.push(makeRing(a, null, d, d * DAY + a.min));
    for (const z of s.snoozed) if (Math.floor(z.min / DAY) === d) out.push(makeRing(z, group(z.g), d, z.min, { key: `z${z.id}:${d}`, snoozed: true, skipped: false }));
    return out.sort((x, y) => x.min - y.min);
  }
  function upcoming(n = 1, withSkipped = false) {
    const out = [], d = today(), now = T();
    for (let k = d - 1; k < d + 9 && out.length < n + 12; k++) out.push(...ringsOn(k).filter(r => r.min > now && (withSkipped || !r.skipped)));
    return out.sort((x, y) => x.min - y.min).slice(0, n);
  }
  function alarms() {
    const d = today(), next = upcoming()[0] || null, day = [...ringsOn(d - 1).filter(r => Math.floor(r.min / DAY) === d), ...ringsOn(d)];
    return {
      next, today: day, later: day.filter(r => !r.past && !r.skipped && r.key !== next?.key), skipped: upcoming(40, true).filter(r => r.skipped && r.min < T() + 7 * DAY),
      oneDay: s.alarms.filter(a => a.g === 0).map(a => makeRing(a, null, a.d, a.d * DAY + a.min)).filter(r => !r.past), only: s.only?.d === d ? s.only.g : null,
      groups: s.groups.map(g => {
        const list = s.alarms.filter(a => a.g === g.id).map(a => ({ id: a.id, title: a.title, on: a.on, min: a.min + (a.next ? DAY : 0), time: time(a.min), nextDay: a.next, snooze: a.snooze })).sort((x, y) => x.min - y.min);
        const only = s.only?.d === d ? s.only.g : null, runs = g.days.includes(weekday(d));
        return { id: g.id, name: g.name, on: g.on, days: g.days, daysText: daysText(g.days), runsToday: runs, only: only === g.id, quiet: only !== null && only !== g.id && g.on && runs, shift: g.shift, count: list.length, first: list[0] || null, last: list.at(-1) || null, alarms: list };
      })
    };
  }

  /* ---- routine ---- */
  const product = id => s.products.find(p => p.id == id);
  const daysLeft = p => Math.max(0, Math.round(p.left));
  function steps(rd = routineDay()) {
    return SLOTS.flatMap(slot => s.products.filter(p => p[slot.id].includes(weekday(rd))).map(p => ({ key: `${p.id}:${slot.id}`, pid: p.id, slot: slot.id, slotName: slot.name, name: p.name, note: p.note, timer: p.timer, optional: p.opt, state: s.logs[`${p.id}:${slot.id}:${rd}`] || 'todo', left: daysLeft(p), low: daysLeft(p) <= 10 })));
  }
  const tally = list => { const need = list.filter(x => !x.optional && x.state !== 'skip'); return { done: need.filter(x => x.state === 'done').length, due: need.length }; };
  function routine() {
    const all = steps(), { done, due } = tally(all), hour = (T() / 60) % 24, late = hour >= 18 || hour < 4, order = late ? ['n', 's', 'm'] : ['m', 's', 'n'];
    const next = order.flatMap(k => all.filter(x => x.slot === k)).find(x => !x.optional && x.state === 'todo') || null, rd = routineDay();
    const stock = s.products.map(p => ({ id: p.id, name: p.name, cat: p.cat, price: p.price, note: p.note, left: daysLeft(p), part: Math.min(1, p.left / p.per), low: daysLeft(p) <= 10 })).sort((a, b) => a.left - b.left), buy = stock.filter(p => p.left <= 30);
    return {
      done, due, left: due - done, next, steps: all, slots: SLOTS.map(x => { const list = all.filter(y => y.slot === x.id); return { id: x.id, name: x.name, at: time(x.at).text, steps: list, ...tally(list) }; }).filter(x => x.steps.length),
      streak: s.streak + (due && done === due ? 1 : 0), stock, low: stock.filter(p => p.low), buy, buyCost: buy.reduce((t, p) => t + p.price, 0),
      history: Array.from({ length: 28 }, (_, i) => { const ago = 27 - i, d = rd - ago; if (!ago) return { d, day: DAYS[weekday(d)], date: dateOf(d).getDate(), due, done, mark: due && done === due ? 'full' : 'today' }; const n = 8, k = ago <= s.streak ? n : [n, 5, n, n, 0, n, 6][ago % 7]; return { d, day: DAYS[weekday(d)], date: dateOf(d).getDate(), due: n, done: k, mark: k === n ? 'full' : k ? 'part' : 'missed' }; })
    };
  }

  /* ---- money ---- */
  const account = id => s.accounts.find(a => a.id == id);
  const SIGN = { pay: -1, move: -1, invest: -1, add: 1, salary: 1 };
  const balance = id => account(id).open + s.entries.reduce((t, e) => t + (e.acc == id ? SIGN[e.type] * e.amt : 0) + (e.type === 'move' && e.to == id ? e.amt : 0), 0);
  const m = n => s.hidden ? '••••' : plain(n);
  const spentIn = cat => { const now = dateOf(today()); return s.entries.filter(e => { const d = dateOf(e.d); return e.type === 'pay' && d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear() && (!cat || e.cat === cat); }).reduce((t, e) => t + e.amt, 0); };
  const limitOf = name => { const spent = spentIn(name), limit = s.limits[name] || 0, part = limit ? spent / limit : 0; return { name: name || 'All', key: name, spent, limit, part, left: limit - spent, over: limit > 0 && spent > limit, near: limit > 0 && part >= 0.8 && spent <= limit }; };
  const view = e => ({ id: e.id, d: e.d, type: e.type, amount: e.amt, sign: SIGN[e.type], text: `${SIGN[e.type] > 0 ? '+' : e.type === 'pay' ? '' : '−'}${m(e.amt)}`, category: e.cat, note: e.note, title: e.note || e.cat || { move: 'Moved', salary: 'Salary', add: 'Added' }[e.type] || 'Expense', account: account(e.acc)?.name, to: e.type === 'move' ? account(e.to)?.name : '', time: time(e.at).text });
  function moneyNow() {
    const total = s.accounts.reduce((t, a) => t + balance(a.id), 0), low = s.products.filter(p => p.left <= 30).reduce((t, p) => t + p.price, 0);
    const coming = s.due.reduce((t, x) => t + x.amt, 0) + s.bills.reduce((t, x) => t + x.amt, 0) + low, now = dateOf(today()), month = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate(), daysLeft = month - now.getDate() + 1;
    const all = limitOf(''), byDay = {}; for (const e of [...s.entries].sort((a, b) => b.d - a.d || b.at - a.at || b.id - a.id)) (byDay[e.d] ||= []).push(e);
    const count = {}; for (const e of s.entries) if (e.type === 'pay') { const k = `${e.amt}|${e.cat}|${e.note}`; count[k] = (count[k] || 0) + 1 + e.id / 1e4; }
    return {
      total, coming, free: total - coming, spent: all.spent, limit: all.limit, part: all.part, perDay: Math.max(0, Math.floor((all.limit - all.spent) / daysLeft)), daysLeft, monthPart: now.getDate() / month, month: now.toLocaleDateString('en-GB', { month: 'long' }), hidden: s.hidden,
      today: s.entries.filter(e => e.type === 'pay' && e.d === today()).reduce((t, e) => t + e.amt, 0),
      accounts: s.accounts.map(a => ({ id: a.id, name: a.name, balance: balance(a.id), invested: a.invested })), limits: Object.keys(s.limits).filter(Boolean).map(limitOf), all,
      categories: CATS.map(limitOf), due: s.due.map(x => ({ id: x.id, name: x.name, amount: x.amt, account: account(x.acc).name, text: 'due today' })), bills: s.bills.map(b => ({ name: b.name, amount: b.amt, text: `in ${b.days} days` })),
      log: Object.keys(byDay).map(Number).sort((a, b) => b - a).map(d => ({ d, day: dayName(d), spent: byDay[d].filter(e => e.type === 'pay').reduce((t, e) => t + e.amt, 0), items: byDay[d].map(view) })),
      quick: Object.entries(count).sort((a, b) => b[1] - a[1]).slice(0, 4).map(([k]) => { const [a, c, n] = k.split('|'); return { amount: +a, category: c, note: n }; }),
      days: Array.from({ length: 21 }, (_, i) => { const d = today() - 20 + i; return { d, day: DAYS[weekday(d)], spent: s.entries.filter(e => e.type === 'pay' && e.d === d).reduce((t, e) => t + e.amt, 0) }; })
    };
  }
  function log(type, label, e) {
    return act(type, label, () => {
      const before = limitOf(e.cat || ''), entry = { id: ++s.uid, d: today(), at: Math.floor(T() - today() * DAY), acc: 0, note: '', cat: '', to: -1, ...e };
      s.entries.push(entry);
      const after = limitOf(e.cat || ''), all = limitOf('');
      return { id: entry.id, amount: entry.amt, category: entry.cat, entry: view(entry), limit: after, crossed: !before.over && after.over, all, total: s.accounts.reduce((t, a) => t + balance(a.id), 0) };
    });
  }

  /* ---- timers ---- */
  const timer = id => s.timers.find(t => t.id == id);
  const left = t => t.paused ?? Math.max(0, (t.end - T()) * 60);
  function timers() {
    const list = s.timers.map(t => { const l = left(t); return { id: t.id, name: t.name || length(t.total), left: l, total: t.total, part: Math.max(0, Math.min(1, l / t.total)), paused: t.paused != null, clock: clock(l), ends: t.paused != null ? 'paused' : `ends ${time(T() + l / 60).text}` }; }).sort((a, b) => a.paused - b.paused || a.left - b.left);
    return { list, main: list.find(t => t.id === picked) || list[0] || null, saved: s.saved.map(p => ({ ...p, text: length(p.sec) })), quick: [5, 10, 15, 20, 25, 30] };
  }

  /* ---- what the user can do ---- */
  const L = window.Ledger = {
    DAYS, DAYS_FULL, SLOTS, CATS, INCOME, CURRENCY, on, T, today, weekday, dateOf, undo,
    fmt: { time, until, num, money: plain, masked: m, clock, length, daysText, dayName },
    get ringing() { return ringing; }, get state() { return s; }, get canUndo() { return undoList.at(-1)?.label || ''; },
    /** Hour of the day as a number, 0 to 24, and the part of the day it falls in. */
    get hour() { return (((T() % DAY) + DAY) % DAY) / 60; },
    get part() { const h = L.hour; return h < 5 ? 'night' : h < 10 ? 'morning' : h < 17 ? 'day' : h < 20.5 ? 'evening' : 'night'; },
    get dateText() { return dateOf(today()).toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' }); },
    alarms, upcoming, routine, money: moneyNow, timers,

    skip: key => act('skip', 'Alarm skipped', () => { if (!s.skips.includes(key)) s.skips.push(key); s.snoozed = s.snoozed.filter(z => !key.startsWith(`z${z.id}:`)); return { key, next: upcoming()[0] || null }; }),
    unskip: key => act('unskip', 'Alarm is back', () => { s.skips = s.skips.filter(k => k !== key); return { key }; }),
    toggleGroup: id => { const g = group(id); return act('group', `${g.name} ${g.on ? 'off' : 'on'}`, () => { g.on = !g.on; return { id: g.id, on: g.on, name: g.name }; }); },
    toggleAlarm: id => { const a = alarm(id); return act('alarm', `${a.title} ${a.on ? 'off' : 'on'}`, () => { a.on = !a.on; return { id: a.id, on: a.on }; }); },
    onlyToday: id => act('only', id ? `Only ${group(id).name} today` : 'All groups today', () => { s.only = id ? { d: today(), g: +id } : null; return { id }; }),
    shiftGroup: (id, mins) => act('shift', 'Today moved', () => { group(id).shift += mins; return { id, shift: group(id).shift }; }),
    /** g is a group id, or 0 for an alarm that rings once at the next such time and then goes away. */
    addAlarm: ({ min, title = '', g = 0, snooze = 10 }) => act('newalarm', `Alarm set for ${time(min).text}`, () => { const a = { id: ++s.uid, g: +g, min, title: title.trim() || 'Alarm', on: true, next: false, snooze }; if (!a.g) a.d = today() + (today() * DAY + min > T() ? 0 : 1); s.alarms.push(a); return { id: a.id, min, title: a.title }; }),
    moveAlarm: (id, min) => act('movealarm', `Moved to ${time(min).text}`, () => { const a = alarm(id); a.min = ((min % DAY) + DAY) % DAY; if (!a.g) a.d = today() + (today() * DAY + a.min > T() ? 0 : 1); return { id: a.id, min: a.min }; }),
    deleteAlarm: id => act('deletealarm', 'Alarm deleted', () => { s.alarms = s.alarms.filter(a => a.id != id); return { id }; }),

    /** Ticks a step, or takes the tick back. key is "product:slot". */
    tick: key => { const x = steps().find(y => y.key === key); if (!x) return; const to = x.state === 'done' ? 'todo' : 'done'; return act('tick', to === 'done' ? `${x.name} done` : `${x.name} open again`, () => { const k = `${key}:${routineDay()}`; if (to === 'done') s.logs[k] = 'done'; else delete s.logs[k]; const r = routine(), sl = r.slots.find(y => y.id === x.slot); return { key, step: { ...x, state: to }, done: to === 'done', progress: { done: r.done, due: r.due }, slotDone: to === 'done' && sl.done === sl.due, allDone: to === 'done' && r.done === r.due }; }); },
    skipStep: key => { const x = steps().find(y => y.key === key); return act('stepskip', `${x.name} skipped`, () => { const k = `${key}:${routineDay()}`; if (s.logs[k] === 'skip') delete s.logs[k]; else s.logs[k] = 'skip'; return { key, skipped: s.logs[k] === 'skip' }; }); },
    slotDone: slot => act('slotdone', `${SLOTS.find(x => x.id === slot).name} done`, () => { const keys = steps().filter(x => x.slot === slot && !x.optional && x.state === 'todo').map(x => x.key); keys.forEach(k => s.logs[`${k}:${routineDay()}`] = 'done'); const r = routine(); return { slot, keys, allDone: r.done === r.due, progress: { done: r.done, due: r.due } }; }),
    buy: id => act('buy', `${product(id).name} bought`, () => { const p = product(id); p.left += p.per; return { id, name: p.name, left: daysLeft(p) }; }),

    spend: ({ amount, category, note = '', account: acc = 0 }) => log('spend', `${plain(amount)} on ${category || 'something'}`, { type: 'pay', amt: Math.round(amount), cat: category, note, acc }),
    addMoney: ({ amount, tag = 'Other', account: acc = 0 }) => log('income', `${plain(amount)} added`, { type: tag === 'Salary' ? 'salary' : 'add', amt: Math.round(amount), cat: tag, acc }),
    move: ({ amount, from, to }) => log('move', `${plain(amount)} to ${account(to).name}`, { type: 'move', amt: Math.round(amount), acc: from, to }),
    deleteEntry: id => act('delentry', 'Entry deleted', () => { const e = s.entries.find(x => x.id == id); s.entries = s.entries.filter(x => x.id != id); return { id, entry: view(e) }; }),
    logDue: id => { const x = s.due.find(y => y.id == id); return act('due', `${x.name} logged`, () => { s.due = s.due.filter(y => y.id != id); s.entries.push({ id: ++s.uid, d: today(), at: Math.floor(T() - today() * DAY), acc: x.acc, type: 'pay', amt: x.amt, cat: x.cat, note: x.name, to: -1 }); return { id, name: x.name, amount: x.amt, limit: limitOf(x.cat) }; }); },
    skipDue: id => act('dueskip', 'Bill skipped', () => { s.due = s.due.filter(y => y.id != id); return { id }; }),
    setLimit: (cat, n) => act('limit', 'Limit changed', () => { s.limits[cat] = n; return { limit: limitOf(cat) }; }),
    toggleHidden: () => { s.hidden = !s.hidden; emit('hidden', { hidden: s.hidden }); emit('change', { type: 'hidden' }); return s.hidden; },

    startTimer: (sec, name = '') => act('timerstart', `${name || length(sec)} started`, () => { const t = { id: ++s.uid, name, total: sec, end: T() + sec / 60, paused: null }; s.timers.push(t); picked = t.id; return { id: t.id, sec, name }; }),
    pickTimer: id => { picked = +id; emit('timerpick', { id: picked }); emit('change', { type: 'timerpick' }); },
    toggleTimer: id => { const t = timer(id), go = t.paused != null; picked = t.id; return act(go ? 'timerresume' : 'timerpause', go ? 'Timer running' : 'Timer paused', () => { if (go) { t.end = T() + t.paused / 60; t.paused = null; } else t.paused = left(t); return { id: t.id }; }); },
    addMinute: (id, n = 1) => { const t = timer(id); picked = t.id; return act('timeradd', `${n} min added`, () => { if (t.paused != null) t.paused += n * 60; else t.end += n; t.total += n * 60; return { id: t.id, n }; }); },
    restartTimer: id => { const t = timer(id); return act('timerrestart', 'Timer restarted', () => { t.end = T() + t.total / 60; t.paused = null; return { id: t.id }; }); },
    cancelTimer: id => act('timercancel', 'Timer cancelled', () => { s.timers = s.timers.filter(t => t.id != id); return { id }; }),
    saveTimer: (sec, name = '') => act('timersave', 'Timer saved', () => { s.saved.push({ name, sec }); s.saved.sort((a, b) => a.sec - b.sec); return { sec, name }; }),

    /** While something rings: stop it, or let it come back (an alarm after its snooze minutes, a timer after one). */
    stop() { const r = ringing; if (!r) return; ringing = null; if (r.oneDay) s.alarms = s.alarms.filter(a => a.id !== r.id); emit('stop', r); emit('change', { type: 'stop' }); nextRing(); },
    snooze() {
      const r = ringing; if (!r) return; ringing = null;
      if (r.kind === 'timer') { s.timers.push({ id: ++s.uid, name: r.title, total: 60, end: T() + 1, paused: null }); picked = s.uid; }
      else s.snoozed = [...s.snoozed.filter(z => z.id !== r.id), { id: r.id, g: r.gid, title: r.title, snooze: r.snooze, min: Math.ceil(T()) + r.snooze }];
      emit('snooze', { ...r, minutes: r.kind === 'timer' ? 1 : r.snooze }); emit('change', { type: 'snooze' }); nextRing();
    }
  };

  /* ---- ringing, and the beat that keeps everything current ---- */
  function startRing(r) { if (ringing) { queue.push(r); return; } ringing = r; emit('ring', r); emit('change', { type: 'ring' }); }
  function nextRing() { const r = queue.shift(); if (r) startRing(r); }
  const ringTimer = t => startRing({ kind: 'timer', id: t.id, title: t.name || length(t.total), group: 'Timer', time: time(T()), snooze: 1 });
  const ringAlarm = r => startRing({ kind: 'alarm', id: r.id, gid: r.gid, title: r.title, group: r.group, oneDay: r.oneDay, time: r.time, snooze: r.snooze });
  let sec = -1, min = -1;
  function beat() {
    const now = T(), a = Math.floor(now * 60), b = Math.floor(now);
    for (const t of s.timers.filter(x => x.paused == null && x.end <= now)) { s.timers = s.timers.filter(x => x !== t); ringTimer(t); }
    if (now > checked) {
      const d = today();
      for (const r of [...ringsOn(d - 1), ...ringsOn(d)]) if (r.min > checked && r.min <= now && !r.skipped) { s.snoozed = s.snoozed.filter(z => !(r.snoozed && z.id === r.id)); if (now - r.min < 2) ringAlarm(r); }
      checked = now;
    }
    if (a !== sec) { sec = a; emit('second', { T: now }); }
    if (b !== min) { min = b; emit('minute', { T: now }); emit('change', { type: 'minute' }); }
  }

  /* ---- for showing it off: the time of day, a ring on demand, start over ---- */
  const TIMES = { morning: 425, afternoon: 860, evening: 1175, night: 1360 };
  function restart(kind) { undoList.length = 0; queue = []; const was = ringing; ringing = null; picked = 0; s = seed(); checked = T(); sec = min = -1; if (was) emit('stop', was); emit('reset', { kind }); emit('change', { type: 'reset' }); }
  L.demo = {
    at: 'now',
    /** 'now' is the real time; the others jump to that part of today, with data that fits it. */
    time(k) { day0 = midnight(new Date()); shift = k in TIMES ? day0.getTime() + TIMES[k] * 60000 - Date.now() : 0; L.demo.at = k in TIMES ? k : 'now'; restart('time'); },
    ring() { const n = upcoming()[0]; if (n) ringAlarm({ ...n, time: time(T()) }); else startRing({ kind: 'alarm', id: 0, gid: 0, title: 'Wake up', group: 'Work days', time: time(T()), snooze: 10 }); },
    /** The timer in front runs out in a moment. */
    finishTimer(sec = 4) { let t = timer(timers().main?.id); if (!t) { t = { id: ++s.uid, name: 'Tea', total: 240, end: 0, paused: null }; s.timers.push(t); } t.paused = null; t.end = T() + sec / 60; picked = t.id; emit('timerresume', { id: t.id }); emit('change', { type: 'timer' }); },
    reset() { L.demo.time(L.demo.at); }
  };
  s = seed(); checked = T();
  L.start = () => { beat(); setInterval(beat, 200); };
  L.beat = beat;

  /* The page around the mockups talks to them with small messages. */
  addEventListener('message', e => {
    const q = e.data && e.data.ledger; if (!q || e.source !== parent) return;
    const K = window.Kit;
    ({ time: () => L.demo.time(q.v), ring: L.demo.ring, timer: () => L.demo.finishTimer(), reset: L.demo.reset, sound: () => K && (K.sound.on = !!q.v), hold: () => K && K.hold(!!q.v) })[q.do]?.();
  });
  L.tell = v => { if (parent !== window) parent.postMessage({ ledger: v }, '*'); };
})();
