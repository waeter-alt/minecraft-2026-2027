// Dés en os (interaction 2, curiosité) et gobelet (interaction 3).
// Faces du manifeste, orientation identité : 1 +y, 6 -y, 2 +z, 5 -z, 3 +x, 4 -x.
import * as THREE from 'three';
import { clamp01, ease, hump } from '../kit.js';
import { SECRETS } from '../../lore.js';

const FACE_EULER = { 1: [0, 0, 0], 6: [Math.PI, 0, 0], 2: [-Math.PI / 2, 0, 0], 5: [Math.PI / 2, 0, 0], 3: [0, 0, Math.PI / 2], 4: [0, 0, -Math.PI / 2] };
const Y = new THREE.Vector3(0, 1, 0);
const DIE_Y = 0.25;

export function faceQuat(n, yaw) {
  const qf = new THREE.Quaternion().setFromEuler(new THREE.Euler(...FACE_EULER[n]));
  return new THREE.Quaternion().setFromAxisAngle(Y, yaw).multiply(qf);
}
// Face tournée vers le haut pour une orientation donnée (vérification et tests).
export function faceUp(q) {
  const inv = q.clone().invert();
  const up = Y.clone().applyQuaternion(inv);
  const axes = [[1, 0, 1, 0], [6, 0, -1, 0], [2, 0, 0, 1], [5, 0, 0, -1], [3, 1, 0, 0], [4, -1, 0, 0]];
  let best = 1;
  let bd = -2;
  for (const [n, x, y, z] of axes) {
    const d = up.x * x + up.y * y + up.z * z;
    if (d > bd) {
      bd = d;
      best = n;
    }
  }
  return best;
}

