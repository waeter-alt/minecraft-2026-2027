// Niveaux de qualité (DESIGN §4.7), détection au démarrage, déclassement automatique.

export function presetFor(level) {
  const dpr = window.devicePixelRatio || 1;
  if (level === 'low') {
    return {
      level: 'low',
      pixelRatio: Math.min(dpr, 1.25),
      keyShadow: 1024,
      pointShadow: false,
      msaa: 0,
      bloomScale: 0.5,
      bloomStrength: 0.4,
      grain: false,
      particles: 0.4,
    };
  }
  return {
    level: 'high',
    pixelRatio: Math.min(dpr, 2),
    keyShadow: 2048,
    pointShadow: true,
    msaa: 4,
    bloomScale: 1,
    bloomStrength: 0.55,
    grain: true,
    particles: 1,
  };
}

export function detectQuality(forced) {
  if (forced === 'low' || forced === 'high') return forced;
  const coarse = window.matchMedia('(pointer: coarse)').matches;
  if (coarse && window.innerWidth < 900) return 'low';
  return 'high';
}

// Mesure les fps sur 3 s (après 1 s de chauffe : compilation des shaders, chargements).
// Si la moyenne passe sous 40, appelle onSlow une seule fois.
export function createFpsMonitor(onSlow, { warmup = 1.0, window: span = 3.0, threshold = 40 } = {}) {
  let elapsed = 0;
  let frames = 0;
  let measured = 0;
  let done = false;
  const recent = [];
  return {
    tick(dt) {
      recent.push(dt);
      if (recent.length > 60) recent.shift();
      if (done) return;
      elapsed += dt;
      if (elapsed < warmup) return;
      frames++;
      measured += dt;
      if (measured >= span) {
        done = true;
        const fps = frames / measured;
        if (fps < threshold) onSlow(fps);
      }
    },
    get fps() {
      if (!recent.length) return 0;
      const s = recent.reduce((a, b) => a + b, 0);
      return recent.length / s;
    },
    reset() {
      elapsed = 0; frames = 0; measured = 0; done = false;
    },
  };
}
