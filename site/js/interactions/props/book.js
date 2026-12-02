// Grimoire (interaction 8, curiosité) : survol = le signet bouge ; clic = la couverture s'ouvre,
// des pages tournent, puis la fenêtre « livre » (6 chapitres).
import { ease } from '../kit.js';

export default function bookProp({ engine, kit, audio, overlays }) {
  let busy = false;
  let hovering = false;
  engine.onTick((dt, time) => {
    const r = engine.node('book', 'ribbon');
    if (r) r.rotation.x = hovering ? Math.sin(time * 7) * 0.12 : r.rotation.x * 0.9;
  });
  return {
    ids: ['book'],
    curiosity: 'book',
    hover(on) {
      hovering = on;
    },
    async click() {
      if (busy) return;
      busy = true;
      const cover = engine.node('book', 'cover_front');
      const page = engine.node('book', 'page_flip');
      const open = Math.PI - 0.08;
      audio.play('whoosh');
      if (cover) await kit.tween(0.55, (k) => { cover.rotation.z = open * k; }, ease.inOut);
      engine.fx.emit('sparks', kit.world('book').setY(0.9), 18, { color: ['#ffd86b', '#fff3c4'], speed: 0.8, up: 1, life: 0.9 });
      if (page) {
        for (let i = 0; i < 3; i++) {
          audio.play('page');
          await kit.tween(0.28, (k) => { page.rotation.z = (Math.PI - 0.12) * k; }, ease.inOut);
          page.rotation.z = 0;
        }
      }
      await overlays.openBook(0);
      if (page) page.rotation.z = 0;
      if (cover) await kit.tween(0.5, (k) => { cover.rotation.z = open * (1 - k); }, ease.inOut);
      audio.play('toc');
      busy = false;
    },
  };
}
