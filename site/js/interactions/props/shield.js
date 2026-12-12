// Écu armorié (interaction 17, curiosité) : l'écu pivote et révèle un autre blason ; 4 blasons
// de seigneurs défilent. Atlas 2x2 : on décale les UV de la face (RepeatWrapping,
// donc ±0,5 donnent la même case quel que soit le sens de flipY).
import * as THREE from 'three';
import { ease } from '../kit.js';
import { BLAZONS } from '../../lore.js';

export default function shieldProp({ engine, kit, audio, hud }) {
  let index = 0;
  let busy = false;
  let tex = null;
  let boundMesh = null;
  const cells = (engine.manifest.models.find((m) => m.id === 'shield') || {}).blazons;
  const cellOf = (name) => (cells && cells.cells && cells.cells[name]) || [0, 0];

  function faceTexture() {
    const faces = engine.node('shield', 'shield_faces');
    if (!faces) return null;
    let mesh = null;
    faces.traverse((o) => { if (!mesh && o.isMesh) mesh = o; });
    if (!mesh || !mesh.material || !mesh.material.map) return null;
    if (boundMesh === mesh && tex) return tex;
    boundMesh = mesh;
    tex = mesh.material.map.clone();
    tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
    tex.needsUpdate = true;
    mesh.material.map = tex;
    mesh.material.needsUpdate = true;
    return tex;
  }

  function apply(i) {
    const t = faceTexture();
    if (!t) return;
    const [u, v] = cellOf(BLAZONS[i].cell);
    t.offset.set(u, v);
  }

  return {
    ids: ['shield'],
    curiosity: 'shield',
    async click() {
      if (busy) return;
      busy = true;
      const s = engine.node('shield', 'shield') || (kit.parts('shield') || {}).content;
      const next = (index + 1) % BLAZONS.length;
      audio.play('whoosh');
      let swapped = false;
      if (s && s.userData.y0 === undefined) s.userData.y0 = s.position.y;
      const y0 = s ? s.userData.y0 : 0;
      await kit.tween(1.0, (k) => {
        if (s) {
          s.rotation.y = Math.PI * 2 * k;
          s.position.y = y0 + Math.sin(Math.PI * Math.min(1, k)) * 0.35;
        }
        if (!swapped && k > 0.25) {
          swapped = true;
          apply(next);
        }
      }, ease.outBack);
      if (!swapped) apply(next);
      if (s) {
        s.rotation.y = 0;
        s.position.y = y0;
      }
      index = next;
      audio.play('toc');
      const top = kit.top('shield');
      top.y += 0.4;
      hud.bubble(BLAZONS[index].name, top, { kind: 'gold', duration: 2.4, key: 'shield' });
      engine.fx.emit('sparks', top.clone().setY(top.y - 0.8), 16, { color: ['#ffd86b', '#fff3c4'], speed: 1, up: 1, life: 0.8 });
      busy = false;
    },
    get index() {
      return index;
    },
  };
}
