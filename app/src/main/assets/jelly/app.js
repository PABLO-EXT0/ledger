/* Ledger: what the screens know and can do. The app (LedgerApp, Kotlin) owns every number and every rule; this file holds its last
   snapshot, sends what the user does, and works out only what changes by itself while time passes: "in 15 min", a running clock, the hour. */
(() => {
  'use strict';
  const DAYS_FULL = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  const EMPTY = { at: 0, is24: false, currency: '', hidden: false, canUndo: '', insets: {}, alarms: {}, routine: {}, money: {}, timers: {}, problems: [] };
  let S = EMPTY, seen = '', picked = 0, front = 0, loaded = false; const level = { part: 1, go: false };

  /* ---- events ---- */
  const subs = {};
  const on = (type, fn) => { (subs[type] = subs[type] || new Set()).add(fn); return () => subs[type].delete(fn); };
  const emit = (type, data = {}) => { for (const k of [type, '*']) for (const fn of [...subs[k] || []]) try { fn(data, type); } catch (e) { console.error(e); } };

  /* ---- clock, words and figures ---- */
  const now = () => Date.now(), pad = n => String(n).padStart(2, '0'), list = v => Array.isArray(v) ? v : [];
  const midnight = ms => { const d = new Date(ms); return new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime(); };
  const daysTo = ms => Math.round((midnight(ms) - midnight(now())) / 864e5);
  /** A time of day from minutes after midnight, written the way the phone writes it. */
  const time = min => { const t = ((Math.floor(min) % 1440) + 1440) % 1440, h = Math.floor(t / 60), m = pad(t % 60); if (S.is24) return { h: `${pad(h)}:${m}`, ap: '', text: `${pad(h)}:${m}` }; const x = `${h % 12 || 12}:${m}`, ap = h < 12 ? 'AM' : 'PM'; return { h: x, ap, text: `${x} ${ap}` }; };
  const timeAt = ms => { const d = new Date(ms); return time(d.getHours() * 60 + d.getMinutes()); };
  const until = ms => { const m = Math.ceil((ms - now()) / 60000); if (m <= 0) return 'now'; const h = Math.floor(m / 60), r = m % 60; return h >= 48 ? `in ${Math.floor(h / 24)} days` : !h ? `in ${m} min` : r ? `in ${h} h ${r} min` : `in ${h} h`; };
  const dayName = ms => { const k = daysTo(ms), d = new Date(ms); return k === 0 ? 'Today' : k === 1 ? 'Tomorrow' : k === -1 ? 'Yesterday' : k > 1 && k < 7 ? DAYS_FULL[(d.getDay() + 6) % 7] : d.toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short' }); };
  const num = n => Math.abs(Math.round(n || 0)).toLocaleString('en-US'), plain = n => (n < 0 ? '−' : '') + num(n), hid = () => !!(S.hidden || S.money.hidden);
  const clock = sec => { const s = Math.max(0, Math.ceil(sec - 0.0005)), h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60; return h ? `${h}:${pad(m)}:${pad(s % 60)}` : `${m}:${pad(s % 60)}`; };
  const length = sec => sec % 60 ? sec < 60 ? `${sec} s` : clock(sec) : sec < 3600 ? `${sec / 60} min` : sec % 3600 ? clock(sec) : `${sec / 3600} h`;

  /* ---- what time adds to the snapshot ---- */
  const ring = r => { const d = new Date(r.ms); return { ...r, title: r.title || 'Alarm', mins: (r.ms - now()) / 60000, until: until(r.ms), past: r.ms <= now(), day: dayName(r.ms), hour: d.getHours(), min: d.getHours() * 60 + d.getMinutes(), time: r.time || timeAt(r.ms) }; };
  const byTime = (a, b) => a.ms - b.ms, ahead = r => !r.past;
  function alarms() {
    const a = S.alarms, today = list(a.today).filter(r => daysTo(r.ms) >= 0).map(ring).sort(byTime), one = list(a.oneDay).map(ring).filter(ahead);
    // the ring that was next may have rung since the snapshot: then the one after it is next
    const first = a.next && ring(a.next), next = first && ahead(first) && !first.skipped ? first : [...today, ...one].filter(r => ahead(r) && !r.skipped).sort(byTime)[0] || null;
    return { next, today, later: today.filter(r => ahead(r) && !r.skipped && (!next || r.key !== next.key)), skipped: list(a.skipped).map(ring).filter(ahead).sort(byTime), oneDay: one, only: a.only == null ? null : a.only, groups: list(a.groups).map(g => ({ ...g, name: g.name || 'Group', alarms: list(g.alarms).map(x => ({ ...x, title: x.title || 'Alarm' })) })) };
  }
  function routine() {
    const r = S.routine, named = s => ({ ...s, name: s.name || 'Step' });
    return { done: 0, due: 0, left: 0, streak: 0, buyCost: 0, ...r, next: r.next ? named(r.next) : null, steps: list(r.steps).map(named), slots: list(r.slots).map(s => ({ ...s, steps: list(s.steps).map(named) })), stock: list(r.stock), low: list(r.low), buy: list(r.buy).map(named), history: list(r.history) };
  }
  function money() {
    const m = S.money;
    return { total: 0, coming: 0, free: 0, spent: 0, limit: 0, part: 0, perDay: 0, daysLeft: 1, monthPart: 0, month: '', today: 0, ...m, hidden: hid(), all: m.all || { limit: 0, spent: 0, part: 0 }, accounts: list(m.accounts).filter(a => !a.archived || a.balance).map(a => ({ ...a, name: a.name || 'Account' })), payable: list(m.accounts).filter(a => !a.archived).map(a => ({ ...a, name: a.name || 'Account' })), limits: list(m.limits), categories: list(m.categories).filter(c => c.key !== ''), due: list(m.due), bills: list(m.bills), log: list(m.log), quick: list(m.quick) };
  }
  const running = t => !(t.paused === true || !(t.end > 0));
  function timers() {
    const n = now(), all = list(S.timers.list).filter(t => !running(t) || t.end > n).map(t => {
      const go = running(t), left = (go ? t.end - n : t.left) / 1000, total = (t.total || 0) / 1000;
      return { id: t.id, name: t.name || (total ? length(Math.round(total)) : 'Timer'), left, total, part: total ? Math.max(0, Math.min(1, left / total)) : 1, paused: !go, clock: clock(left), ends: go ? `ends ${timeAt(t.end).text}` : 'paused' };
    }).sort((a, b) => a.paused - b.paused || a.left - b.left);
    const main = all.find(t => t.id === picked) || all[0] || null; front = main ? main.id : null;
    return { list: all, main, saved: list(S.timers.saved).map(p => ({ ...p, name: p.name || '', text: length(p.sec) })), quick: [5, 10, 15, 20, 25, 30] };
  }

  /* ---- to and from the app ---- */
  const same = s => { const { at, ...rest } = s; return JSON.stringify(rest); };
  /** Takes over a snapshot. False when it says nothing new. */
  function take(s) { if (!s || typeof s !== 'object' || !s.alarms) return false; loaded = true; const is = same(s); S = { ...EMPTY, ...s }; for (const k of ['alarms', 'routine', 'money', 'timers', 'insets']) S[k] = S[k] || {}; if (is === seen) return false; seen = is; return true; }
  const call = (name, ...a) => { const app = window.LedgerApp; if (!app) return null; try { return app[name](...a); } catch (e) { console.error(e); return null; } };
  const read = text => { try { return typeof text === 'string' ? JSON.parse(text) : text; } catch (e) { console.error(e); return null; } };
  /** Asks the app how things stand and tells the screens if something is different. */
  const pull = type => { if (take(read(call('state')))) emit('change', { type: type || 'pull' }); plan(); };
  /** Does one thing. Returns what came of it, or null when the app refused; then 'refused' says why. */
  function act(name, type, args, then) {
    const r = read(call('act', name, JSON.stringify(args))), data = r && r.data || {};
    if (r && r.state) take(r.state); else take(read(call('state')));
    if (!r || !r.ok) { emit('refused', { error: r && r.error || 'That did not work. Try again.', open: r && r.open || '' }); emit('change', { type: 'refused' }); plan(); return null; }
    if (then) then(data);
    emit(type, { ...data, label: r.label || '' }); emit('change', { type }); plan(); return data;
  }
  window.LedgerPush = (json, type) => { const s = read(json); if (take(s) && going) emit('change', { type: type || 'push' }); if (loaded && !going && L.start.then) L.start(L.start.then); plan(); };

  let going = false, waiting = 0;
  const L = window.Ledger = {
    INCOME: ['Salary', 'Freelance', 'Gift', 'Refund', 'Other'], on, now, alarms, routine, money, timers,
    fmt: { time, timeAt, num, money: plain, masked: n => hid() ? '••••' : plain(n), clock, length },
    get currency() { return S.currency || ''; }, get is24() { return !!S.is24; }, get canUndo() { return S.canUndo || ''; }, get insets() { return S.insets; }, get problems() { return list(S.problems); }, get sound() { return S.sound === true; }, get fontScale() { const f = +S.fontScale; return f > 0 ? Math.max(0.85, Math.min(1.4, f)) : 1; }, get loaded() { return loaded; },
    /** How full the large timer is, and whether it runs. Asked for every frame, so it makes nothing new. */
    level() { let t = null; for (const x of list(S.timers.list)) if (x.id === front) { t = x; break; } if (!t) return null; level.go = running(t); level.part = t.total > 0 ? Math.max(0, Math.min(1, (level.go ? t.end - now() : t.left) / t.total)) : 1; return level; },
    /** Minutes since midnight, the hour from 0 to 24, and the part of the day it falls in. */
    get minute() { const d = new Date(); return d.getHours() * 60 + d.getMinutes(); }, get hour() { return L.minute / 60; },
    get part() { const h = L.hour; return h < 5 ? 'night' : h < 10 ? 'morning' : h < 17 ? 'day' : h < 20.5 ? 'evening' : 'night'; },
    get dateText() { return new Date().toLocaleDateString('en-GB', { weekday: 'long', day: 'numeric', month: 'long' }); },

    skip: key => act('skip', 'skip', [key]), unskip: key => act('unskip', 'unskip', [key]),
    onlyToday: id => act('onlyToday', 'only', [id]),
    toggleGroup: id => act('toggleGroup', 'group', [id]), toggleAlarm: id => act('toggleAlarm', 'alarm', [id]),
    addAlarm: o => act('addAlarm', 'newalarm', [o]), moveAlarm: (id, min) => act('moveAlarm', 'movealarm', [id, min]), deleteAlarm: id => act('deleteAlarm', 'deletealarm', [id]),
    tick: key => act('tick', 'tick', [key]), skipStep: key => act('skipStep', 'stepskip', [key]), slotDone: slot => act('slotDone', 'slotdone', [slot]), buy: id => act('buy', 'buy', [id]),
    spend: o => act('spend', 'spend', [o]), addMoney: o => act('addMoney', 'income', [o]),
    deleteEntry: id => act('deleteEntry', 'delentry', [id]), logDue: id => act('logDue', 'due', [id]), skipDue: id => act('skipDue', 'dueskip', [id]), toggleHidden: () => act('toggleHidden', 'hidden', []),
    startTimer: (sec, name = '') => act('startTimer', 'timerstart', [sec, name], d => { if (d.id != null) picked = d.id; }), saveTimer: (sec, name = '') => act('saveTimer', 'timersave', [sec, name]),
    toggleTimer: id => { picked = id; return act('toggleTimer', 'timertoggle', [id]); }, addMinute: (id, n = 1) => { picked = id; return act('addMinute', 'timeradd', [id, n]); }, cancelTimer: id => act('cancelTimer', 'timercancel', [id]),
    /** Which timer is the large one is a matter of this page only. */
    pickTimer: id => { picked = id; emit('change', { type: 'timerpick' }); },
    undo: () => act('undo', 'undo', []),

    /** A page of the app itself. */
    open: route => call('open', route), buzz: kind => call('buzz', kind), drawn: () => call('ready'), scene: (name, dark) => call('scene', name, dark),
    /** Reads the first snapshot and keeps time from then on. */
    start(then) { L.start.then = then; if (going) return; if (!loaded) take(read(call('state'))); if (!loaded) { clearTimeout(waiting); waiting = setTimeout(() => L.start(then), 120); return; } clearTimeout(waiting); going = true; minuteNow = Math.floor(now() / 60000); then(); plan(); }
  };

  /* ---- time: one alarm clock of its own that sleeps until the next thing changes, and not at all while nobody looks ---- */
  let bell = 0, minuteNow = 0, asked = 0;
  function plan() {
    clearTimeout(bell); if (document.hidden || !going) return;
    const n = now(); let wait = 60000 - n % 60000;
    for (const t of list(S.timers.list)) if (running(t) && t.end > n) wait = Math.min(wait, (t.end - n) % 1000 || 1000);
    const a = S.alarms.next; if (a && a.ms > n) wait = Math.min(wait, a.ms - n);
    bell = setTimeout(beat, Math.max(16, wait + 4));
  }
  function beat() {
    if (document.hidden) return; const n = now(), m = Math.floor(n / 60000), over = list(S.timers.list).some(t => running(t) && t.end <= n) || (S.alarms.next && S.alarms.next.ms <= n);
    if (m !== minuteNow) { minuteNow = m; emit('minute'); emit('change', { type: 'minute' }); }
    if (list(S.timers.list).some(t => running(t) && t.end > n - 1500)) emit('second');
    // something ran out: the app rings by itself; a moment later its snapshot tells what is left. Not more often than every 2 s.
    if (over && n - asked > 2000) { asked = n; emit('change', { type: 'over' }); setTimeout(() => pull('over'), 700); }
    plan();
  }
  document.addEventListener('visibilitychange', () => { if (document.hidden) { clearTimeout(bell); return; } if (!going) return; pull('back'); emit('back'); const m = Math.floor(now() / 60000); if (m !== minuteNow) { minuteNow = m; emit('minute'); emit('change', { type: 'minute' }); } });
})();
