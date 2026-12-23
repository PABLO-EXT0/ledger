/* Jelly: wet and small sounds, all in one key (A, pentatonic), all quiet. */
(() => {
  'use strict';
  const J = window.Jelly, K = window.Kit, NOTE = [220, 246.9, 277.2, 329.6, 370], tone = n => NOTE[((n % 5) + 5) % 5] * 2 ** Math.floor(n / 5), near = v => v * (0.97 + Math.random() * 0.06), last = {};
  // the same sound never twice within a moment, so a burst does not turn into noise
  const once = (k, ms, fn) => { const t = performance.now(); if (t - (last[k] || -1e9) < ms) return; last[k] = t; fn(); };
  /** A bubble: a short tone whose pitch slides up, as a bubble's does. */
  const pop = (f, vol = 0.3, dur = 0.07, at = 0) => K.blip({ f: near(f), to: f * 1.9, dur, vol, at, attack: 0.003 });
  /** Something heavy and soft landing: the pitch falls, a little wet hiss on top, then it wobbles. */
  const plop = (f, vol = 0.4, at = 0) => { K.blip({ f: near(f * 1.7), to: f * 0.7, dur: 0.11, vol, at }); K.noise({ f: 900, to: 380, q: 1.4, dur: 0.05, vol: vol * 0.35, at }); K.blip({ f: f * 0.8, to: f * 0.95, dur: 0.12, vol: vol * 0.3, at: at + 0.09, attack: 0.03 }); };
  const wet = (from, to, dur, vol, at = 0) => K.noise({ f: from, to, q: 3.2, dur, vol, at, attack: dur * 0.25 });
  J.sound = {
    press: w => once('press', 30, () => K.blip({ f: near(w > 120 ? 170 : 240), to: w > 120 ? 120 : 165, dur: 0.05, vol: 0.2 })),
    touch: () => once('touch', 60, () => { wet(500, 900, 0.07, 0.12); K.blip({ f: 130, to: 165, dur: 0.09, vol: 0.2, attack: 0.02 }); }),
    release: far => { const v = Math.min(1, far / 160); K.blip({ f: near(150 + v * 90), to: 95, dur: 0.12 + v * 0.1, vol: 0.14 + v * 0.16 }); if (v > 0.3) pop(tone(4), 0.12, 0.06, 0.06); },
    pop: (rate = 1, vol = 0.26) => pop(520 * rate, vol),
    plop: (rate = 1) => plop(210 * rate, 0.36),
    step: n => once('step', 24, () => pop(tone(5 + (((n % 10) + 10) % 10)) * 0.9, 0.2, 0.05)),
    key: n => { pop(tone(4 + n), 0.24, 0.06); K.noise({ f: 700, q: 2, dur: 0.03, vol: 0.08 }); },
    open: () => { wet(260, 700, 0.16, 0.14); plop(165, 0.26, 0.05); }, back: () => { wet(700, 260, 0.14, 0.12); K.blip({ f: 230, to: 140, dur: 0.12, vol: 0.18 }); },
    swap: () => { wet(320, 820, 0.18, 0.16); plop(147, 0.34, 0.12); pop(tone(6), 0.12, 0.06, 0.2); },
    ooze: on => { wet(on ? 300 : 640, on ? 760 : 280, 0.17, 0.2); pop(on ? tone(7) : tone(3), 0.2, 0.07, 0.13); },
    melt: () => { wet(620, 210, 0.26, 0.2); for (let i = 0; i < 3; i++) pop(tone(7 - i * 2), 0.12, 0.06, 0.05 + i * 0.07); },
    pour: (d = 0.5) => { wet(420, 1100, d * 0.8, 0.22); for (let i = 0; i < 5; i++) pop(tone(3 + i), 0.14, 0.05, d * (0.25 + i * 0.13)); },
    land: () => plop(150, 0.42), splat: () => { plop(98, 0.6); K.noise({ f: 1500, to: 300, q: 0.8, dur: 0.16, vol: 0.32 }); for (let i = 0; i < 4; i++) pop(tone(4 + i * 2), 0.14, 0.05, 0.1 + i * 0.055); },
    no: () => { K.blip({ f: 150, to: 120, dur: 0.07, vol: 0.3 }); K.blip({ f: 135, to: 105, dur: 0.09, vol: 0.3, at: 0.1 }); },
    rattle: () => { for (let i = 0; i < 4; i++) pop(tone(6 + Math.floor(Math.random() * 6)), 0.09, 0.03, i * 0.035); }, crackle: () => { for (let i = 0; i < 6; i++) K.noise({ f: 2600 + Math.random() * 1600, q: 2, dur: 0.012, vol: 0.12, at: i * 0.03 + Math.random() * 0.015 }); },
    /** One bar of ringing: four soft bubbles that climb, another tune for a timer. */
    ring: (timer, n) => (timer ? [7, 9, 7, 11] : [5, 7, 9, 12]).forEach((k, i) => { const f = tone(k + (n % 4 === 3 ? 1 : 0)); K.blip({ f: f * 0.94, to: f, dur: 0.24, vol: Math.min(0.6, 0.3 + n * 0.04), at: i * 0.15, attack: 0.008 }); K.blip({ f: f * 2, to: f * 2.02, dur: 0.1, vol: 0.1, at: i * 0.15 }); })
  };
})();
