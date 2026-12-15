// Clé ouvragée (interaction 19, curiosité) : on la prend (glisser, ou clic puis clic), elle suit
// le curseur ; posée sur le coffre, elle entre dans la serrure, tourne et déclenche l'ouverture
// spéciale. Ailleurs, elle retourne à sa place. Au clavier : elle va seule jusqu'au coffre.
import * as THREE from 'three';
import { ease, hump } from '../kit.js';

const X = new THREE.Vector3(1, 0, 0);
const Yv = new THREE.Vector3(0, 1, 0);

export default function keyProp({ engine, kit, audio, hud, reg }) {
  let state = 'home'; // home | carry | moving | locked
  let home = null;
  let bitLocal = null;
  let downAt = null;
  let swallowClick = false;
  const target = new THREE.Vector3();
  const tmp = new THREE.Vector3();
  let bob = 0;

  function root() {
    return engine.get('key');
  }
  function remember() {
    const r = root();
    if (!r || home) return;
    home = { p: r.position.clone(), q: r.quaternion.clone() };
    const bit = engine.node('key', 'bit');
    r.updateMatrixWorld(true);
    bitLocal = bit ? r.worldToLocal(bit.getWorldPosition(new THREE.Vector3())) : new THREE.Vector3(1.0, 0.07, 0);
  }

  engine.onTick((dt) => {
    const r = root();
    if (!r || state !== 'carry') return;
    bob += dt;
    const k = Math.min(1, dt * 14);
    r.position.lerp(tmp.copy(target).setY(1.1 + Math.sin(bob * 4) * 0.06), k);
    // Elle s'oriente doucement vers le coffre.
    const yaw = Math.atan2(-(0 - r.position.z), 0 - r.position.x);
    const q = new THREE.Quaternion().setFromAxisAngle(Yv, yaw).multiply(new THREE.Quaternion().setFromAxisAngle(X, 0.5 + Math.sin(bob * 3) * 0.1));
    r.quaternion.slerp(q, Math.min(1, dt * 6));
  });

  engine.chest.onChange((s) => {
    if (s === 'closed' && state === 'locked') goHome(0.9);
  });

  function overChest(x, y) {
    const p = kit.pointerOnPlane(x, y, 1.6, tmp);
    return p && Math.abs(p.x) < 3.1 && Math.abs(p.z) < 2.6;
  }

  function start({ follow = true } = {}) {
    remember();
    if (state !== 'home' || !home || engine.chest.state !== 'closed') return false;
    state = 'carry';
    reg.discover('key');
    audio.play('coin', { pitch: 0.7 });
    target.copy(home.p);
    if (follow && reg.pointer.type === 'mouse') kit.pointerOnPlane(reg.pointer.x, reg.pointer.y, 1.1, target);
    reg.capture({
      move(e) {
        kit.pointerOnPlane(e.clientX, e.clientY, 1.1, target);
        const over = overChest(e.clientX, e.clientY);
        engine.setHover(over ? 'chest' : null);
        hud.showTip({ label: 'La clé ouvragée', hint: over ? 'Relâche : ouvrir le coffre' : 'Pose-la sur le coffre' }, e.clientX, e.clientY);
      },
      up(e) {
        if (!downAt) return;
        const moved = Math.hypot(e.clientX - downAt.x, e.clientY - downAt.y) > 12;
        downAt = null;
        if (moved) {
          swallowClick = true;
          drop(e.clientX, e.clientY, true);
        }
      },
      click(e) {
        if (swallowClick) {
          swallowClick = false;
          return;
        }
        drop(e.clientX, e.clientY);
      },
      cancel() {
        drop(-1, -1);
      },
    });
    const at = kit.world('key');
    at.y += 0.5;
    hud.bubble(reg.pointer.type === 'mouse' ? 'Pose-la sur le coffre…' : 'Touche le coffre…', at, { kind: 'gold', duration: 2.2 });
    return true;
  }

  // Après un glissé, le « click » du même geste arrive juste après : on garde la capture
  // jusque-là pour qu'il ne retombe pas sur le coffre.
  function drop(x, y, defer = false) {
    if (defer) setTimeout(() => reg.release(), 0);
    else reg.release();
    engine.setHover(null);
    hud.hideTip();
    if (x >= 0 && overChest(x, y) && engine.chest.state === 'closed') insert();
    else goHome(0.6);
  }

  async function goHome(dur) {
    const r = root();
    if (!r || !home) return;
    state = 'moving';
    r.visible = true;
    const p0 = r.position.clone();
    const q0 = r.quaternion.clone();
    await kit.tween(dur, (k) => {
      r.position.lerpVectors(p0, home.p, ease.inOut(k));
      r.position.y += hump(k) * 0.8;
      r.quaternion.slerpQuaternions(q0, home.q, ease.inOut(k));
    }, ease.linear);
    r.position.copy(home.p);
    r.quaternion.copy(home.q);
    audio.play('coin', { pitch: 0.6 });
    state = 'home';
  }

  async function insert() {
    const r = root();
    if (!r) return;
    state = 'moving';
    const hole = engine.chest.keyholeWorld ? engine.chest.keyholeWorld().clone() : new THREE.Vector3(0, 1.35, 1.82);
    // Clé à plat sur la tranche (+x local vers -z monde), puis un quart de tour dans la serrure.
    const qIn = new THREE.Quaternion().setFromAxisAngle(Yv, Math.PI / 2).multiply(new THREE.Quaternion().setFromAxisAngle(X, Math.PI / 2));
    const qTurn = qIn.clone().multiply(new THREE.Quaternion().setFromAxisAngle(X, Math.PI / 2));
    const bitW = bitLocal.clone().applyQuaternion(qIn);
    const inside = hole.clone().sub(bitW).add(new THREE.Vector3(0, 0, -0.28));
    const approach = inside.clone().add(new THREE.Vector3(0, 0.15, 1.3));
    const p0 = r.position.clone();
    const q0 = r.quaternion.clone();
    await kit.tween(0.6, (k) => {
      r.position.lerpVectors(p0, approach, k);
      r.position.y += hump(k) * 0.6;
      r.quaternion.slerpQuaternions(q0, qIn, k);
    }, ease.inOut);
    await kit.tween(0.3, (k) => r.position.lerpVectors(approach, inside, k), ease.in);
    audio.play('click');
    await kit.wait(0.12);
    await kit.tween(0.4, (k) => r.quaternion.slerpQuaternions(qIn, qTurn, k), ease.outBack);
    audio.play('chtonk');
    engine.fx.emit('sparks', hole, 40, { color: ['#ffd86b', '#fff3c4', '#f2b636'], speed: 1.8, up: 1.6, life: 1 });
    state = 'locked';
    engine.chest.open({ special: true });
  }

  return {
    ids: ['key'],
    curiosity: 'key',
    manualDiscover: true,
    info() {
      return { hint: 'Glisser : la poser sur le coffre' };
    },
    down(hit, e) {
      if (state !== 'home') return;
      downAt = { x: e.clientX, y: e.clientY };
      swallowClick = true;
      start();
    },
    click(hit, { keyboard } = {}) {
      remember();
      if (state !== 'home') return;
      if (keyboard) {
        if (engine.chest.state !== 'closed') return;
        reg.discover('key');
        insert();
        return;
      }
      start({ follow: false });
    },
    get state() {
      return state;
    },
  };
}
