// Ambiance sonore procédurale (DESIGN §1.8) : WebAudio, aucun fichier audio.
// Coupée par défaut ; l'état est mémorisé. Tout passe par un GainNode maître (-18 dB).
const KEY = 'interregne.son';
const MASTER = Math.pow(10, -18 / 20);

function readPref() {
  try {
    return localStorage.getItem(KEY) === '1';
  } catch {
    return false;
  }
}
function writePref(on) {
  try {
    localStorage.setItem(KEY, on ? '1' : '0');
  } catch {
    // Navigation privée : l'état n'est simplement pas mémorisé.
  }
}

export function createAudio() {
  const AC = window.AudioContext || window.webkitAudioContext;
  let ctx = null;
  let master = null;
  let send = null;
  let noise = null;
  let enabled = readPref();
  let ambience = null;
  let crackleTimer = 0;
  const listeners = new Set();

  function ensure() {
    if (ctx || !AC) return !!ctx;
    try {
      ctx = new AC();
    } catch {
      return false;
    }
    master = ctx.createGain();
    master.gain.value = 0;
    master.connect(ctx.destination);
    // Réverbération simple : delay + feedback filtré.
    send = ctx.createGain();
    send.gain.value = 0.35;
    const delay = ctx.createDelay(1);
    delay.delayTime.value = 0.19;
    const fb = ctx.createGain();
    fb.gain.value = 0.42;
    const damp = ctx.createBiquadFilter();
    damp.type = 'lowpass';
    damp.frequency.value = 2600;
    send.connect(delay);
    delay.connect(damp);
    damp.connect(fb);
    fb.connect(delay);
    damp.connect(master);
    const len = ctx.sampleRate * 2;
    noise = ctx.createBuffer(1, len, ctx.sampleRate);
    const d = noise.getChannelData(0);
    for (let i = 0; i < len; i++) d[i] = Math.random() * 2 - 1;
    return true;
  }

  const now = () => ctx.currentTime;

  function env(g, t, a, peak, dec) {
    g.gain.setValueAtTime(0.0001, t);
    g.gain.linearRampToValueAtTime(peak, t + a);
    g.gain.exponentialRampToValueAtTime(0.0001, t + a + dec);
  }

  function noiseBurst({ t = now(), dur = 0.05, type = 'bandpass', freq = 900, q = 1, peak = 0.5, attack = 0.003, to = master, freqEnd = null, rev = 0 }) {
    const src = ctx.createBufferSource();
    src.buffer = noise;
    src.playbackRate.value = 0.8 + Math.random() * 0.4;
    const f = ctx.createBiquadFilter();
    f.type = type;
    f.frequency.setValueAtTime(freq, t);
    if (freqEnd) f.frequency.exponentialRampToValueAtTime(freqEnd, t + dur);
    f.Q.value = q;
    const g = ctx.createGain();
    env(g, t, attack, peak, dur);
    src.connect(f);
    f.connect(g);
    g.connect(to);
    if (rev) {
      const s = ctx.createGain();
      s.gain.value = rev;
      g.connect(s);
      s.connect(send);
    }
    src.start(t, Math.random() * 1.5);
    src.stop(t + attack + dur + 0.05);
  }

  function tone({ t = now(), freq = 440, freqEnd = null, dur = 0.3, type = 'sine', peak = 0.3, attack = 0.005, rev = 0 }) {
    const o = ctx.createOscillator();
    o.type = type;
    o.frequency.setValueAtTime(freq, t);
    if (freqEnd) o.frequency.exponentialRampToValueAtTime(freqEnd, t + dur);
    const g = ctx.createGain();
    env(g, t, attack, peak, dur);
    o.connect(g);
    g.connect(master);
    if (rev) {
      const s = ctx.createGain();
      s.gain.value = rev;
      g.connect(s);
      s.connect(send);
    }
    o.start(t);
    o.stop(t + attack + dur + 0.05);
  }

  const recipes = {
    coin({ t = now(), pitch = 1 } = {}) {
      [2100, 3400, 5600].forEach((f, i) => tone({ t: t + i * 0.004, freq: f * pitch * (0.98 + Math.random() * 0.04), dur: 0.25 - i * 0.05, peak: 0.12 / (i + 1), rev: 0.3 }));
    },
    coins({ n = 6 } = {}) {
      for (let i = 0; i < n; i++) recipes.coin({ t: now() + i * (0.05 + Math.random() * 0.08), pitch: 0.9 + Math.random() * 0.25 });
    },
    dice({ t = now(), k = 1 } = {}) {
      noiseBurst({ t, dur: 0.045, freq: 900, q: 2.5, peak: 0.55 * k });
      noiseBurst({ t: t + 0.012, dur: 0.03, freq: 2200, q: 3, peak: 0.25 * k });
    },
    click({ t = now() } = {}) {
      noiseBurst({ t, dur: 0.012, type: 'highpass', freq: 2800, peak: 0.35 });
    },
    chtonk({ t = now() } = {}) {
      tone({ t, freq: 90, freqEnd: 48, dur: 0.45, peak: 0.6 });
      noiseBurst({ t, dur: 0.08, type: 'lowpass', freq: 500, peak: 0.4 });
    },
    chime({ t = now(), base = 523.25, notes = [0, 4, 7, 12], step = 0.085, peak = 0.16 } = {}) {
      notes.forEach((n, i) => tone({ t: t + i * step, freq: base * Math.pow(2, n / 12), dur: 1.1, peak, rev: 0.8 }));
    },
    fanfare() {
      const t = now();
      recipes.chime({ t, base: 392, notes: [0, 4, 7, 12, 16, 19, 24], step: 0.11, peak: 0.14 });
      recipes.chime({ t: t + 0.9, base: 523.25, notes: [0, 7, 12, 16], step: 0.05, peak: 0.12 });
    },
    blow({ t = now() } = {}) {
      noiseBurst({ t, dur: 0.4, type: 'lowpass', freq: 1400, freqEnd: 200, peak: 0.45, attack: 0.03 });
    },
    bubbles({ n = 6 } = {}) {
      for (let i = 0; i < n; i++) {
        const f = 300 + Math.random() * 500;
        tone({ t: now() + Math.random() * 0.5, freq: f, freqEnd: f * 2.2, dur: 0.07, peak: 0.12 });
      }
    },
    glug() {
      for (let i = 0; i < 4; i++) tone({ t: now() + i * 0.13, freq: 260 - i * 30, freqEnd: 150 - i * 15, dur: 0.11, peak: 0.25, type: 'triangle' });
    },
    toc({ t = now() } = {}) {
      tone({ t, freq: 190, freqEnd: 120, dur: 0.09, peak: 0.45, type: 'triangle' });
      noiseBurst({ t, dur: 0.02, freq: 1200, q: 2, peak: 0.3 });
    },
    crackle({ n = 10 } = {}) {
      for (let i = 0; i < n; i++) noiseBurst({ t: now() + Math.random() * 1.2, dur: 0.008 + Math.random() * 0.01, type: 'highpass', freq: 2000, peak: 0.25 + Math.random() * 0.3 });
      noiseBurst({ dur: 1.2, type: 'lowpass', freq: 500, peak: 0.25, attack: 0.15 });
    },
    whoosh({ t = now() } = {}) {
      noiseBurst({ t, dur: 0.35, freq: 500, freqEnd: 2400, q: 1.5, peak: 0.35, attack: 0.08 });
    },
    shing() {
      noiseBurst({ dur: 0.5, type: 'highpass', freq: 4000, peak: 0.18, attack: 0.01 });
      tone({ freq: 2500, freqEnd: 4100, dur: 0.6, peak: 0.09, rev: 0.6 });
      tone({ freq: 3700, dur: 0.8, peak: 0.05, rev: 0.6 });
    },
    thunk() {
      tone({ freq: 140, freqEnd: 70, dur: 0.18, peak: 0.6, type: 'triangle' });
      noiseBurst({ dur: 0.06, freq: 700, q: 1, peak: 0.5 });
    },
    page() {
      noiseBurst({ dur: 0.22, freq: 2600, freqEnd: 1200, q: 0.8, peak: 0.22, attack: 0.04 });
    },
    shatter() {
      for (let i = 0; i < 6; i++) noiseBurst({ t: now() + i * 0.025, dur: 0.03, type: 'highpass', freq: 2500 + Math.random() * 2000, peak: 0.3 });
    },
    purr() {
      if (!ctx) return;
      const t = now();
      const src = ctx.createBufferSource();
      src.buffer = noise;
      const f = ctx.createBiquadFilter();
      f.type = 'lowpass';
      f.frequency.value = 260;
      const g = ctx.createGain();
      g.gain.value = 0;
      const lfo = ctx.createOscillator();
      lfo.frequency.value = 24;
      const lg = ctx.createGain();
      lg.gain.value = 0.35;
      lfo.connect(lg);
      lg.connect(g.gain);
      const out = ctx.createGain();
      env(out, t, 0.2, 1, 1.6);
      src.connect(f);
      f.connect(g);
      g.connect(out);
      out.connect(master);
      src.start(t);
      lfo.start(t);
      src.stop(t + 2);
      lfo.stop(t + 2);
    },
    knock() {
      recipes.toc();
      recipes.toc({ t: now() + 0.14 });
    },
    star() {
      recipes.chime({ base: 1046.5, notes: [0, 7, 12, 19], step: 0.06, peak: 0.08 });
    },
    magic() {
      recipes.chime({ base: 659.25, notes: [0, 3, 7, 10, 14], step: 0.06, peak: 0.1 });
    },
    discover() {
      recipes.chime({ base: 783.99, notes: [0, 4, 7, 12], step: 0.07, peak: 0.12 });
    },
  };

  function startAmbience() {
    if (!ctx || ambience) return;
    const src = ctx.createBufferSource();
    src.buffer = noise;
    src.loop = true;
    const f = ctx.createBiquadFilter();
    f.type = 'lowpass';
    f.frequency.value = 600;
    const g = ctx.createGain();
    g.gain.value = 0.22;
    src.connect(f);
    f.connect(g);
    g.connect(master);
    src.start();
    ambience = { src, g };
    const tick = () => {
      if (!enabled) return;
      noiseBurst({ dur: 0.006 + Math.random() * 0.012, type: 'highpass', freq: 2000, peak: 0.08 + Math.random() * 0.18 });
      crackleTimer = setTimeout(tick, 330 + Math.random() * 1700);
    };
    tick();
  }
  function stopAmbience() {
    clearTimeout(crackleTimer);
    if (!ambience) return;
    try {
      ambience.src.stop();
    } catch {
      // déjà arrêtée
    }
    ambience = null;
  }

  function apply() {
    if (!ctx) return;
    const t = now();
    master.gain.cancelScheduledValues(t);
    master.gain.setTargetAtTime(enabled ? MASTER : 0, t, 0.08);
    if (enabled) {
      if (ctx.state === 'suspended') ctx.resume().catch(() => {});
      startAmbience();
    } else {
      stopAmbience();
    }
  }

  // Le contexte ne peut démarrer que dans un geste : si le son était mémorisé « actif »,
  // on l'allume au premier clic ou à la première touche.
  if (enabled) {
    const wake = () => {
      window.removeEventListener('pointerdown', wake, true);
      window.removeEventListener('keydown', wake, true);
      if (enabled && ensure()) apply();
    };
    window.addEventListener('pointerdown', wake, true);
    window.addEventListener('keydown', wake, true);
  }

  return {
    available: !!AC,
    get enabled() {
      return enabled;
    },
    setEnabled(on) {
      enabled = !!on;
      writePref(enabled);
      if (enabled) ensure();
      apply();
      for (const cb of listeners) cb(enabled);
    },
    toggle() {
      this.setEnabled(!enabled);
      return enabled;
    },
    onChange(cb) {
      listeners.add(cb);
      return () => listeners.delete(cb);
    },
    play(name, opts) {
      if (!enabled || !ctx || ctx.state !== 'running') return;
      const r = recipes[name];
      if (!r) return;
      try {
        r(opts);
      } catch {
        // Un son raté ne doit jamais casser une interaction.
      }
    },
  };
}
