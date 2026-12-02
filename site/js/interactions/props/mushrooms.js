// Champignons des Profondeurs (interaction 21, curiosité) : survol = lueur qui respire ; clic =
// les chapeaux s'illuminent fort, nuage de spores lumineuses, les lucioles proches se rassemblent.
import { ease } from '../kit.js';

export default function mushroomsProp({ engine, kit, audio }) {
  let hovering = false;
  let burst = 0;
  let busy = false;
  engine.onTick((dt, time) => {
    const breath = hovering ? 0.35 + 0.25 * Math.sin(time * 3) : 0;
    const k = Math.max(breath, burst);
    for (let i = 0; i < 3; i++) {
      const m = engine.node('mushrooms', `mushroom_${i}`);
      if (m) {
        kit.glow(m, k < 0.002 ? 0 : k * (i === 1 ? 0.9 : 1), i === 1 ? '#b46cf2' : '#4fe3d0');
        m.scale.setScalar(1 + burst * 0.08 * Math.sin(time * 9 + i));
      }
    }
  });
  return {
    ids: ['mushrooms'],
    curiosity: 'mushrooms',
    hover(on) {
      hovering = on;
      if (on) engine.lights.flare('mushrooms', 0.6, 1.2);
    },
    async click() {
      if (busy) return;
      busy = true;
      const glow = kit.world('mushrooms', 'glow') || kit.world('mushrooms');
      engine.lights.flare('mushrooms', 2.4, 3);
      engine.fx.emit('spores', glow, 70, { spread: 0.4, up: 0.9, speed: 0.9, life: 3.2 });
      engine.fx.emit('sparks', glow, 20, { color: ['#a8fff2', '#d9b3ff'], speed: 1.2, up: 1.2, life: 1 });
      engine.fx.fireflies.gather(glow.clone().setY(glow.y + 1.2), 5);
      audio.play('magic');
      await kit.tween(3, (k) => { burst = 2.2 * (1 - k); }, ease.out, { force: true });
      burst = 0;
      busy = false;
    },
  };
}
