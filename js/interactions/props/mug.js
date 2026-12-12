// Chope (interaction 12, curiosité) : survol = la mousse frémit ; clic = elle déborde avec un
// « glouglou » ; au 3e clic, on la vide d'un trait (hoquet de la caméra), puis elle se remplit seule.
import { ease, hump } from '../kit.js';

export default function mugProp({ engine, kit, audio, hud }) {
  let hovering = false;
  let busy = false;
  let sips = 0;
  let foamScale = 1;
  engine.onTick((dt, time) => {
    const f = engine.node('mug', 'foam');
    if (!f) return;
    const q = hovering && !busy ? 1 + Math.sin(time * 31) * 0.025 + Math.sin(time * 17) * 0.02 : 1;
    f.scale.set(foamScale * q, foamScale * (2 - q), foamScale * q);
  });

  function foamTop() {
    const p = kit.top('mug');
    if (p) p.y -= 0.05;
    return p;
  }

  async function overflow() {
    busy = true;
    audio.play('glug');
    audio.play('bubbles', { n: 5 });
    const p = foamTop();
    engine.fx.emit('foam', p, 26, { spread: { x: 0.45, y: 0.05, z: 0.45 }, up: 0.8, speed: 0.7, life: 1.4 });
    engine.fx.emit('bubbles', p, 12, { spread: 0.3, up: 1.1, life: 1.2 });
    await kit.tween(0.6, (k) => { foamScale = 1 + hump(k) * 0.22; }, ease.linear);
    foamScale = 1;
    busy = false;
  }

  async function drink() {
    busy = true;
    const parts = kit.parts('mug');
    const c = parts && parts.content;
    audio.play('glug');
    await kit.tween(1.0, (k) => {
      if (c) {
        c.rotation.x = -hump(k) * 0.55;
        c.position.y = hump(k) * 0.7;
        c.position.z = hump(k) * 0.3;
      }
      foamScale = Math.max(0.04, 1 - ease.inOut(Math.min(1, k * 1.3)));
    }, ease.linear);
    const at = kit.top('mug');
    at.y += 0.4;
    hud.bubble('Hic !', at, { kind: 'gold', duration: 1.6 });
    audio.play('toc');
    engine.camera.shake(0.12, 1.0);
    await kit.wait(1.4);
    audio.play('bubbles', { n: 10 });
    const p = foamTop();
    engine.fx.emit('bubbles', p, 20, { spread: 0.35, up: 0.9, life: 1.4 });
    await kit.tween(1.3, (k) => { foamScale = 0.04 + 0.96 * ease.outBack(k); }, ease.linear);
    foamScale = 1;
    busy = false;
  }

  return {
    ids: ['mug'],
    curiosity: 'mug',
    hover(on) {
      hovering = on;
    },
    info() {
      return sips === 2 ? { hint: 'Clic : cul sec !' } : null;
    },
    click() {
      if (busy) return;
      sips++;
      if (sips >= 3) {
        sips = 0;
        drink();
      } else overflow();
    },
  };
}
