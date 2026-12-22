/* What the four areas and the editors contain. Each direction gives them its own frame, order and look. */
const AREAS = ['alarms', 'routine', 'money', 'timer'], NAME = { alarms: 'Alarms', routine: 'Routine', money: 'Money', timer: 'Timer' };
const fig = (t, u = '') => `<strong class="fig" style="--n:${Math.max(1, String(t).length / 6.4).toFixed(2)}">${t}${u ? `<small>${u}</small>` : ''}</strong>`;
const live = app => {
  const T = clock.T(), n = app.upcoming()[0], [d, k] = app.progress(), t = app.s.timers[0], nx = app.nextItem(), [a, b] = n ? hm(n.min) : ['Off', ''];
  return {
    alarms: { n, f: a, u: b, t: n ? esc(n.a.label || 'Alarm') : 'No alarm', l: n ? until(n.min - T) : 'coming up' },
    routine: { n: nx, f: `${d}/${k}`, u: '', t: nx ? esc(nx.p.name) : 'All done', l: nx ? `next, ${nx.name.toLowerCase()}` : 'for today' },
    money: { f: app.m(app.total()), u: '', t: `${app.m(app.perDay())} a day`, l: 'left to spend' },
    timer: { n: t, f: t ? dur(app.left(t)) : '0:00', u: '', t: t ? esc(t.name || durName(t.total)) : 'Timer', l: t ? (t.paused != null ? 'paused' : 'ends ' + timeText(t.end)) : 'tap minutes to start' }
  };
};
const BODY = {
  alarms(app, lead = '') {
    const next = app.upcoming()[0], later = app.today().filter(r => r.key !== next?.key), one = app.oneDay().filter(a => a.once > 0);
    return `${lead}<div class="btns">${next ? btn('skip', next.key, 'Skip once', 'btn') + btn('editAlarm', next.a.id, 'Change', 'btn') : ''}${btn('newAlarm', '', ic('plus') + 'New', 'btn pri', 'New alarm')}</div>
      ${sec('Later today', later.map(r => `<div class="row ${r.skip ? 'off' : ''}" data-k="r${r.key}"><b class="t">${time(r.min)}</b><button type="button" class="main" data-a="${r.g.id ? 'open' : 'editAlarm'}" data-v="${r.g.id ? 'group:' + r.g.id : r.a.id}"><b>${esc(r.a.label)}</b><small>${r.g.id ? esc(r.g.name) : '<em class="one">One day only</em>'}</small></button>${btn('skip', r.key, r.skip ? 'Unskip' : 'Skip', 'mini')}</div>`).join('') || '<p class="hint">Nothing else today.</p>')}
      ${sec('One day only', one.map(a => `<div class="row" data-k="o${a.id}"><b class="t">${time(a.min)}</b><button type="button" class="main" data-a="editAlarm" data-v="${a.id}"><b>${esc(a.label || 'Alarm')}</b><small>${a.once < 2 ? shortDate(a.once) : DAYS[wd(a.once)]}, then it deletes itself</small></button></div>`).join('') || '<p class="hint">For something that happens once. It rings, then deletes itself.</p>', btn('newAlarm', 0, 'Add', 'mini', 'Add a one-day alarm'))}
      ${sec('Groups', app.s.groups.map(g => row(esc(g.name), dayText(g.days), sw('group', g.id, g.on, g.name + ' on or off'), 'open', 'group:' + g.id, g.on ? '' : 'off')).join(''), btn('newGroup', '', 'Add', 'mini', 'Add a group'))}
      ${sec('Only one group today', `<div class="chips">${app.s.groups.filter(g => g.days[0] === '1').map(g => chip('override', g.id, app.s.override === g.id, esc(g.name))).join('')}</div>`)}`;
  },
  slot(app, k) {
    return app.items(k).map(p => {
      const key = p.id + ':' + k, st = app.log(p, k);
      return `<div class="row item ${st || ''}" data-k="i${key}"><button type="button" class="tick" role="checkbox" aria-checked="${st === 'done'}" data-a="tick" data-v="${key}" aria-label="${esc(p.name)}">${ic('check')}</button><button type="button" class="main" data-a="open" data-v="product:${p.id}"><b>${esc(p.name)}</b><small>${st === 'skip' ? 'Skipped today' : p.left <= 10 && !p.spares ? `<em class="warn">${p.left} days left</em>` : p.opt ? 'Optional' : esc(p.note)}</small></button>${p.timer && !st ? btn('timer', p.timer + ':' + p.name, durName(p.timer), 'mini', 'Start timer for ' + p.name) : ''}${st !== 'done' ? btn('skipItem', key, st ? 'Undo' : 'Skip', 'mini') : ''}</div>`;
    }).join('');
  },
  routine(app, lead = '') {
    return `${lead}${SLOTS.map(([k, name]) => { if (!app.items(k).length) return ''; const [x, y] = app.progress(k); return sec(name, BODY.slot(app, k), x < y ? btn('allDone', k, 'All done', 'mini') : ''); }).join('')}
      ${sec('More', row('This week', '', ic('next'), 'open', 'week') + row('Shopping list', '', `<span class="amt">${app.low().length}</span>`, 'open', 'shopping') + row('History', '', ic('next'), 'open', 'history') + row('All products', '', `<span class="amt">${app.s.products.length}</span>`, 'open', 'products'))}`;
  },
  money(app, lead = '') {
    const lim = ['', ...CATS.filter(c => app.s.limits[c])], f = app.found(); let day = null;
    return `${lead}<div class="btns">${btn('hide', '', ic(app.hidden ? 'eyeoff' : 'eye'), 'btn sq', app.hidden ? 'Show amounts' : 'Hide amounts')}${btn('newEntry', 'add', 'Add money', 'btn')}${btn('newEntry', 'pay', ic('plus') + 'Expense', 'btn pri')}</div>
      ${app.s.due.map(x => `<div class="due" data-k="d${x.id}"><b>${x.name} is due</b><span>${app.m(x.amt)} from ${app.accName(x.acc)}</span><div class="btns">${btn('skipDue', x.id, 'Skip', 'btn')}${btn('logDue', x.id, 'Log it', 'btn pri')}</div></div>`).join('')}
      ${sec('Spent in December', lim.map(c => { const s = app.spent(c), p = s / (app.s.limits[c] || 1); return `<button type="button" class="bar ${p > 1 ? 'past' : ''}" data-k="b${c}" ${c ? `data-a="cat" data-v="${c}" aria-pressed="${app.cat === c}"` : 'data-a="open" data-v="limits"'}><b>${c || 'All spending'}</b><span>${app.m(s)}<small> of ${app.m(app.s.limits[c])}</small></span><i><u style="width:${Math.min(100, p * 100)}%"></u></i></button>`; }).join(''), btn('open', 'limits', 'Limits', 'mini'))}
      ${sec('Accounts', app.s.accounts.map(a => row(a.name, '', `<span class="amt lg">${app.m(app.bal(a.id))}</span>`, 'acc', a.id, app.acc === a.id ? 'sel' : '')).join(''))}
      ${sec('Log', `<label class="find">${ic('search')}<input data-i="q" id="${app.root.id}-q" value="${esc(app.q)}" placeholder="Search" aria-label="Search the log"></label>` + (f.map(e => { const h = e.d !== day ? `<h4>${shortDate(e.d)}</h4>` : ''; day = e.d; return h + row(esc(e.note || e.cat), [e.cat, app.accName(e.acc)].filter(Boolean).join(', '), `<span class="amt">${sum(e)}${app.m(e.amt)}</span>`, 'editEntry', e.id); }).join('') || '<p class="hint">Nothing matches.</p>'), app.acc || app.cat || app.q ? `${f.length} shown` : '')}`;
  },
  timer(app, lead = '') {
    const t = app.s.timers[0];
    return `${lead}${t ? `<div class="btns">${btn('cancel', t.id, 'Cancel', 'btn')}${btn('more', t.id, '+1 min', 'btn')}${btn('pause', t.id, t.paused != null ? 'Resume' : 'Pause', 'btn pri')}</div>` : ''}
      ${app.s.timers.slice(1).map(o => row(esc(o.name || durName(o.total)), o.paused != null ? 'Paused' : 'Ends ' + timeText(o.end), `<span class="amt lg">${dur(app.left(o))}</span>`, 'pick', o.id)).join('')}
      <div class="mins">${[5, 10, 15, 20, 25, 30].map(m => btn('timer', m * 60, `${m}<small>min</small>`, '', `Start ${m} minutes`)).join('')}</div><div class="btns">${btn('newTimer', '', 'Other length', 'btn')}</div>
      ${sec('Saved', app.s.saved.map(x => row(esc(x.name), durName(x.sec), btn('timer', x.sec + ':' + x.name, ic('play'), 'arrow', 'Start ' + x.name))).join(''))}`;
  }
};
/* title, body and fixed foot of whatever is open on top */
const sheet = app => {
  const { v } = app.view, d = app.draft;
  if (v === 'alarm') {
    const [a, b] = hm(d.min), off = d.g == 0 ? d.once * 1440 + d.min - clock.T() : (d.min - clock.T() % 1440 + 1440) % 1440 || 1440;
    return [d.id ? 'Edit alarm' : 'New alarm', `<div class="when">${fig(a)}<div class="chips two">${['AM', 'PM'].map(x => chip('ampm', x, x === b, x)).join('')}</div></div><p class="hint">Type it: 6 3 0. ${d.g == 0 && off > 0 ? `Rings ${until(off)}.` : ''}</p>${PAGES.alarmFields(app)}`, pad('tkey', '00') + btn('saveAlarm', '', `Save ${a} ${b}`, 'btn pri')];
  }
  if (v === 'entry') {
    const pay = d.type === 'pay', add = d.type === 'add', cats = pay ? CATS : ['Salary', 'Freelance', 'Gift', 'Refund', 'Other'];
    return [d.id ? 'Edit entry' : 'New entry', `<div class="chips">${TYPES.map(([k, n]) => chip('type', k, d.type === k, n)).join('')}</div>${fig(d.expr ? d.expr.split('+').map(x => x ? num(x) : '').join('+') : '0')}<p class="hint">${/\+\d/.test(d.expr) ? `Adds up to ${num(app.amount())}` : pay || add ? 'Type the amount, then tap a category to save' : 'EGP'}</p>${pay && !d.id ? `<div class="chips">${RECENT.map(q => chip('repeat', q, false, q.split('|')[2] + ' ' + q.split('|')[0])).join('')}</div>` : ''}<div class="lab">${d.type === 'move' ? 'From' : 'Account'}</div><div class="chips">${app.s.accounts.filter(a => !['invest', 'withdraw'].includes(d.type) || a.invest).map(a => chip('set', 'acc=' + a.id, d.acc == a.id, a.name)).join('')}</div>${d.type === 'move' ? `<div class="lab">To</div><div class="chips">${app.s.accounts.map(a => chip('set', 'to=' + a.id, d.to == a.id, a.name)).join('')}</div>` : ''}<div class="lab">Day</div><div class="chips">${[0, -1, -2].map(n => chip('set', 'd=' + n, d.d == n, shortDate(n))).join('')}</div>${field('note', 'Note', d.note, 'Optional')}${d.id ? `<div class="btns">${btn('delEntry', d.id, 'Delete entry', 'btn')}</div>` : ''}`,
      pad('key', '+') + (pay || add ? `<div class="save">${cats.map(c => btn('saveEntry', c, c, d.id && d.cat === c ? 'was' : '', 'Save as ' + c)).join('')}</div>` : btn('saveEntry', '', 'Save', 'btn pri'))];
  }
  if (v === 'timerNew') { const x = d.digits.padStart(6, '0'); return ['New timer', `${fig(`${x.slice(0, 2)}:${x.slice(2, 4)}:${x.slice(4)}`)}<p class="hint">Hours, minutes, seconds</p>${field('name', 'Name', d.name, 'Optional')}`, pad('digit', '00') + `<div class="btns">${btn('startNew', 'save', 'Save and start', 'btn')}${btn('startNew', '', 'Start', 'btn pri')}</div>`]; }
  return [...PAGES[v](app), ''];
};
const over = app => { if (!app.stack.length) return ''; const { v, id } = app.view, [title, body, foot] = sheet(app); return `<div class="over" data-k="o${v}${id || ''}"><div class="ohead">${btn('back', '', ic('x'), 'arrow', 'Close')}<h2>${esc(title)}</h2></div><div class="obody">${body}</div>${foot ? `<div class="foot">${foot}</div>` : ''}</div>`; };
/* where an action started on one area leaves you */
const follow = (app, a) => { if (/Alarm$|^newGroup/.test(a)) app.tab = 'alarms'; if (/Entry$/.test(a)) app.tab = 'money'; };
