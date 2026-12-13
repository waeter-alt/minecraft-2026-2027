// Sablier (interaction 14, curiosité) : survol = le sable scintille ; clic = il se retourne
// (180° avec rebond) et le sable s'écoule pour de bon (30 s).
import { ease } from '../kit.js';

const FLOW = 30;

export default function hourglassProp({ engine, kit, audio }) {
  let busy = false;
  let hovering = false;
  let flow = -1; // -1 : au repos ; sinon secondes écoulées
  let sparkleAcc = 0;

  engine.onTick((dt) => {
    const top = engine.node('hourglass', 'sand_top');
    const bottom = engine.node('hourglass', 'sand_bottom');
    const stream = engine.node('hourglass', 'sand_stream');
    if (flow >= 0) {
      flow += dt;
      const k = Math.min(1, flow / FLOW);
      if (top) top.scale.set(1 - k * 0.15, Math.max(0.02, 1 - k), 1 - k * 0.15);
      if (bottom) bottom.scale.set(0.85 + k * 0.15, Math.max(0.02, k), 0.85 + k * 0.15);
      if (stream) stream.scale.set(1, k < 1 ? 1 : 0.001, 1);
      if (k >= 1) flow = -1;
    } else if (stream && stream.scale.y !== 0.001 && !busy && top && top.scale.y < 0.05) {
      stream.scale.set(1, 0.001, 1);
    }
    if (hovering) {
      sparkleAcc += dt;
      if (sparkleAcc > 0.12) {
        sparkleAcc = 0;
        const p = kit.world('hourglass', 'glass');
        if (p) engine.fx.emit('sparks', p, 2, { color: ['#ffe9a0', '#ffffff'], spread: { x: 0.25, y: 0.5, z: 0.25 }, speed: 0.15, up: 0.2, life: 0.6, size: 0.05 });
      }
    }
  });

  return {
    ids: ['hourglass'],
    curiosity: 'hourglass',
    hover(on) {
      hovering = on;
    },
    async click() {
      if (busy) return;
      busy = true;
      const parts = kit.parts('hourglass');
      const c = parts && parts.content;
      audio.play('whoosh');
      if (c) {
        await kit.tween(1.0, (k) => {
          c.position.y = Math.sin(Math.PI * k) * 0.6;
          c.rotation.z = Math.PI * ease.outBack(Math.min(1, k * 1.15));
        }, ease.linear);
        c.position.y = 0;
        // Le sablier est symétrique : on remet la rotation à zéro en échangeant les deux sables.
        c.rotation.z = 0;
      }
      audio.play('toc');
      engine.fx.emit('smoke', kit.world('hourglass').setY(0.1), 6, { color: ['#c9a46a'], spread: 0.4, up: 0.2, life: 1, size: 0.4 });
      flow = 0;
      busy = false;
    },
    get flowing() {
      return flow;
    },
  };
}
