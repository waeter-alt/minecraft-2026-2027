// Lucioles (interaction 22) : clic sur une luciole = attrapée (flash) ; à 5, elles forment
// brièvement une couronne au-dessus du coffre.
import { SECRETS } from '../../lore.js';

export default function firefliesProp({ engine, audio, hud }) {
  let caught = 0;
  return {
    ids: ['firefly'],
    curiosity: null,
    click(hit) {
      if (hit.index === undefined) return;
      if (!engine.fx.fireflies.catch(hit.index, 10)) return;
      caught++;
      audio.play('coin', { pitch: 1.6 });
      hud.bubble(`${caught}`, hit.point.clone(), { kind: 'firefly', duration: 1.2, rise: 30 });
      if (caught === 5) {
        const s = engine.chest.sealWorld ? engine.chest.sealWorld().clone() : null;
        if (s) {
          s.y += 1.6;
          engine.fx.fireflies.crown(s, 6);
          // Les lucioles seules sont de petits points : un anneau d'étincelles rend la couronne lisible.
          engine.fx.emit('sparks', s.clone(), 70, { color: ['#a8fff2', '#ffd86b', '#4fe3d0'], speed: 1.4, up: 1.2, life: 1.8, spread: 1.1 });
        }
        hud.toast({ title: SECRETS.fireflies.name, text: SECRETS.fireflies.text, kind: 'feat' });
        audio.play('magic');
      }
    },
  };
}
