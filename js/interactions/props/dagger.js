// Dague (interaction 15, curiosité) : survol = un reflet glisse sur la lame ; clic = elle
// tournoie et se plante dans la table (secousse, éclats) ; reclic : on l'arrache.
import * as THREE from 'three';
import { ease, hump } from '../kit.js';
import { createGlint } from './blade.js';

const PLANT = -(Math.PI / 2 - 0.24);

export default function daggerProp({ engine, kit, audio }) {
  let planted = false;
  let busy = false;
  const glint = createGlint(engine, kit, { id: 'dagger', node: 'dagger', from: 0.3, to: 1.3, y: 0.14 });

  function tipLocal(d) {
    const tip = engine.node('dagger', 'tip');
    if (!tip || tip === d) return new THREE.Vector3(1.3, 0.1, 0);
    const p = tip.getWorldPosition(new THREE.Vector3());
    // Repère de la dague au repos (position/rotation nulles), pour ne pas dépendre de l'état courant.
    const saved = { p: d.position.clone(), r: d.rotation.z };
    d.position.set(0, 0, 0);
    d.rotation.z = 0;
    d.updateMatrixWorld(true);
    tip.getWorldPosition(p);
    const local = d.worldToLocal(p.clone());
    d.position.copy(saved.p);
    d.rotation.z = saved.r;
    d.updateMatrixWorld(true);
    return local;
  }

  async function plant(d) {
    busy = true;
    const tl = tipLocal(d);
    const rotated = tl.clone().applyAxisAngle(new THREE.Vector3(0, 0, 1), PLANT);
    const end = new THREE.Vector3(0.55 - rotated.x, -0.24 - rotated.y, 0);
    const start = d.position.clone();
    const r0 = d.rotation.z;
    const turns = -Math.PI * 4;
    audio.play('whoosh');
    await kit.tween(1.0, (k) => {
      d.position.lerpVectors(start, end, k);
      d.position.y += Math.sin(Math.PI * k) * 2.6;
      d.rotation.z = r0 + (turns + PLANT - r0) * ease.inOut(k);
    }, ease.linear);
    d.position.copy(end);
    d.rotation.z = PLANT;
    planted = true;
    audio.play('thunk');
    engine.camera.shake(0.28, 0.3);
    const tw = tl.clone();
    d.localToWorld(tw);
    tw.y = 0.05;
    engine.fx.emit('shards', tw, 26, { color: ['#6b3f22', '#8a5530', '#b9773f'], speed: 1.6, up: 2, size: 0.08 });
    engine.fx.emit('smoke', tw, 6, { color: ['#a58a6a'], spread: 0.1, up: 0.3, life: 1.2, size: 0.4 });
    busy = false;
  }

  async function pull(d) {
    busy = true;
    const start = d.position.clone();
    audio.play('shing');
    await kit.tween(0.75, (k) => {
      d.position.lerpVectors(start, new THREE.Vector3(0, 0, 0), ease.inOut(k));
      d.position.y += hump(k) * 1.2;
      d.rotation.z = PLANT * (1 - ease.inOut(k));
    }, ease.linear);
    d.position.set(0, 0, 0);
    d.rotation.z = 0;
    planted = false;
    audio.play('toc');
    busy = false;
  }

  return {
    ids: ['dagger'],
    curiosity: 'dagger',
    info() {
      return { hint: planted ? "Clic : l'arracher" : 'Clic : la planter' };
    },
    hover(on) {
      glint.set(on && !planted);
    },
    click() {
      if (busy) return;
      glint.set(false);
      const d = engine.node('dagger', 'dagger') || (kit.parts('dagger') || {}).content;
      if (!d) return;
      if (planted) pull(d);
      else plant(d);
    },
    get planted() {
      return planted;
    },
  };
}
