// Reflet qui glisse le long d'une lame au survol (dague, épée).
import * as THREE from 'three';

export function createGlint(engine, kit, { id, node, from = 0.35, to = 1.4, y = 0.16, color = '#ffffff', size = 0.55, period = 1.1 }) {
  let sprite = null;
  let parent = null;
  let on = false;
  let t = 0;
  engine.onTick((dt) => {
    const n = engine.node(id, node);
    if (!on && (!sprite || !sprite.visible)) return;
    if (!n) return;
    if (!sprite) {
      sprite = kit.glowSprite(color, size);
      sprite.material.opacity = 0;
    }
    if (parent !== n) {
      n.add(sprite);
      parent = n;
    }
    t += dt;
    const k = (t % period) / period;
    sprite.position.set(THREE.MathUtils.lerp(from, to, k), y, 0);
    const a = Math.sin(Math.PI * k);
    sprite.material.opacity = on ? a : Math.max(0, sprite.material.opacity - dt * 4);
    sprite.scale.set(size * (0.6 + a), size * 0.45 * (0.6 + a), 1);
    sprite.visible = sprite.material.opacity > 0.01;
  });
  return {
    set(v) {
      on = v;
      if (v) t = 0;
    },
  };
}
