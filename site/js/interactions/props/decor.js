// Décor de fond : cheminée (interaction 23, curiosité) et fenêtre (interaction 24).
export function hearthProp({ engine, audio, hud }) {
  let last = 0;
  return {
    ids: ['hearth'],
    curiosity: 'hearth',
    click() {
      const now = performance.now();
      engine.bg.roar(now - last < 1500 ? 1.6 : 1);
      last = now;
      audio.play('crackle', { n: 14 });
      const p = engine.bg.hotspot('hearth');
      if (p) hud.bubble('Le feu gronde !', p.clone(), { kind: 'fire', duration: 1.8 });
    },
  };
}

export function windowProp({ engine, audio, hud }) {
  return {
    ids: ['window'],
    curiosity: null,
    click() {
      engine.bg.shootingStar();
      audio.play('star');
      const p = engine.bg.hotspot('window');
      if (p) hud.bubble('Fais un vœu…', p.clone(), { kind: 'moon', duration: 2.6 });
    },
  };
}
