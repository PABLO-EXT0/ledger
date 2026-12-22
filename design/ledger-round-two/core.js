/* Shared logic for the second round of Ledger mockups: made-up data, the simulated clock, actions and undo.
   Each direction only draws. Times are minutes from midnight of Monday 21 December 2026 (day 0). */
const DAYS = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
const SLOTS = [['m', 'Morning'], ['s', 'Shower'], ['n', 'Night']];
const CATS = ['Food', 'Transport', 'Bills', 'Health', 'Shopping', 'Other'];
const ONE = { id: 0, name: 'One day only', days: '0000000', on: true, shift: 0, act: 0 }; // alarms without a group ring once, then delete themselves
const wd = d => ((d % 7) + 7) % 7;
const date = d => new Date(2026, 11, 21 + d);
const shortDate = d => d === 0 ? 'Today' : d === -1 ? 'Yesterday' : d === 1 ? 'Tomorrow' : date(d).toLocaleDateString('en-GB', { day: 'numeric', month: 'short' });
const esc = s => String(s).replace(/[&<>"']/g, c => '&#' + c.charCodeAt(0) + ';');
const num = n => Math.abs(Math.round(n)).toLocaleString('en-US');
const money = n => (n < 0 ? '−' : '') + num(n);
const hm = min => { const t = ((min % 1440) + 1440) % 1440, h = Math.floor(t / 60); return [`${h % 12 || 12}:${String(Math.floor(t % 60)).padStart(2, '0')}`, h < 12 ? 'AM' : 'PM']; };
const time = min => { const [a, b] = hm(min); return `${a}<small> ${b}</small>`; };
const timeText = min => hm(min).join(' ');
const until = m => { m = Math.ceil(m); const h = Math.floor(m / 60), r = m % 60; return h > 23 ? `in ${Math.floor(h / 24)} d${h % 24 ? ` ${h % 24} h` : ''}` : h ? `in ${h} h${r ? ` ${r} min` : ''}` : `in ${m} min`; };
const dur = s => { s = Math.max(0, Math.ceil(s)); const h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60, x = String(s % 60).padStart(2, '0'); return h ? `${h}:${String(m).padStart(2, '0')}:${x}` : `${m}:${x}`; };
const durName = s => s % 60 ? `${s} sec` : `${s / 60} min`;
const dayText = mask => mask === '1111111' ? 'Every day' : mask === '1111100' ? 'Weekdays' : mask === '0000011' ? 'Weekends' : [...mask].map((c, i) => c === '1' ? DAYS[i].slice(0, 3) : '').filter(Boolean).join(', ') || 'No days';

const ICON = {
  bell: 'M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 21h4', check: 'M4.5 12.5l5 5 10-11', wallet: 'M4 7h15v12H4zM4 7l11-3v3M15.5 13h.5',
  timer: 'M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16zM12 13V9M9.5 2h5', plus: 'M12 4v16M4 12h16', back: 'M15 5l-7 7 7 7', next: 'M9 5l7 7-7 7',
  gear: 'M4 8h9M19 8h1M4 16h1M11 16h9M16 5.5v5M8 13.5v5', eye: 'M2.5 12s3.5-6.5 9.5-6.5S21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12zM12 14.7a2.7 2.7 0 1 0 0-5.4 2.7 2.7 0 0 0 0 5.4z',
  eyeoff: 'M3 10c2 3.5 5 5.5 9 5.5s7-2 9-5.5M5.5 13.5L3.5 16M12 15.5V19M18.5 13.5l2 2.500', x: 'M5 5l14 14M19 5L5 19', play: 'M7 4.500v15l12-7.500z', pause: 'M8 5v14M16 5v14',
  search: 'M10.500 17a6.500 6.500 0 1 0 0-13 6.500 6.500 0 0 0 0 13zM15.500 15.500L21 21', trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13', del: 'M9 5h12v14H9l-6-7zM12.500 9.500l5 5M17.500 9.500l-5 5', cart: 'M3 4h3l2.500 11H18l2.500-8H7M9.500 20h.01M17 20h.01'
};
const ic = n => `<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="${ICON[n]}"/></svg>`;
const btn = (a, v, body, cls = '', label = '') => `<button type="button" data-a="${a}" data-v="${esc(v ?? '')}" class="${cls}"${label ? ` aria-label="${esc(label)}"` : ''}>${body}</button>`;
const sw = (a, v, on, label) => `<button type="button" class="sw" role="switch" aria-checked="${!!on}" data-a="${a}" data-v="${esc(v)}" aria-label="${esc(label)}"><i></i></button>`;
const chip = (a, v, on, body) => `<button type="button" class="chip" aria-pressed="${!!on}" data-a="${a}" data-v="${esc(v)}">${body}</button>`;
const week7 = mask => `<span class="week" aria-label="${dayText(mask)}">${[...mask].map((c, i) => `<i class="${c === '1' ? 'on' : ''}">${DAYS[i][0]}</i>`).join('')}</span>`;

/* ---- clock ---- */
const clock = {
  at: 372, real: performance.now(), // opens at 6:12 AM
  T() { return this.at + (performance.now() - this.real) / 60000; },
  set(m) { this.at = m; this.real = performance.now(); }
};

/* ---- made-up data ---- */
function seed() {
  let id = 1;
  const al = (g, h, m, label, o = {}) => ({ id: id++, g, min: h * 60 + m, label, on: true, next: false, snooze: 10, rep: 'group', days: '0000000', vib: 'Group', ...o });
  const pr = (name, cat, price, note, m, s, n, left, spares, timer = 0, opt = false) => ({ id: id++, name, cat, price, note, m, s, n, left, spares, timer, opt, status: 'Active' });
  const all = '1111111', no = '0000000';
  let e = 100;
  const en = (d, acc, type, amt, cat = '', note = '', to = 0) => ({ id: e++, d, acc, type, amt, cat, note, to });
  return {
    groups: [
      { id: 1, name: 'Weekday mornings', days: '1111100', on: true, shift: 0, act: 5 },
      { id: 2, name: 'Late start', days: '1111100', on: false, shift: 0, act: 1 },
      { id: 3, name: 'Gym days', days: '1010100', on: true, shift: 0, act: 3 },
      { id: 4, name: 'Weekend', days: '0000011', on: true, shift: 0, act: 2 },
      { id: 5, name: 'Wind down', days: all, on: true, shift: 0, act: 4 }
    ],
    alarms: [
      al(1, 6, 30, 'Wake up'), al(1, 6, 45, 'Really, get up', { snooze: 5 }), al(1, 7, 20, 'Leave for work'), al(1, 13, 0, 'Lunch break'),
      al(2, 8, 30, 'Wake up'), al(2, 9, 15, 'Leave for work'),
      al(3, 17, 30, 'Pack gym bag'), al(3, 18, 0, 'Gym'), al(3, 19, 30, 'Protein shake'),
      al(4, 9, 0, 'Slow wake up'), al(4, 11, 0, 'Call family'), al(4, 20, 0, 'Movie night'),
      al(0, 16, 15, 'Call the dentist', { rep: 'once', once: 0 }), al(0, 10, 0, 'Passport office', { rep: 'once', once: 2 }),
      al(5, 23, 0, 'Screens off'), al(5, 0, 30, 'Lights out', { next: true })
    ],
    skips: [], override: 0, excl: no, trash: [],
    products: [
      pr('Multivitamin', 'Supplements', 210, 'With breakfast', all, no, no, 57, 1), pr('Face wash', 'Skin', 165, 'Massage 60 seconds', all, no, all, 31, 0, 60),
      pr('Moisturiser', 'Skin', 240, 'While skin is damp', all, no, no, 22, 0), pr('Sunscreen SPF 50', 'Skin', 320, 'Two finger lengths', '1111110', no, no, 9, 0),
      pr('Dandruff shampoo', 'Hair', 185, 'Leave on 5 minutes', no, '1001000', no, 40, 0, 300), pr('Body scrub', 'Body', 150, 'Not on shaved skin', no, '1000100', no, 64, 0, 0, true),
      pr('Retinol serum', 'Skin', 410, 'Pea-sized amount', no, no, '1010100', 4, 0), pr('Lip balm', 'Skin', 60, '', no, no, all, 80, 1, 0, true)
    ],
    logs: {},
    accounts: [{ id: 1, name: 'Everyday', open: 1475 }, { id: 2, name: 'Savings', open: 6000, invest: true }, { id: 3, name: 'Cash', open: 1500 }],
    entries: [
      en(-1, 1, 'pay', 145, 'Food', 'Groceries'), en(-1, 3, 'pay', 35, 'Transport', 'Metro'), en(-2, 1, 'pay', 260, 'Food', 'Dinner with Sam'),
      en(-3, 1, 'pay', 480, 'Shopping', 'Running socks and shorts'), en(-4, 3, 'pay', 60, 'Transport', 'Taxi'), en(-5, 1, 'pay', 190, 'Food', 'Groceries'),
      en(-7, 1, 'pay', 210, 'Health', 'Multivitamin'), en(-8, 1, 'move', 500, '', 'Cash for the week', 3), en(-9, 3, 'pay', 320, 'Food', 'Weekend market'),
      en(-11, 1, 'pay', 410, 'Health', 'Retinol serum'), en(-12, 1, 'pay', 620, 'Food', 'Big shop'), en(-14, 1, 'pay', 350, 'Shopping', 'Birthday present'),
      en(-16, 3, 'pay', 85, 'Transport', 'Taxi'), en(-17, 1, 'add', 900, 'Freelance', 'Logo job'), en(-19, 1, 'pay', 450, 'Bills', 'Electricity'),
      en(-26, 1, 'salary', 14000, 'Salary', ''), en(-30, 1, 'pay', 5150, 'Bills', 'Rent and more'), en(-40, 1, 'pay', 1900, 'Food', ''), en(-34, 1, 'pay', 720, 'Shopping', '')
    ],
    limits: { '': 6000, Food: 2200, Transport: 500, Health: 800, Shopping: 800 },
    due: [{ id: 1, name: 'Internet', amt: 350, acc: 1, cat: 'Bills', d: 0 }],
    bills: [{ name: 'Rent', amt: 4500, d: 7 }],
    timers: [], saved: [{ name: 'Tea', sec: 240 }, { name: 'Laundry', sec: 2700 }, { name: 'Focus', sec: 1500 }],
    remind: { m: [450, true], s: [1200, false], n: [1350, true] }, uid: 1000
  };
}

/* ---- keep the page's elements while redrawing, so transitions, focus and scroll survive ---- */
function morph(a, b) {
  const keyed = {}; for (const c of a.children) if (c.dataset.k) keyed[c.dataset.k] = c;
  let i = 0;
  for (const n of [...b.childNodes]) {
    const cur = a.childNodes[i], k = n.nodeType === 1 && n.dataset.k;
    const m = k ? keyed[k] : cur && !(cur.nodeType === 1 && cur.dataset.k) ? cur : null;
    if (m && m.nodeName === n.nodeName) { if (m !== cur) a.insertBefore(m, cur || null); patch(m, n); } else a.insertBefore(n, cur || null);
    i++;
  }
  while (a.childNodes.length > i) a.lastChild.remove();
}
function patch(m, n) {
  if (m.nodeType !== 1) { if (m.nodeValue !== n.nodeValue) m.nodeValue = n.nodeValue; return; }
  for (const { name, value } of [...n.attributes]) if (m.getAttribute(name) !== value && !(name === 'style' && m.dataset.live)) m.setAttribute(name, value);
  for (const { name } of [...m.attributes]) if (!n.hasAttribute(name) && !(name === 'style' && m.dataset.live)) m.removeAttribute(name);
  if (m.nodeName === 'INPUT') { if (document.activeElement !== m) m.value = n.getAttribute('value') || ''; return; }
  morph(m, n);
}

/* ---- one running copy of the app ---- */
class App {
  constructor(root, theme) {
    Object.assign(this, { root, theme, ui: {} }); this.reset();
    root.addEventListener('click', e => { const el = e.target.closest('[data-a]'); if (el && !el.disabled) this.act(el.dataset.a, el.dataset.v, el); });
    root.addEventListener('input', e => { const i = e.target.dataset.i; if (i) { (i === 'q' || i === 'cmd' ? this : this.draft)[i] = e.target.value; this.render(); } });
    root.addEventListener('pointerdown', e => { const h = e.target.closest('[data-hold]'); if (h) this.hold(h, e); });
    root.addEventListener('keydown', e => { if ((e.key === 'Enter' || e.key === ' ') && e.target.closest('[data-hold]')) { e.preventDefault(); this.act('stop'); } if (e.key === 'Escape') this.act('back'); });
    theme.mount?.(this);
  }
  reset() { this.s = seed(); this.tab = 'alarms'; this.stack = []; this.draft = {}; this.toast = null; this.ring = null; this.hidden = false; this.q = ''; this.cmd = ''; this.acc = 0; this.cat = ''; this.ui = this.theme.ui?.() || {}; }
  get view() { return this.stack.at(-1) || { v: this.tab }; }
  /* alarms */
  group(id) { return +id === 0 ? ONE : this.s.groups.find(g => g.id == id); }
  oneDay() { const T = clock.T(); return this.s.alarms.filter(a => a.g == 0 && a.once * 1440 + a.min > T).sort((a, b) => a.once * 1440 + a.min - b.once * 1440 - b.min); }
  alarm(id) { return this.s.alarms.find(a => a.id == id); }
  live(d) {
    const s = this.s, bit = wd(d);
    if (d === 0 && s.override) return [this.group(s.override)].filter(Boolean);
    const on = s.groups.filter(g => g.on && g.days[bit] === '1');
    return s.excl[bit] === '1' ? on.sort((a, b) => b.act - a.act).slice(0, 1) : on;
  }
  ringsOn(d) {
    const live = this.live(d).map(g => g.id);
    return this.s.alarms.filter(a => a.on && (a.rep === 'custom' ? this.group(a.g)?.on && a.days[wd(d)] === '1' : a.rep === 'once' ? a.once === d && this.group(a.g)?.on : live.includes(a.g)))
      .map(a => ({ a, g: this.group(a.g), d, key: a.id + ':' + d, min: d * 1440 + (a.next ? 1440 : 0) + a.min + (d === 0 ? this.group(a.g).shift : 0), skip: this.s.skips.includes(a.id + ':' + d) }))
      .sort((x, y) => x.min - y.min);
  }
  upcoming(from = clock.T(), n = 1, skipped = false) {
    const out = []; const d0 = Math.floor(from / 1440);
    for (let d = d0 - 1; d < d0 + 8 && out.length < n + 8; d++) out.push(...this.ringsOn(d).filter(r => r.min > from && (skipped || !r.skip)));
    return out.sort((x, y) => x.min - y.min).slice(0, n);
  }
  today() { const T = clock.T(); return this.ringsOn(0).filter(r => r.min > T); }
  /* routine */
  items(slot, d = 0) { return this.s.products.filter(p => p.status === 'Active' && p[slot][wd(d)] === '1'); }
  log(p, slot) { return this.s.logs[p.id + ':' + slot]; }
  progress(slot) {
    let due = 0, done = 0;
    for (const [k] of SLOTS) if (!slot || k === slot) for (const p of this.items(k)) { const l = this.log(p, k); if (!p.opt && l !== 'skip') { due++; if (l === 'done') done++; } }
    return [done, due];
  }
  nextItem() { const T = clock.T() % 1440, order = T < 1020 ? SLOTS : [SLOTS[2], SLOTS[1], SLOTS[0]]; for (const [k, name] of order) for (const p of this.items(k)) if (!p.opt && !this.log(p, k)) return { p, k, name }; }
  low() { return this.s.products.filter(p => p.left + p.spares * 30 <= 30 && p.status === 'Active'); }
  /* money */
  bal(id) { const a = this.s.accounts.find(x => x.id == id); return a.open + this.s.entries.reduce((t, e) => t + (e.acc == id ? ({ pay: -1, move: -1, invest: -1 }[e.type] || 1) * e.amt : 0) + (e.type === 'move' && e.to == id ? e.amt : 0), 0); }
  invested() { return this.s.entries.reduce((t, e) => t + (e.type === 'invest' ? e.amt : e.type === 'withdraw' ? -e.amt : 0), 0); }
  total() { return this.s.accounts.reduce((t, a) => t + this.bal(a.id), 0); }
  coming() { return this.s.due.reduce((t, x) => t + x.amt, 0) + this.s.bills.reduce((t, x) => t + x.amt, 0) + this.low().reduce((t, p) => t + p.price, 0); }
  spent(cat, from = -20, to = 0) { return this.s.entries.filter(e => e.type === 'pay' && e.d >= from && e.d <= to && (!cat || e.cat === cat)).reduce((t, e) => t + e.amt, 0); }
  perDay() { return Math.max(0, Math.floor((this.s.limits[''] - this.spent()) / 11)); }
  m(n) { return this.hidden ? '••••' : money(n); }
  found() { const q = this.q.trim().toLowerCase(); return this.s.entries.filter(e => e.d >= -20 && (!this.acc || e.acc == this.acc || e.to == this.acc) && (!this.cat || e.cat === this.cat) && (!q || (e.note + ' ' + e.cat + ' ' + this.accName(e.acc)).toLowerCase().includes(q))); }
  accName(id) { return this.s.accounts.find(a => a.id == id)?.name || ''; }
  /* timers */
  left(t) { return t.paused ?? (t.end - clock.T()) * 60; }
  amount() { return (this.draft.expr || '').split('+').reduce((t, x) => t + (+x || 0), 0); }

  say(msg, undo) { this.toast = { msg, undo, until: performance.now() + 5000 }; }
  undoable(msg, fn) { const before = structuredClone(this.s); fn(); this.say(msg, before); }
  open(v, id) { this.stack.push({ v, id }); this.ui.fresh = true; }
  close() { this.stack.pop(); this.ui.fresh = true; }

  hold(el, e) {
    e.preventDefault(); const t0 = performance.now(); let on = true; el.dataset.live = 1;
    const end = () => { on = false; el.style.setProperty('--p', 0); this.theme.holding?.(this, 0); removeEventListener('pointerup', end); removeEventListener('pointercancel', end); };
    addEventListener('pointerup', end); addEventListener('pointercancel', end);
    const step = () => { if (!on) return; const p = Math.min(1, (performance.now() - t0) / 1200); el.style.setProperty('--p', p); this.theme.holding?.(this, p); if (p === 1) { end(); this.act('stop'); } else requestAnimationFrame(step); };
    step();
  }
  tick() {
    const T = clock.T();
    if (this.toast && performance.now() > this.toast.until) this.toast = null;
    if (!this.ring) {
      const r = this.ringsOn(0).find(r => !r.skip && r.min <= T && r.min > T - 0.05 && !this.s.skips.includes('rang' + r.key));
      if (r) { this.s.skips.push('rang' + r.key); this.startRing(r); }
      const t = this.s.timers.find(t => t.paused == null && this.left(t) <= 0);
      if (t) { this.s.timers = this.s.timers.filter(x => x !== t); this.ring = { kind: 'timer', title: t.name || durName(t.total), sub: 'Timer finished', min: T, sec: t.total, name: t.name }; }
    }
    this.render();
  }
  startRing(r) { this.ring = { kind: 'alarm', title: r.a.label || 'Alarm', sub: r.g.name, min: r.min, snooze: r.a.snooze }; }

  act(a, v, el) {
    if (this.theme.act?.(this, a, v, el) !== true) (this[`do_${a}`] || (() => console.error('no action', a))).call(this, v, el);
    this.render();
  }
  do_none() {}
  do_tab(v) { this.tab = v; this.stack = []; this.ui.fresh = true; }
  do_open(v) { const [n, id] = v.split(':'); this.open(n, id); }
  do_back() { if (this.stack.length) this.close(); }
  do_undo() { if (this.toast?.undo) this.s = this.toast.undo; this.toast = null; }
  do_set(v) { const i = v.indexOf('='), k = v.slice(0, i); this.draft[k] = v.slice(i + 1); if (k === 'g') this.draft.rep = +this.draft.g ? 'group' : 'once'; }
  do_flip(v) { this.draft[v] = !this.draft[v]; }
  do_day(v) { const m = [...this.draft.days]; m[v] = m[v] === '1' ? '0' : '1'; this.draft.days = m.join(''); }
  /* alarms */
  do_group(id) { const g = this.group(id); g.on = !g.on; if (g.on) g.act = this.s.uid++; }
  do_alarm(id) { const x = this.alarm(id); x.on = !x.on; }
  do_skip(key) {
    const s = this.s, r = this.alarm(key.split(':')[0]);
    if (s.skips.includes(key)) s.skips = s.skips.filter(k => k !== key); else this.undoable(`${r.label || 'Alarm'} skipped, just this once`, () => this.s.skips.push(key));
  }
  do_skipToday(id) { this.undoable(`${this.group(id).name}: rest of today skipped`, () => this.today().filter(r => r.g.id == id).forEach(r => this.s.skips.push(r.key))); }
  do_override(id) { this.s.override = this.s.override == id ? 0 : +id; this.say(this.s.override ? `Today only: ${this.group(id).name}` : 'Back to the usual groups'); }
  do_shift(v) { const [id, n] = v.split(':'), g = this.group(id); g.shift = +n ? g.shift + +n : 0; }
  do_newAlarm(g) { g = +(g || 0); this.typed = ''; this.draft = { g, min: 420, label: '', rep: g ? 'group' : 'once', days: '0000000', next: false, snooze: 10, vib: 'Group', once: 1 }; this.open('alarm'); }
  do_editAlarm(id) { this.typed = ''; this.draft = { ...this.alarm(id) }; this.open('alarm'); }
  do_nudge(n) { this.draft.min = (this.draft.min + +n + 1440) % 1440; }
  do_min(n) { this.draft.min = +n; }
  do_tkey(v) {
    let x = this.typed || ''; const pm = this.draft.min >= 720; x = v === 'del' ? x.slice(0, -1) : x + v;
    if (v !== 'del' && x.length > 4) x = String(v); const h = +(x.length > 2 ? x.slice(0, -2) : x), m = x.length > 2 ? +x.slice(-2) : 0;
    if (h > 23 || m > 59) return this.say('That is not a time');
    this.typed = x; if (x) this.draft.min = (h > 12 || h === 0 ? h : h % 12 + (pm ? 12 : 0)) * 60 + m;
  }
  do_ampm(v) { this.draft.min = this.draft.min % 720 + (v === 'PM' ? 720 : 0); }
  do_saveAlarm() {
    const d = { ...this.draft, g: +this.draft.g, snooze: +this.draft.snooze, once: +this.draft.once, label: this.draft.label.trim() }, had = d.id;
    if (!d.g && d.once * 1440 + d.min <= clock.T()) d.once = 1;
    this.close();
    this.undoable(d.g ? `${timeText(d.min)} saved in ${this.group(d.g).name}` : `${shortDate(d.once)} at ${timeText(d.min)}, one day only`, () => { if (had) Object.assign(this.alarm(had), d); else this.s.alarms.push({ ...d, id: this.s.uid++, on: true }); });
  }
  do_delAlarm(id) { this.close(); this.undoable('Alarm moved to trash', () => { const x = this.alarm(id); this.s.alarms = this.s.alarms.filter(y => y !== x); this.s.trash.unshift({ kind: 'alarm', name: `${timeText(x.min)} ${x.label}`, x }); }); }
  do_newGroup() { this.draft = { name: '', days: '1111100' }; this.open('groupEdit'); }
  do_editGroup(id) { this.draft = { ...this.group(id) }; this.open('groupEdit'); }
  do_saveGroup() {
    const d = this.draft; if (!d.name.trim() || d.days === '0000000') return this.say(d.name.trim() ? 'Pick at least one day' : 'Give the group a name');
    this.close(); this.undoable(`${d.name} saved`, () => { if (d.id) Object.assign(this.group(d.id), { name: d.name, days: d.days }); else { const id = this.s.uid++; this.s.groups.push({ id, name: d.name, days: d.days, on: true, shift: 0, act: id }); this.open('group', id); } });
  }
  do_delGroup(id) { this.stack = []; this.undoable('Group moved to trash', () => { const g = this.group(id); this.s.trash.unshift({ kind: 'group', name: g.name, g, x: this.s.alarms.filter(a => a.g == id) }); this.s.groups = this.s.groups.filter(y => y !== g); this.s.alarms = this.s.alarms.filter(y => y.g != id); if (this.s.override == id) this.s.override = 0; }); }
  do_restore(i) { const [t] = this.s.trash.splice(i, 1); if (t.kind === 'group') { this.s.groups.push({ ...t.g, on: false }); this.s.alarms.push(...t.x); } else if (this.group(t.x.g)) this.s.alarms.push(t.x); this.say(`${t.name} restored`); }
  do_excl(i) { const m = [...this.s.excl]; m[i] = m[i] === '1' ? '0' : '1'; this.s.excl = m.join(''); }
  /* ringing */
  do_ring() { const r = this.upcoming()[0]; if (r) this.startRing(r); this.stack = []; }
  do_snooze() {
    const r = this.ring; this.ring = null;
    if (r.kind === 'timer') { this.s.timers.unshift({ id: this.s.uid++, name: r.name, total: 60, end: clock.T() + 1 }); this.say('One more minute'); } else this.say(`Snoozed until ${timeText(clock.T() + r.snooze)}`);
  }
  do_stop() { if (!this.ring) return; const k = this.ring.kind; this.ring = null; this.say(k === 'timer' ? 'Timer stopped' : 'Alarm stopped'); }
  /* routine */
  do_tick(v) { const s = this.s; if (s.logs[v] === 'done') delete s.logs[v]; else { s.logs[v] = 'done'; navigator.vibrate?.(10); } }
  do_skipItem(v) { const s = this.s, p = s.products.find(p => p.id == v.split(':')[0]); if (s.logs[v] === 'skip') delete s.logs[v]; else this.undoable(`${p.name} skipped today`, () => this.s.logs[v] = 'skip'); }
  do_allDone(k) { this.undoable(`${SLOTS.find(x => x[0] === k)[1]} done`, () => this.items(k).forEach(p => { if (!p.opt && !this.log(p, k)) this.s.logs[p.id + ':' + k] = 'done'; })); }
  do_newProduct() { this.draft = { name: '', note: '', price: '', m: '1111111', s: '0000000', n: '0000000', slot: 'm' }; this.open('productEdit'); }
  do_saveProduct() {
    const d = this.draft; if (!d.name.trim()) return this.say('Give the product a name'); this.close();
    this.undoable(`${d.name} added`, () => this.s.products.push({ id: this.s.uid++, cat: '', left: 30, spares: 0, timer: 0, opt: false, status: 'Active', name: d.name, note: d.note, price: +d.price || 0, m: '0000000', s: '0000000', n: '0000000', [d.slot]: '1111111' }));
  }
  do_status(v) { const [id, st] = v.split(':'); this.s.products.find(p => p.id == id).status = st; }
  do_bought(id) { const p = this.s.products.find(p => p.id == id); this.undoable(`${p.name} bought, ${num(p.price)} logged`, () => { const q = this.s.products.find(p => p.id == id); q.spares++; this.s.entries.unshift({ id: this.s.uid++, d: 0, acc: 1, type: 'pay', amt: q.price, cat: 'Health', note: q.name, to: 0 }); }); }
  /* money */
  do_hide() { this.hidden = !this.hidden; }
  do_acc(v) { this.acc = this.acc == v ? 0 : +v; }
  do_cat(v) { this.cat = this.cat === v ? '' : v; }
  do_newEntry(type) { this.draft = { expr: '', type: type || 'pay', acc: 1, to: 3, cat: type === 'add' ? 'Freelance' : 'Food', note: '', d: 0 }; this.open('entry'); }
  do_editEntry(id) { const e = this.s.entries.find(e => e.id == id); this.draft = { ...e, expr: String(e.amt), to: e.to || (e.acc === 3 ? 1 : 3), cat: e.cat || 'Food' }; this.open('entry'); }
  do_type(t) { const d = this.draft; d.type = t; d.cat = t === 'pay' ? 'Food' : t === 'add' ? 'Freelance' : ''; if (t === 'invest' || t === 'withdraw') d.acc = 2; if (d.to == d.acc) d.to = d.acc == 1 ? 3 : 1; }
  do_key(k) {
    let x = this.draft.expr || ''; const seg = x.split('+').at(-1);
    if (k === 'del') x = x.slice(0, -1); else if (k === '+') { if (seg) x += '+'; } else if (seg.length < 7 && !(k === '0' && !seg)) x += k;
    this.draft.expr = x;
  }
  do_repeat(v) { const [amt, cat, note] = v.split('|'); Object.assign(this.draft, { expr: amt, cat, note, type: 'pay' }); }
  do_saveEntry(cat) {
    const d = this.draft, amt = this.amount(); if (cat) d.cat = cat;
    if (!amt) return this.say('Type an amount first');
    if (d.type === 'move' && d.acc == d.to) return this.say('Pick two different accounts');
    this.close(); const w = { pay: 'spent on ' + d.cat, add: 'added to ' + this.accName(d.acc), salary: 'salary added', move: 'moved to ' + this.accName(d.to), invest: 'invested', withdraw: 'withdrawn' }[d.type];
    this.undoable(`${num(amt)} ${w}`, () => {
      const e = { d: +d.d, acc: +d.acc, type: d.type === 'add' && d.cat === 'Salary' ? 'salary' : d.type, amt, cat: ['pay', 'add'].includes(d.type) ? d.cat : '', note: d.note.trim(), to: d.type === 'move' ? +d.to : 0 };
      if (d.id) Object.assign(this.s.entries.find(x => x.id === d.id), e); else this.s.entries.unshift({ id: this.s.uid++, ...e });
      this.s.entries.sort((a, b) => b.d - a.d);
    });
  }
  do_delEntry(id) { this.close(); this.undoable('Entry deleted', () => this.s.entries = this.s.entries.filter(e => e.id != id)); }
  do_logDue(id) { const x = this.s.due.find(x => x.id == id); this.undoable(`${x.name} logged, ${num(x.amt)}`, () => { this.s.due = this.s.due.filter(y => y.id != id); this.s.entries.unshift({ id: this.s.uid++, d: 0, acc: x.acc, type: 'pay', amt: x.amt, cat: x.cat, note: x.name, to: 0 }); }); }
  do_skipDue(id) { const x = this.s.due.find(x => x.id == id); this.undoable(`${x.name} skipped this month`, () => this.s.due = this.s.due.filter(y => y.id != id)); }
  do_limit(v) { const [c, n] = v.split(':'); this.s.limits[c] = Math.max(0, (this.s.limits[c] || 0) + +n); }
  /* timers */
  do_timer(v) { const [sec, name = ''] = String(v).split(':'); if (!+sec) return this.say('Set a length first'); this.s.timers.unshift({ id: this.s.uid++, name, total: +sec, end: clock.T() + sec / 60 }); if (this.view.v === 'timerNew') this.close(); if (this.tab !== 'timer') this.say(`${name || durName(+sec)} timer started`); }
  tm(id) { return this.s.timers.find(t => t.id == id); }
  do_pause(id) { const t = this.tm(id); if (t.paused == null) t.paused = this.left(t); else { t.end = clock.T() + t.paused / 60; delete t.paused; } }
  do_more(id) { const t = this.tm(id); t.total += 60; if (t.paused != null) t.paused += 60; else t.end += 1; }
  do_cancel(id) { this.undoable('Timer cancelled', () => this.s.timers = this.s.timers.filter(t => t.id != id)); }
  do_pick(id) { const t = this.tm(id); this.s.timers = [t, ...this.s.timers.filter(x => x !== t)]; }
  do_newTimer() { this.draft = { digits: '', name: '' }; this.open('timerNew'); }
  do_digit(k) { let x = this.draft.digits; x = k === 'del' ? x.slice(0, -1) : (x + k).replace(/^0+/, '').slice(0, 6); this.draft.digits = x; }
  digitsSec() { const x = (this.draft.digits || '').padStart(6, '0'); return +x.slice(0, 2) * 3600 + +x.slice(2, 4) * 60 + +x.slice(4); }
  do_startNew(save) { const sec = this.digitsSec(), name = this.draft.name.trim(); if (sec && save) this.s.saved.push({ sec, name: name || durName(sec) }); this.do_timer(`${sec}:${name.replace(/:/g, ' ')}`); }
  /* settings */
  do_remind(k) { this.s.remind[k][1] = !this.s.remind[k][1]; }
  do_info(m) { this.say(m); }

  render() {
    const T = clock.T() % 1440, r = this.root; r.classList.toggle('night', T < 330 || T >= 1260);
    const t = document.createElement('template');
    t.innerHTML = this.theme.render(this) + (this.toast ? `<div class="toast" data-k="toast" role="status"><span>${esc(this.toast.msg)}</span>${this.toast.undo ? btn('undo', '', 'Undo') : ''}</div>` : '');
    morph(r, t.content); this.ui.fresh = false; this.theme.after?.(this);
  }
}

/* ---- second-level screens: same content everywhere, each direction gives them its own shape ---- */
const field = (i, label, v, ph = '', mode = 'text') => `<label class="field"><span>${label}</span><input data-i="${i}" id="f-${i}-${field.id}" value="${esc(v ?? '')}" placeholder="${esc(ph)}" inputmode="${mode}" autocomplete="off" maxlength="60"></label>`;
const dayPick = (a, mask) => `<div class="days">${[...mask].map((c, i) => `<button type="button" data-a="${a}" data-v="${i}" aria-pressed="${c === '1'}" aria-label="${DAYS[i]}">${DAYS[i][0]}</button>`).join('')}</div>`;
const sec = (t, body, extra = '') => `<section class="sec"><h3>${t}${extra ? `<span>${extra}</span>` : ''}</h3>${body}</section>`;
const row = (main, sub, right = '', a = '', v = '', cls = '') => `<div class="row ${cls}">${a ? `<button type="button" class="main" data-a="${a}" data-v="${esc(v)}">` : '<div class="main">'}<b>${main}</b>${sub ? `<small>${sub}</small>` : ''}${a ? '</button>' : '</div>'}${right}</div>`;
const stock = p => p.left <= 10 && !p.spares ? `<em class="warn">${p.left} days left</em>` : `${p.left} days left`;
const sum = e => ({ pay: '−', move: '', invest: '−' }[e.type] ?? '+');

const PAGES = {
  group: app => {
    const g = app.group(app.view.id); if (!g) return ['Group', ''];
    const list = app.s.alarms.filter(a => a.g === g.id).sort((a, b) => a.min + a.next * 1440 - b.min - b.next * 1440), next = Object.fromEntries(app.upcoming(clock.T(), 40, true).reverse().map(r => [r.a.id, r]));
    const runs = g.days[0] === '1' && g.on, nx = app.upcoming()[0];
    return [g.name, `<div class="lead"><div>${week7(g.days)}</div>${sw('group', g.id, g.on, g.name + ' on or off')}</div>
      ${sec('Alarms', list.map(a => { const r = next[a.id]; return `<div class="row alarm ${a.on && g.on ? '' : 'off'}" data-k="a${a.id}">${`<button type="button" class="main" data-a="editAlarm" data-v="${a.id}"><b class="t">${time(a.min + g.shift)}</b><small>${esc(a.label || 'Alarm')}${a.next ? ', after midnight' : ''}${r?.skip ? ', next one skipped' : nx?.a.id === a.id ? ', next' : ''}</small></button>`}${r ? btn('skip', r.key, r.skip ? 'Unskip' : 'Skip', 'mini', `${r.skip ? 'Unskip' : 'Skip'} next ${a.label}`) : ''}${sw('alarm', a.id, a.on, a.label + ' on or off')}</div>`; }).join('') || '<p class="hint">No alarms yet. Add the first one.</p>')}
      <div class="btns">${btn('newAlarm', g.id, ic('plus') + 'Add alarm', 'btn pri')}</div>
      ${runs ? sec('Just today', `<div class="shift"><span>Move all times</span>${btn('shift', g.id + ':-10', '−10', 'mini')}<b>${g.shift ? (g.shift > 0 ? '+' : '−') + Math.abs(g.shift) + ' min' : 'On time'}</b>${btn('shift', g.id + ':10', '+10', 'mini')}</div><div class="btns">${btn('skipToday', g.id, 'Skip rest of today', 'btn')}${g.shift ? btn('shift', g.id + ':0', 'Reset times', 'btn') : ''}</div>`) : ''}
      <div class="btns">${btn('editGroup', g.id, 'Rename or change days', 'btn')}${btn('delGroup', g.id, 'Delete', 'btn bad')}</div>`];
  },
  alarmFields: app => {
    const d = app.draft;
    return `${field('label', 'Label', d.label, 'What is it for?')}
      <div class="lab">Belongs to</div><div class="chips">${chip('set', 'g=0', d.g == 0, 'One day only')}${app.s.groups.map(g => chip('set', 'g=' + g.id, d.g == g.id, esc(g.name))).join('')}</div>
      ${d.g == 0 ? `<div class="lab">Rings on</div><div class="chips">${[0, 1, 2, 3, 4].filter(n => n || d.min > clock.T() % 1440).map(n => chip('set', 'once=' + n, d.once == n, n < 2 ? shortDate(n) : DAYS[n])).join('')}</div><p class="hint">Rings once, then deletes itself.</p>` : `<div class="lab">Repeats</div><div class="chips">${[['group', dayText(app.group(d.g)?.days || '')], ['custom', 'Custom days'], ['once', 'Once, tomorrow']].map(([k, l]) => chip('set', 'rep=' + k, d.rep === k, l)).join('')}</div>${d.rep === 'custom' ? dayPick('day', d.days) : ''}`}
      <div class="lab">Snooze, minutes</div><div class="chips">${[5, 10, 15, 20, 30].map(n => chip('set', 'snooze=' + n, d.snooze == n, n)).join('')}</div>
      <div class="lab">Vibration</div><div class="chips">${(d.g == 0 ? ['On', 'Off'] : ['Group', 'On', 'Off']).map(n => chip('set', 'vib=' + n, d.vib === n || (d.g == 0 && d.vib === 'Group' && n === 'On'), n === 'Group' ? 'Same as group' : n)).join('')}</div>
      ${d.g == 0 ? '' : `<div class="row"><div class="main"><b>Rings after midnight</b><small>Still counts as the day before</small></div>${sw('flip', 'next', d.next, 'Rings after midnight')}</div>`}
      ${d.id ? `<div class="btns">${btn('delAlarm', d.id, 'Delete alarm', 'btn bad')}</div>` : ''}`;
  },
  groupEdit: app => [app.draft.id ? 'Edit group' : 'New group', `${field('name', 'Name', app.draft.name, 'For example, Thursday home early')}<div class="lab">Rings on</div>${dayPick('day', app.draft.days)}<div class="btns">${btn('saveGroup', '', 'Save group', 'btn pri')}</div>`],
  product: app => {
    const p = app.s.products.find(p => p.id == app.view.id), when = SLOTS.filter(([k]) => p[k].includes('1'));
    return [p.name, `<p class="hint">${esc(p.note || p.cat)}</p><div class="nums"><div><b>${p.left}</b><small>days left</small></div><div><b>${p.spares}</b><small>${p.spares === 1 ? 'spare pack' : 'spare packs'}</small></div><div><b>${num(p.price)}</b><small>per pack</small></div></div>
      ${sec('Used', when.map(([k, n]) => `<div class="row"><div class="main"><b>${n}</b></div>${week7(p[k])}</div>`).join(''))}
      <div class="btns">${btn('bought', p.id, ic('cart') + 'Bought a pack', 'btn pri')}${p.timer ? btn('timer', p.timer + ':' + p.name, ic('play') + durName(p.timer) + ' timer', 'btn') : ''}</div>
      <div class="lab">Status</div><div class="chips">${['Active', 'Paused', 'Retired'].map(x => chip('status', p.id + ':' + x, p.status === x, x)).join('')}</div>`];
  },
  productEdit: app => ['New product', `${field('name', 'Name', app.draft.name, 'What do you use?')}${field('note', 'How to use it', app.draft.note, 'Optional')}${field('price', 'Price', app.draft.price, '0', 'numeric')}<div class="lab">When</div><div class="chips">${SLOTS.map(([k, n]) => chip('set', 'slot=' + k, app.draft.slot === k, n)).join('')}</div><div class="btns">${btn('saveProduct', '', 'Add product', 'btn pri')}</div>`],
  products: app => ['All products', app.s.products.map(p => row(esc(p.name), p.status !== 'Active' ? p.status : stock(p), `<span class="amt">${num(p.price)}</span>`, 'open', 'product:' + p.id)).join('') + `<div class="btns">${btn('newProduct', '', ic('plus') + 'Add product', 'btn pri')}</div>`],
  shopping: app => { const l = app.low(); return ['Shopping list', l.length ? `<p class="hint">Runs out within 30 days</p>${l.map(p => row(esc(p.name), `${stock(p)}, ${num(p.price)}`, btn('bought', p.id, 'Bought', 'mini'))).join('')}<div class="total"><span>Total</span><b>${num(l.reduce((t, p) => t + p.price, 0))}</b></div>` : '<p class="hint">Nothing to buy. No product runs out in the next 30 days.</p>']; },
  week: app => ['This week', DAYS.map((n, i) => sec(n + (i ? '' : ', today'), SLOTS.map(([k, s]) => { const l = app.items(k, i); return l.length ? `<p class="wk"><span>${s}</span>${l.map(p => esc(p.name)).join(', ')}</p>` : ''; }).join(''))).join('')],
  history: app => {
    const [done, due] = app.progress();
    return ['History', `<div class="nums"><div><b>12</b><small>day streak</small></div><div><b>17</b><small>full days in December</small></div></div><div class="cal">${DAYS.map(d => `<i class="h">${d[0]}</i>`).join('')}<i></i>${Array.from({ length: 31 }, (_, i) => { const n = i + 1; const c = n > 21 ? '' : n === 21 ? (done === due ? 'full now' : 'now') : n === 4 || n === 8 ? 'part' : n === 5 ? 'miss' : 'full'; return `<i class="${c}" aria-label="${n} December ${({ full: 'complete', part: 'partial', miss: 'missed' })[c] || ''}">${n}</i>`; }).join('')}</div><p class="key"><i class="full"></i>All done<i class="part"></i>Partly<i class="miss"></i>Missed</p>`];
  },
  limits: app => ['Limits', `<p class="hint">You get a warning near a limit and again when you pass it.</p>${['', ...CATS].map(c => `<div class="row"><div class="main"><b>${c || 'All spending'}</b><small>${app.m(app.spent(c))} spent</small></div>${btn('limit', c + ':-100', '−', 'mini', 'Lower ' + c)}<span class="amt">${app.s.limits[c] ? app.m(app.s.limits[c]) : 'None'}</span>${btn('limit', c + ':100', '+', 'mini', 'Raise ' + c)}</div>`).join('')}`],
  settings: app => ['Settings', `${sec('Exclusive days', `<p class="hint">On these days only one group rings: the one you switched on last.</p>${dayPick('excl', app.s.excl)}`)}
      ${sec('Routine reminders', SLOTS.map(([k, n]) => row(n, timeText(app.s.remind[k][0]), sw('remind', k, app.s.remind[k][1], n + ' reminder'))).join(''))}
      ${sec('Will my alarms ring?', ['Notifications', 'Exact alarms', 'Full-screen alarm', 'Battery unrestricted'].map(n => row(n, '', '<span class="ok">Ready</span>')).join('') + `<div class="btns">${btn('ring', '', 'Ring a test alarm', 'btn pri')}</div>`)}
      ${sec('Backup and trash', row('Automatic backup', 'Last saved yesterday, 9:00 PM', ic('next'), 'info', 'Backups work as today. Not drawn in this mockup') + row('Trash', app.s.trash.length + ' items', ic('next'), 'open', 'trash'))}`],
  trash: app => ['Trash', app.s.trash.length ? app.s.trash.map((t, i) => row(esc(t.name), t.kind === 'group' ? `Group, ${t.x.length} alarms` : 'Alarm', btn('restore', i, 'Restore', 'mini'))).join('') : '<p class="hint">Trash is empty. Deleted groups and alarms stay here for 30 days.</p>']
};
const pad = (a, corner) => `<div class="pad">${[1, 2, 3, 4, 5, 6, 7, 8, 9, corner, 0, 'del'].map(k => btn(a, k, k === 'del' ? ic('del') : k, k === 'del' || k === corner ? 'soft' : '', k === 'del' ? 'Erase' : k === '+' ? 'Plus' : '')).join('')}</div>`;
const TYPES = [['pay', 'Spend'], ['add', 'Add'], ['move', 'Move'], ['invest', 'Invest'], ['withdraw', 'Withdraw']];
const RECENT = ['35|Transport|Metro', '145|Food|Groceries', '60|Transport|Taxi'];
