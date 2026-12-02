// Bourse (interaction 5, curiosité) : survol = elle se gonfle ; clic = le cordon se relâche,
// une gerbe de Couronnes jaillit, roule sur la table, puis tout revient dans la bourse.
import * as THREE from 'three';
import { ease, hump } from '../kit.js';
import { bevelCylinderGeometry, FALLBACK } from '../../engine/materials.js';

const N = 12;

export default function purseProp({ engine, kit, audio }) {
  let spray = null;
  let busy = false;
  let hoverK = 0;
  let hovering = false;
  const m4 = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const one = new THREE.Vector3(1, 1, 1);
  const zero = new THREE.Vector3(0.001, 0.001, 0.001);

  function ensureSpray() {
    if (spray) return spray;
    let src = null;
    const c = engine.get('coins');
    if (c) c.traverse((o) => { if (!src && o.isInstancedMesh) src = o; });
    const geo = src ? src.geometry : bevelCylinderGeometry(0.21, 0.09, { bevel: 0.03, seg: 24 });
    const mat = src ? src.material : FALLBACK.gold();
    spray = new THREE.InstancedMesh(geo, mat, N);
    spray.name = 'purse_spray';
    spray.castShadow = true;
    spray.frustumCulled = false;
    for (let i = 0; i < N; i++) {
      m4.compose(new THREE.Vector3(), q.identity(), zero);
      spray.setMatrixAt(i, m4);
    }
    engine.scene.add(spray);
    return spray;
  }

  // Le gonflement au survol vit dans la boucle : il s'ajoute à l'échelle de repos.
  engine.onTick((dt, time) => {
    hoverK += ((hovering ? 1 : 0) - hoverK) * Math.min(1, dt * 6);
    const body = engine.node('purse', 'purse_body');
    if (!body || busy) return;
    const s = 1 + hoverK * (0.05 + 0.03 * Math.sin(time * 5));
    body.scale.set(s, 1 + hoverK * 0.08, s);
  });

  async function burst() {
    busy = true;
    const sp = ensureSpray();
    const body = engine.node('purse', 'purse_body');
    const tie = engine.node('purse', 'purse_tie');
    const origin = kit.world('purse', 'purse_tie') || kit.world('purse');
    origin.y = Math.max(origin.y, 0.7);
    const center = kit.world('purse');
    const coins = [];
    for (let i = 0; i < N; i++) {
      const a = -0.6 + Math.random() * 3.6; // vers l'avant et les côtés, jamais dans le coffre
      const r = 0.7 + Math.random() * 1.1;
      coins.push({
        to: new THREE.Vector3(center.x - 0.2 + Math.cos(a + 1.2) * r, 0.045, center.z + 0.2 + Math.sin(a + 1.2) * r * 0.8),
        h: 1.2 + Math.random() * 1.2,
        spin: (Math.random() < 0.5 ? -1 : 1) * Math.PI * (3 + Math.random() * 4),
        yaw: Math.random() * Math.PI * 2,
        roll: 0.15 + Math.random() * 0.35,
        delay: i * 0.035,
      });
    }
    audio.play('coins', { n: 8 });
    engine.fx.emit('sparks', origin, 30, { color: ['#ffd86b', '#fff3c4'], speed: 1.6, up: 2.2, life: 0.9 });
    const tieP = tie ? tie.position.clone() : null;
    const tieR = tie ? tie.rotation.z : 0;
    const p = new THREE.Vector3();
    await kit.tween(1.25, (k) => {
      if (body) body.scale.set(1 + hump(Math.min(1, k * 3)) * 0.18, 1 - hump(Math.min(1, k * 3)) * 0.12, 1 + hump(Math.min(1, k * 3)) * 0.18);
      if (tie) {
        tie.position.y = tieP.y + hump(Math.min(1, k * 2)) * 0.25;
        tie.rotation.z = tieR + hump(Math.min(1, k * 2)) * 0.6;
      }
      coins.forEach((c, i) => {
        const kk = Math.max(0, Math.min(1, (k - c.delay) / 0.75));
        const fly = Math.min(1, kk / 0.7);
        const rollK = Math.max(0, (kk - 0.7) / 0.3);
        p.lerpVectors(origin, c.to, ease.out(fly));
        p.y = origin.y + (c.to.y - origin.y) * fly + hump(fly) * c.h;
        if (rollK > 0) {
          p.copy(c.to);
          p.x += Math.cos(c.yaw) * c.roll * ease.out(rollK);
          p.z += Math.sin(c.yaw) * c.roll * ease.out(rollK);
        }
        q.setFromEuler(new THREE.Euler(c.spin * (1 - ease.out(fly)), c.yaw + rollK * 2, 0));
        m4.compose(p, q, kk > 0 ? one : zero);
        sp.setMatrixAt(i, m4);
      });
      sp.instanceMatrix.needsUpdate = true;
    }, ease.linear, { force: true });
    audio.play('coins', { n: 5 });
    await kit.wait(1.1);
    // Retour dans la bourse.
    const from = coins.map((c, i) => {
      sp.getMatrixAt(i, m4);
      const v = new THREE.Vector3();
      m4.decompose(v, q, new THREE.Vector3());
      return v;
    });
    await kit.tween(0.8, (k) => {
      coins.forEach((c, i) => {
        const kk = Math.max(0, Math.min(1, (k - i * 0.03) / 0.7));
        p.lerpVectors(from[i], origin, ease.inOut(kk));
        p.y += hump(kk) * 0.9;
        q.setFromEuler(new THREE.Euler(kk * 6, c.yaw, 0));
        m4.compose(p, q, kk >= 1 ? zero : one);
        sp.setMatrixAt(i, m4);
      });
      sp.instanceMatrix.needsUpdate = true;
    }, ease.linear, { force: true });
    if (tie) {
      tie.position.copy(tieP);
      tie.rotation.z = tieR;
    }
    if (body) body.scale.set(1, 1, 1);
    audio.play('coin', { pitch: 0.8 });
    busy = false;
  }

  return {
    ids: ['purse'],
    curiosity: 'purse',
    hover(on) {
      hovering = on;
    },
    click() {
      if (busy) return;
      if (engine.reducedMotion) {
        audio.play('coins', { n: 6 });
        const o = kit.world('purse');
        engine.fx.emit('sparks', o, 30, { color: ['#ffd86b', '#fff3c4'], speed: 1.2, up: 1.6 });
        return;
      }
      burst();
    },
  };
}
