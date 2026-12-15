// Secrets transverses (DESIGN §3.2, interaction 29) : taper « kodistan » au clavier = toutes les
// flammes deviennent dorées et la gemme du coffre passe à l'arc-en-ciel pendant 10 s.
// Les autres secrets vivent dans leur objet : bougies (runes), potions (feu follet), lucioles
// (couronne), chat (sur le coffre), 21/21 (registry.js).
import * as THREE from 'three';
import { SECRETS } from '../lore.js';
import { FLAME_COLORS } from '../engine/index.js';

const WORD = 'kodistan';

export function setupEasterEggs({ engine, audio, hud }) {
  let buffer = '';
  let rainbow = 0;
  const col = new THREE.Color();

  engine.onTick((dt, time) => {
    if (rainbow <= 0) return;
    rainbow -= dt;
    col.setHSL((time * 0.35) % 1, 0.85, 0.62);
    engine.chest.setGemColor(`#${col.getHexString()}`);
    if (rainbow <= 0) {
      window.__rainbow = false;
      engine.lights.setFlameColors(null);
      engine.chest.setGemColor(null);
    }
  });

  function trigger() {
    const first = rainbow <= 0;
    rainbow = 10;
    window.__rainbow = true;
    engine.lights.setFlameColors(FLAME_COLORS.gold);
    const s = engine.chest.sealWorld();
    engine.fx.emit('sparks', s.clone().setY(s.y + 0.6), 120, { color: ['#ff6b6b', '#ffd86b', '#5fcf7c', '#7f9fff', '#c77dff'], speed: 3, up: 2.6, life: 1.6 });
    for (let i = 0; i < 3; i++) engine.lights.flare(`candle${i}`, 1.2, 1.5);
    engine.bg.roar(1.2);
    audio.play('fanfare');
    hud.bubble('Kodistan !', s.clone().setY(s.y + 0.8), { kind: 'gold', duration: 2.6 });
    if (first) hud.toast({ title: SECRETS.kodistan.name, text: SECRETS.kodistan.text, kind: 'secret' });
  }

  window.addEventListener('keydown', (e) => {
    if (e.ctrlKey || e.metaKey || e.altKey) return;
    const t = e.target;
    if (t && (t.tagName === 'INPUT' || t.tagName === 'TEXTAREA' || t.isContentEditable)) return;
    if (!/^[a-z]$/i.test(e.key)) return;
    buffer = (buffer + e.key.toLowerCase()).slice(-WORD.length);
    if (buffer === WORD) {
      buffer = '';
      trigger();
    }
  });

  return { trigger, get rainbow() { return rainbow; } };
}
