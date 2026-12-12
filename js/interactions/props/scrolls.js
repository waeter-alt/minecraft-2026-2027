// Parchemins roulés (interaction 20, curiosité) : un parchemin roule sur la table puis la fenêtre
// « avis » s'ouvre (proclamation, avis de recherche ou affiche de l'Arène, tour à tour).
import { ease } from '../kit.js';

const R = 0.19;
const DIST = 1.1;

export default function scrollsProp({ engine, kit, audio, overlays }) {
  let busy = false;
  let turn = Math.floor(Math.random() * 3);
  return {
    ids: ['scrolls'],
    curiosity: 'scrolls',
    async click() {
      if (busy) return;
      busy = true;
      const i = turn;
      turn = (turn + 1) % 3;
      const n = engine.node('scrolls', `scroll_${(i % 3) + 1}`) || (kit.parts('scrolls') || {}).content;
      let p0 = null;
      let r0 = 0;
      if (n) {
        p0 = n.position.clone();
        r0 = n.rotation.x;
        const y1 = n.name === 'scroll_3' ? p0.y - 0.33 : p0.y;
        audio.play('whoosh');
        await kit.tween(0.7, (k) => {
          n.position.z = p0.z + DIST * k;
          n.position.y = p0.y + (y1 - p0.y) * Math.min(1, k * 2.5);
          n.rotation.x = r0 + (DIST * k) / R;
        }, ease.out);
        audio.play('toc');
      }
      await overlays.openNotice(i);
      if (n) {
        const p1 = n.position.clone();
        await kit.tween(0.6, (k) => {
          n.position.lerpVectors(p1, p0, k);
          n.rotation.x = r0 + (DIST * (1 - k)) / R;
        }, ease.inOut);
        n.position.copy(p0);
        n.rotation.x = r0;
      }
      busy = false;
    },
  };
}
