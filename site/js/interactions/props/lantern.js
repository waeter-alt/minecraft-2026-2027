// Lanterne (interaction 7, curiosité) : survol = le verre s'éclaire ; clic = le volet s'ouvre,
// une volée de lucioles s'échappe, fait le tour de la table puis revient.
import { ease } from '../kit.js';

export default function lanternProp({ engine, kit, audio }) {
  let busy = false;
  return {
    ids: ['lantern'],
    curiosity: 'lantern',
    hover(on) {
      if (on) engine.lights.flare('lantern', 0.6, 0.9);
      kit.glow(engine.node('lantern', 'lantern_body'), on ? 0.18 : 0, '#ffb35c');
    },
    async click() {
      if (busy) return;
      busy = true;
      const door = engine.node('lantern', 'door');
      const flame = kit.world('lantern', 'flame') || kit.world('lantern');
      audio.play('click');
      if (door) await kit.tween(0.45, (k) => { door.rotation.y = -1.9 * k; }, ease.outBack);
      engine.lights.flare('lantern', 1.6, 2.5);
      engine.fx.fireflies.release(flame.clone(), 7);
      engine.fx.emit('sparks', flame.clone(), 24, { color: ['#a8fff2', '#ffd86b'], speed: 1.2, up: 1.4, life: 1.2 });
      audio.play('magic');
      await kit.wait(engine.reducedMotion ? 0.5 : 6.5);
      if (door) await kit.tween(0.5, (k) => { door.rotation.y = -1.9 * (1 - k); }, ease.inOut);
      audio.play('click');
      busy = false;
    },
  };
}
