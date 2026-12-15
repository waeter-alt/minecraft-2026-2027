// Lettre scellée (interaction 18, curiosité) : survol = le sceau luit ; clic = le sceau de cire se
// brise (éclats), la lettre se déplie, puis la fenêtre « lettre » (invitation au voyageur).
import { ease, hump } from '../kit.js';

export default function letterProp({ engine, kit, audio, overlays }) {
  let broken = false;
  let busy = false;
  let hovering = false;
  engine.onTick((dt, time) => {
    const seal = engine.node('letter', 'wax_seal');
    if (seal && !broken) kit.glow(seal, hovering ? 0.35 + 0.25 * Math.sin(time * 6) : 0, '#ff6b4a');
  });
  return {
    ids: ['letter'],
    curiosity: 'letter',
    info() {
      return { hint: broken ? 'Clic : la relire' : 'Clic : briser le sceau' };
    },
    hover(on) {
      hovering = on;
    },
    async click() {
      if (busy) return;
      busy = true;
      const seal = engine.node('letter', 'wax_seal');
      const body = engine.node('letter', 'letter_body');
      if (!broken) {
        broken = true;
        hovering = false;
        if (seal) kit.glow(seal, 0);
        const p = kit.world('letter', 'wax_seal') || kit.world('letter');
        p.y += 0.1;
        audio.play('shatter');
        engine.fx.emit('shards', p, 34, { color: ['#a3271f', '#7a1c15', '#c9473c'], speed: 1.6, up: 2.2, size: 0.07 });
        engine.fx.emit('sparks', p, 14, { color: ['#ffd86b', '#ff6b4a'], speed: 1, up: 1.2, life: 0.7 });
        if (seal) await kit.tween(0.25, (k) => seal.scale.setScalar(Math.max(0.001, 1 - k)), ease.in);
        if (seal) seal.visible = false;
      }
      if (body) {
        audio.play('page');
        await kit.tween(0.6, (k) => {
          body.position.y = hump(k) * 0.5;
          body.rotation.x = -hump(k) * 0.5;
          body.scale.set(1 + hump(k) * 0.15, 1, 1 + hump(k) * 0.3);
        }, ease.linear);
        body.position.y = 0;
        body.rotation.x = 0;
        body.scale.set(1, 1, 1);
      }
      busy = false;
      await overlays.openLetter();
    },
    get broken() {
      return broken;
    },
  };
}
