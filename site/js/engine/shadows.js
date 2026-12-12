// Ombres de contact (DESIGN §1.4) : un décalque à dégradé doux sous chaque objet,
// tous regroupés dans un seul InstancedMesh (1 draw call).
import * as THREE from 'three';
import { paintContactShadow, toTexture } from './textures.js';

export function createContactShadows(scene, capacity = 96) {
  const geo = new THREE.PlaneGeometry(1, 1);
  geo.rotateX(-Math.PI / 2);
  const tex = toTexture(paintContactShadow({ size: 128 }), { repeat: false, srgb: false });
  const mat = new THREE.MeshBasicMaterial({
    color: 0x000000,
    alphaMap: tex,
    transparent: true,
    opacity: 0.55,
    depthWrite: false,
    polygonOffset: true,
    polygonOffsetFactor: -2,
    polygonOffsetUnits: -2,
    toneMapped: false,
  });
  const mesh = new THREE.InstancedMesh(geo, mat, capacity);
  mesh.count = 0;
  mesh.frustumCulled = false;
  mesh.renderOrder = 1;
  mesh.name = 'contact_shadows';
  scene.add(mesh);

  const entries = []; // { target: Object3D, w, d, lift: () => number, offset }
  const m4 = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const e = new THREE.Euler();
  const p = new THREE.Vector3();
  const s = new THREE.Vector3();
  const wp = new THREE.Vector3();

  // Ajoute une ombre sous `target` (suivie en x/z, rotation Y) ; w/d = empreinte au sol.
  function add(target, w, d, { strength = 1, follow = true, y = 0.012, offset = null } = {}) {
    if (entries.length >= capacity) return null;
    const entry = { target, w, d, strength, follow, y, offset: offset || new THREE.Vector3(), lift: 0, visible: true };
    entries.push(entry);
    mesh.count = entries.length;
    return entry;
  }

  function remove(entry) {
    const i = entries.indexOf(entry);
    if (i >= 0) entries.splice(i, 1);
    mesh.count = entries.length;
  }

  function update() {
    for (let i = 0; i < entries.length; i++) {
      const en = entries[i];
      let ry = 0;
      if (en.target) {
        en.target.getWorldPosition(wp);
        en.target.getWorldQuaternion(q);
        e.setFromQuaternion(q, 'YXZ');
        ry = e.y;
      } else wp.set(0, 0, 0);
      // Un objet soulevé : ombre plus large et plus pâle.
      const lift = Math.max(0, en.lift);
      const grow = 1 + lift * 1.6;
      const fade = en.visible ? en.strength / (1 + lift * 5) : 0;
      p.set(wp.x + en.offset.x, en.y, wp.z + en.offset.z);
      q.setFromAxisAngle(THREE.Object3D.DEFAULT_UP, ry);
      // L'opacité par instance passe par l'échelle : une ombre éteinte est réduite à zéro.
      const k = fade > 0.01 ? 1 : 0;
      s.set(en.w * 1.45 * grow * k, 1, en.d * 1.45 * grow * k);
      m4.compose(p, q, s);
      mesh.setMatrixAt(i, m4);
    }
    mesh.instanceMatrix.needsUpdate = true;
  }

  return { mesh, add, remove, update, entries };
}
