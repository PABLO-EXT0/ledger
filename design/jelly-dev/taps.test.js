/* node --test design/jelly-dev/taps.test.js
   A double tap on a button that acts on whatever is under it must act once. Loads the real page scripts over do-nothing stand-ins. */
const { test } = require('node:test'), assert = require('node:assert'), fs = require('fs'), path = require('path'), vm = require('vm');

/* anything the scripts touch that the test does not care about */
const nothing = () => {
  const own = new Map();
  const any = new Proxy(function () {}, {
    get: (_, k) => k === Symbol.iterator ? function* () {} : k === Symbol.toPrimitive ? () => 0 : own.has(k) ? own.get(k) : any,
    set: (_, k, v) => { own.set(k, v); return true; }, apply: () => any, construct: () => any
  });
  return any;
};
const stub = real => { const rest = nothing(); return new Proxy(real, { get: (o, k) => k in o ? o[k] : rest[k] }); };

function page() {
  const done = [], clock = { now: 1000 };
  let cost = 0; // how long the app takes to answer
  const act = name => id => { done.push(`${name} ${id}`); clock.now += cost; };
  const Ledger = stub({ alarms: () => ({ next: { key: 'a' } }), routine: () => ({ next: { key: 's' } }), skip: act('skip'), tick: act('tick'), buy: act('buy') });
  const Jelly = stub({ AREAS: [] }), window = { Jelly, Kit: stub({}), Ledger };
  const context = { window, document: nothing(), performance: { now: () => clock.now }, addEventListener() {}, setTimeout() {}, clearTimeout() {} };
  vm.createContext(context);
  for (const f of ['shell.js', 'routine.js', 'start.js']) vm.runInContext(fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/jelly', f), 'utf8'), context, { filename: f });
  return { tap: hook => Jelly.act(hook), done, wait: ms => { clock.now += ms; }, slow: ms => { cost = ms; } };
}

for (const [hook, other, said] of [['skip', 'skip', 'skip a'], ['tick-next', 'tick-next', 'tick s'], ['bought:1', 'bought:2', 'buy 1']]) {
  test(`${hook}: the second tap of a double tap does nothing`, () => {
    const p = page(); p.tap(hook); p.wait(150); p.tap(other);
    assert.deepStrictEqual(p.done, [said]);
    p.wait(700); p.tap(hook);
    assert.deepStrictEqual(p.done, [said, said]);
  });
  test(`${hook}: also when the tap waited for a slow answer`, () => {
    const p = page(); p.slow(2000); p.tap(hook); p.tap(other);
    assert.deepStrictEqual(p.done, [said]);
  });
}
