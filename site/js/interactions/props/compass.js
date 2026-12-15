// Boussole (interaction 11, curiosité) : l'aiguille suit le curseur en permanence ; au clic, elle
// s'affole puis pointe vers la curiosité pas encore découverte la plus proche.
import * as THREE from 'three';
import { CURIOSITY_IDS, CURIOSITIES } from '../../lore.js';

const wrap = (a) => Math.atan2(Math.sin(a), Math.cos(a));

export default function compassProp({ engine, kit, audio, hud, reg }) {
  let angle = 0;
  let vel = 0;
  let mode = 'follow'; // follow | spin | lock
  let lockAngle = 0;
  let lockUntil = 0;
  let lockTarget = null;
  let beaconAcc = 0;
  const pw = new THREE.Vector3();
  const cw = new THREE.Vector3();

  // Angle (repère local de la boussole) pour que la pointe rouge (-z) vise un point monde.
  function angleTo(p) {
    const root = engine.get('compass');
    if (!root) return angle;
    kit.world('compass', 'needle', cw);
    const dx = p.x - cw.x;
    const dz = p.z - cw.z;
    return Math.atan2(-dx, -dz) - root.rotation.y;
  }

  engine.onTick((dt, time) => {
    const needle = engine.node('compass', 'needle');
    if (!needle) return;
    let target = angle;
    if (mode === 'spin') {
      vel = 22;
      angle += vel * dt;
      needle.rotation.y = angle;
      return;
    }
    if (mode === 'lock') {
      target = lockAngle;
      if (lockTarget && !engine.reducedMotion) {
        beaconAcc += dt;
        if (beaconAcc > 0.45) {
          beaconAcc = 0;
          const tp = kit.top(lockTarget);
          if (tp) engine.fx.emit('sparks', tp.setY(tp.y + 0.25), 6, { color: ['#ffd86b', '#a8fff2'], speed: 0.5, up: 0.8, life: 0.8 });
        }
      }
      if (kit.time > lockUntil) {
        mode = 'follow';
        lockTarget = null;
      }
    } else if (reg.pointer.inside && reg.pointer.type === 'mouse' && kit.pointerOnPlane(reg.pointer.x, reg.pointer.y, 0, pw)) {
      target = angleTo(pw);
    } else {
      target = angle + Math.sin(time * 0.7) * 0.02;
    }
    // Ressort amorti : l'aiguille oscille un peu avant de se poser.
    const d = wrap(target - angle);
    vel += d * 60 * dt;
    vel *= Math.exp(-6 * dt);
    angle += vel * dt;
    if (engine.reducedMotion) angle = target;
    needle.rotation.y = angle;
  });

  return {
    ids: ['compass'],
    curiosity: 'compass',
    async click() {
      if (mode === 'spin') return;
      mode = 'spin';
      audio.play('magic');
      await kit.wait(engine.reducedMotion ? 0 : 1.2);
      const here = kit.world('compass');
      let best = null;
      let bd = Infinity;
      for (const id of CURIOSITY_IDS) {
        if (reg.found.has(id) || id === 'compass') continue;
        const p = kit.world(id);
        if (!p) continue;
        const d = Math.hypot(p.x - here.x, p.z - here.z);
        if (d < bd) {
          bd = d;
          best = { id, p };
        }
      }
      const target = best || { id: 'chest', p: kit.world('chest') };
      lockAngle = angleTo(target.p);
      lockTarget = target.id === 'hearth' ? null : target.id;
      mode = 'lock';
      vel = 0;
      angle = lockAngle + wrap(angle - lockAngle) * 0.3;
      lockUntil = kit.time + 4.5;
      beaconAcc = 1;
      const c = CURIOSITIES.find((x) => x.id === target.id);
      const label = c ? c.name.charAt(0).toLowerCase() + c.name.slice(1) : 'quelque chose';
      const at = kit.world('compass');
      at.y += 0.6;
      hud.bubble(best ? `Par là : ${label}…` : 'Tout est découvert. Reste le coffre.', at, { kind: 'gold', duration: 3 });
      audio.play('click');
    },
    get angle() {
      return angle;
    },
    get mode() {
      return mode;
    },
  };
}
