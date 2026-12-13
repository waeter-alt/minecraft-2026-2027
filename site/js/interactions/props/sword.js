// Épée courte (interaction 16, curiosité) : survol = reflet sur la lame ; clic = elle se soulève,
// pivote pointe vers le haut dans un éclat de lumière, puis se repose.
import * as THREE from 'three';
import { ease } from '../kit.js';
import { createGlint } from './blade.js';

export default function swordProp({ engine, kit, audio }) {
  let busy = false;
  const glint = createGlint(engine, kit, { id: 'sword', node: 'sword', from: 0.4, to: 2.0, y: 0.16, size: 0.7 });
  return {
    ids: ['sword'],
    curiosity: 'sword',
    hover(on) {
      glint.set(on && !busy);
    },
    async click() {
      if (busy) return;
      busy = true;
      glint.set(false);
      const s = engine.node('sword', 'sword') || (kit.parts('sword') || {}).content;
      if (!s) {
        busy = false;
        return;
      }
      audio.play('whoosh');
      await kit.tween(0.7, (k) => {
        s.position.y = k * 1.4;
        s.position.x = -k * 0.4;
        s.rotation.z = (Math.PI / 2) * k;
        s.rotation.x = Math.sin(k * Math.PI) * 0.3;
      }, ease.outBack);
      // Éclat : étincelles à la pointe, bloom du key light.
      const tip = s.localToWorld(new THREE.Vector3(2.0, 0.1, 0));
      engine.fx.emit('sparks', tip, 70, { color: ['#ffffff', '#fff3c4', '#ffd86b'], speed: 2.4, up: 1.2, life: 1.1 });
      const flash = kit.glowSprite('#fff3c4', 0.2);
      flash.position.copy(tip);
      engine.scene.add(flash);
      engine.lights.flare('key', 0.9, 0.6);
      audio.play('shing');
      await kit.tween(0.6, (k) => {
        flash.scale.setScalar(0.2 + Math.sin(Math.PI * k) * 3.2);
        flash.material.opacity = 1 - k * k;
        s.rotation.y = Math.sin(k * Math.PI * 2) * 0.15;
      }, ease.out, { force: true });
      engine.scene.remove(flash);
      flash.material.dispose();
      await kit.wait(0.4);
      await kit.tween(0.6, (k) => {
        s.position.y = 1.4 * (1 - k);
        s.position.x = -0.4 * (1 - k);
        s.rotation.z = (Math.PI / 2) * (1 - k);
        s.rotation.x = 0;
        s.rotation.y = 0;
      }, ease.inOut);
      s.position.set(0, 0, 0);
      s.rotation.set(0, 0, 0);
      audio.play('toc');
      busy = false;
    },
  };
}