export default function diceProp({ engine, kit, audio, hud }) {
  let busy = false;
  let last = null;

  function pickTargets(n) {
    const out = [];
    for (let tries = 0; out.length < n && tries < 60; tries++) {
      const p = new THREE.Vector3(-1.0 + Math.random() * 1.9, DIE_Y, -0.45 + Math.random() * 1.4);
      if (out.every((o) => o.distanceTo(p) > 0.75)) out.push(p);
    }
    while (out.length < n) out.push(new THREE.Vector3(-0.6 + out.length * 0.8, DIE_Y, 0.3));
    return out;
  }

  function throwDie(d, { from, to, value, delay = 0, dur = 1.2 }) {
    const p0 = from ? from.clone() : d.position.clone();
    const q0 = d.quaternion.clone();
    const q1 = faceQuat(value, Math.random() * Math.PI * 2);
    const axis = new THREE.Vector3(Math.random() - 0.5, Math.random() * 0.4, Math.random() - 0.5).normalize();
    const spin = Math.PI * (5 + Math.random() * 3);
    const hops = [0, 0.46, 0.74, 0.9, 1];
    const heights = [1.7 + Math.random() * 0.4, 0.45, 0.13, 0];
    let lastSeg = 0;
    const qs = new THREE.Quaternion();
    if (engine.reducedMotion) {
      d.position.copy(to);
      d.quaternion.copy(q1);
      d.scale.setScalar(1);
      return Promise.resolve();
    }
    return kit.wait(delay).then(() =>
      kit.tween(
        dur,
        (k, t) => {
          let seg = 0;
          while (seg < 3 && t > hops[seg + 1]) seg++;
          if (seg !== lastSeg) {
            audio.play('dice', { k: 1 - seg * 0.25 });
            lastSeg = seg;
          }
          const s = clamp01((t - hops[seg]) / (hops[seg + 1] - hops[seg]));
          const h = ease.out(Math.min(1, t * 1.15));
          d.position.lerpVectors(p0, to, h);
          const base = seg === 0 ? p0.y + (DIE_Y - p0.y) * s : DIE_Y;
          d.position.y = base + heights[seg] * 4 * s * (1 - s);
          qs.setFromAxisAngle(axis, spin * Math.pow(1 - t, 2));
          const q = q1.clone().multiply(qs);
          if (t < 0.12) q.slerp(q0, 1 - t / 0.12);
          d.quaternion.copy(q);
          d.scale.setScalar(Math.min(1, d.scale.x + 0.2));
          if (t >= 1) d.quaternion.copy(q1);
        },
        ease.linear,
      ),
    );
  }

  async function roll(fromLocal = null) {
    const dice = ['die_a', 'die_b'].map((n) => engine.node('dice', n)).filter(Boolean);
    const root = engine.get('dice');
    if (!dice.length || !root) return wobble();
    busy = true;
    const values = dice.map(() => 1 + Math.floor(Math.random() * 6));
    const targets = pickTargets(dice.length);
    await Promise.all(dice.map((d, i) => throwDie(d, { from: fromLocal, to: targets[i], value: values[i], delay: i * 0.08, dur: 1.15 + i * 0.1 })));
    audio.play('dice', { k: 0.4 });
    last = values;
    const mid = new THREE.Vector3();
    dice.forEach((d) => mid.add(d.getWorldPosition(new THREE.Vector3())));
    mid.multiplyScalar(1 / dice.length);
    mid.y += 0.5;
    const total = values.reduce((a, b) => a + b, 0);
    if (values.length === 2 && values[0] === 6 && values[1] === 6) {
      hud.bubble('Coup critique !', mid, { kind: 'gold', duration: 3 });
      engine.fx.emit('sparks', mid.clone(), 90, { color: ['#ffd86b', '#fff3c4', '#f2b636'], speed: 2.6, up: 2.4, life: 1.4 });
      engine.camera.shake(0.2, 0.4);
      audio.play('fanfare');
      hud.toast({ title: SECRETS.crit.name, text: SECRETS.crit.text, kind: 'secret' });
    } else if (values.length === 2 && values[0] === 1 && values[1] === 1) {
      hud.bubble('Échec critique…', mid, { kind: 'grey', duration: 3 });
      engine.fx.emit('smoke', mid.clone().setY(0.4), 18, { color: ['#6b6560', '#8d8780'], spread: 0.35, up: 0.5, life: 2.2, size: 0.9 });
      audio.play('blow');
    } else {
      hud.bubble(`${values.join(' + ')} = ${total}`, mid, { kind: 'dice', duration: 2.6 });
    }
    busy = false;
    return values;
  }

  async function wobble() {
    const p = kit.parts('dice');
    if (!p) return;
    busy = true;
    await kit.tween(0.6, (k) => {
      p.content.position.y = hump(k) * 0.8;
      p.content.rotation.y = k * Math.PI * 2;
    });
    busy = false;
  }

  // Gobelet : il se redresse, avale les dés, secoue, puis les relance.
  async function cupRoll() {
    const cup = engine.node('dice', 'cup');
    const dice = ['die_a', 'die_b'].map((n) => engine.node('dice', n)).filter(Boolean);
    if (!cup || !dice.length) return roll();
    busy = true;
    const restP = cup.position.clone();
    const restQ = cup.quaternion.clone();
    const yaw = new THREE.Quaternion().setFromAxisAngle(Y, 0.6);
    const upQ = yaw.clone().multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(0, 0, 1), -Math.PI / 2));
    const upP = restP.clone().setY(1.0);
    audio.play('whoosh');
    await kit.tween(0.45, (k) => {
      cup.position.lerpVectors(restP, upP, k);
      cup.quaternion.slerpQuaternions(restQ, upQ, k);
    }, ease.outBack);
    // Les dés sautent dans le gobelet.
    const mouth = upP.clone().setY(1.35);
    const starts = dice.map((d) => d.position.clone());
    await kit.tween(0.42, (k) => {
      dice.forEach((d, i) => {
        d.position.lerpVectors(starts[i], mouth, k);
        d.position.y += hump(k) * 0.9;
        d.scale.setScalar(Math.max(0.01, 1 - k * k));
      });
    }, ease.inOut);
    // Secousses.
    let acc = 0;
    await kit.tween(0.8, (k, t, dt) => {
      acc += dt;
      if (acc > 0.09) {
        acc = 0;
        audio.play('dice', { k: 0.5 });
      }
      const a = Math.sin(t * 50) * 0.18 * (1 - t * 0.5);
      cup.quaternion.copy(upQ).multiply(new THREE.Quaternion().setFromAxisAngle(new THREE.Vector3(1, 0, 0), a));
      cup.position.copy(upP).add(new THREE.Vector3(Math.sin(t * 43) * 0.08, Math.abs(Math.sin(t * 31)) * 0.12, 0));
    }, ease.linear);
    // Le gobelet bascule vers la table et les dés jaillissent de l'ouverture.
    await kit.tween(0.25, (k) => {
      cup.quaternion.slerpQuaternions(upQ, restQ, k);
      cup.position.lerpVectors(upP, restP.clone().setY(0.75), k);
    }, ease.in);
    const opening = cup.position.clone().add(new THREE.Vector3(-0.83, 0, 0.56).multiplyScalar(0.2));
    const rolled = roll(opening);
    kit.tween(0.6, (k) => cup.position.lerpVectors(restP.clone().setY(0.75), restP, k), ease.out);
    await rolled;
    busy = false;
  }

  return {
    ids: ['dice'],
    curiosity: 'dice',
    info(hit) {
      if (hit && hit.node && hit.node.name === 'cup') return { label: 'Gobelet à dés', hint: 'Clic : secouer et relancer' };
      return null;
    },
    click(hit) {
      if (busy) return;
      if (hit && hit.node && hit.node.name === 'cup') cupRoll();
      else roll();
    },
    // Pour les tests : dernier tirage et faces lues sur les nœuds.
    get last() {
      return last;
    },
    readFaces() {
      return ['die_a', 'die_b'].map((n) => engine.node('dice', n)).filter(Boolean).map((d) => faceUp(d.quaternion));
    },
    roll,
  };
}
