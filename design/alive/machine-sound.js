/* Machine: every sound, made from short tones and hiss. All in one family: ticks around 2 to 4 kHz, bodies around 90 to 200 Hz. */
(() => {
  'use strict';
  const { blip, noise, sound } = Kit, r = (a, b) => a + (b - a) * Math.random(), M = window.M;
  let last = {}; // keeps fast repeated sounds from piling up
  const gate = (k, ms) => { const t = performance.now(); if (t - (last[k] || 0) < ms) return false; last[k] = t; return true; };
  const S = M.sound = {
    /** The light tick when a key goes over its click point. */
    tick(v = 1) { noise({ f: r(3300, 3900), q: 1.4, dur: 0.012, vol: 0.34 * v }); blip({ f: r(1500, 1700), to: 900, dur: 0.012, vol: 0.10 * v, type: 'triangle' }); },
    /** A key reaching the bottom, and coming back up. */
    key(v = 1) { noise({ f: 2600, q: 1.1, dur: 0.016, vol: 0.40 * v }); blip({ f: 190, to: 95, dur: 0.05, vol: 0.42 * v }); },
    keyUp(v = 1) { noise({ f: 3800, q: 1.6, dur: 0.010, vol: 0.16 * v }); },
    /** A latching key: catch, then a wooden clunk. */
    latch(v = 1) { noise({ f: 2300, q: 1.2, dur: 0.018, vol: 0.46 * v }); blip({ f: 165, to: 82, dur: 0.075, vol: 0.55 * v }); noise({ f: 3400, q: 2.2, dur: 0.012, vol: 0.2 * v, at: 0.032 }); },
    release(v = 1) { noise({ f: 3100, q: 1.6, dur: 0.014, vol: 0.32 * v }); blip({ f: 240, to: 150, dur: 0.04, vol: 0.22 * v }); },
    /** The bat switch: a sharp crack over the centre and a low thump in the panel. */
    snap(on, v = 1) { noise({ f: on ? 2900 : 2400, q: 0.9, dur: 0.014, vol: 0.62 * v }); noise({ f: 5200, q: 2, dur: 0.008, vol: 0.28 * v, at: 0.004 }); blip({ f: on ? 128 : 108, to: 52, dur: 0.11, vol: 0.62 * v, at: 0.004 }); blip({ f: on ? 820 : 700, to: 500, dur: 0.02, vol: 0.10 * v, type: 'square', cut: 2200 }); },
    creak() { if (gate('creak', 60)) noise({ f: r(700, 900), q: 5, dur: 0.02, vol: 0.06 }); },
    /** One tooth of the winding dial; no two are the same. */
    ratchet(up = true, v = 1) { if (!gate('ratchet', 14)) return; const k = r(0.94, 1.06); noise({ f: (up ? 3000 : 2300) * k, q: 2.4, dur: 0.012, vol: r(0.30, 0.42) * v }); blip({ f: (up ? 880 : 640) * k, to: 420, dur: 0.014, vol: 0.13 * v, type: 'triangle' }); },
    /** The escapement while a timer runs. */
    tock(v = 1) { noise({ f: r(4200, 4700), q: 4, dur: 0.007, vol: 0.09 * v }); },
    /** One flap landing. size about 1 for the big ones, 0.4 for the small. */
    flap(size = 1, end = false) { if (!gate('flap', 9)) return; noise({ f: r(1500, 2100) / Math.max(0.6, size), q: 1.0, dur: end ? 0.022 : 0.013, vol: (end ? 0.22 : 0.12) * Math.min(1, 0.45 + size * 0.5) }); },
    drum(v = 1) { if (!gate('drum', 26)) return; noise({ f: r(1700, 2000), q: 3, dur: 0.009, vol: 0.13 * v }); },
    /** The lever: a spring being pulled, then the pawl. */
    lever() { noise({ f: 900, to: 1500, q: 1.6, dur: 0.09, vol: 0.18 }); noise({ f: 2500, q: 1.2, dur: 0.018, vol: 0.5, at: 0.085 }); blip({ f: 150, to: 70, dur: 0.09, vol: 0.5, at: 0.085 }); },
    leverBack() { noise({ f: 1500, to: 900, q: 1.8, dur: 0.10, vol: 0.12 }); noise({ f: 2100, q: 1.2, dur: 0.014, vol: 0.28, at: 0.12 }); },
    /** One line of the printer, and the paper moving up one step. */
    print() { for (let i = 0; i < 4; i++) noise({ f: r(2600, 3400), q: 2.2, dur: 0.006, vol: r(0.12, 0.2), at: i * 0.012 }); noise({ f: 1100, q: 1.2, dur: 0.018, vol: 0.12, at: 0.052 }); },
    tear() { noise({ f: 2400, to: 5200, q: 0.8, dur: 0.13, vol: 0.30, attack: 0.02 }); },
    paper(v = 1) { if (gate('paper', 45)) noise({ f: r(3600, 4600), q: 0.9, dur: 0.03, vol: 0.06 * v, attack: 0.008 }); },
    /** Drawers on their rails: a run of the rollers and the thud at the stop. */
    slide() { noise({ f: 420, to: 700, q: 1.2, dur: 0.24, vol: 0.16, attack: 0.05 }); },
    thud(v = 1) { blip({ f: 92, to: 44, dur: 0.16, vol: 0.7 * v }); noise({ f: 500, q: 0.8, dur: 0.05, vol: 0.28 * v }); },
    shutter(shut) { for (let i = 0; i < 5; i++) noise({ f: shut ? 1500 - i * 90 : 1100 + i * 90, q: 1.8, dur: 0.012, vol: 0.18, at: i * 0.026 }); blip({ f: shut ? 120 : 170, to: 70, dur: 0.07, vol: 0.4, at: 0.13 }); },
    peg(out) { if (out) { blip({ f: 520, to: 1250, dur: 0.045, vol: 0.34 }); noise({ f: 2600, q: 1.4, dur: 0.014, vol: 0.28 }); for (let i = 0; i < 2; i++) blip({ f: 2300 - i * 240, dur: 0.03, vol: 0.10 / (i + 1), type: 'triangle', at: 0.22 + i * 0.07 }); } else { noise({ f: 2100, q: 1.2, dur: 0.018, vol: 0.4 }); blip({ f: 230, to: 110, dur: 0.06, vol: 0.45 }); } },
    glug() { for (let i = 0; i < 4; i++) blip({ f: 260 + i * 60 + r(-20, 20), to: 420 + i * 70, dur: 0.07, vol: 0.2, at: i * 0.085 }); },
    emboss() { noise({ f: 1500, q: 1.2, dur: 0.018, vol: 0.34 }); blip({ f: 310, to: 170, dur: 0.035, vol: 0.28 }); },
    wheel(v = 1) { if (!gate('wheel', 12)) return; noise({ f: r(2500, 3100), q: 2.6, dur: 0.009, vol: 0.26 * v }); },
    /** The whole day done: three small bells, never two at once. */
    chime() { [784, 988, 1318].forEach((f, i) => { blip({ f, dur: 0.7, vol: 0.16, at: i * 0.09 }); blip({ f: f * 2.76, dur: 0.3, vol: 0.04, at: i * 0.09 }); }); },
    ding(v = 1) { blip({ f: 1568, dur: 0.6, vol: 0.16 * v }); blip({ f: 1568 * 2.7, dur: 0.22, vol: 0.05 * v }); },
    /** One stroke on a bell: a few partials that do not fit each other, and a long tail. */
    bell(which = 0, v = 1, tail = 0.9) {
      const f = which ? 1244 : 1108; noise({ f: 4200, q: 1.2, dur: 0.008, vol: 0.24 * v });
      for (const [k, a, d] of [[1, 0.30, 1], [2.02, 0.13, 0.7], [2.98, 0.10, 0.42], [4.21, 0.05, 0.25], [5.43, 0.03, 0.16]]) blip({ f: f * k * r(0.998, 1.002), dur: tail * d, vol: a * v, attack: 0.002 });
    },
    /** The last stroke, left to ring out. */
    ringOut() { S.bell(0, 0.8, 2.6); blip({ f: 1108 * 0.5, dur: 2.2, vol: 0.10 }); }
  };
})();
