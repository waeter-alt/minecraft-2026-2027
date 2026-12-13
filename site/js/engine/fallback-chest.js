// Coffre construit en code (repli du GLB, DESIGN §4.1) : même silhouette et mêmes mécanismes
// que le coffre d'origine (CH = { w: 5, h: 2.2, d: 3.4, t: 0.25, lidH: 0.9 }), mais biseauté,
// peint en haute résolution et lissé. Les nœuds portent les noms du GLB (DESIGN §4.5).
import * as THREE from 'three';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { FALLBACK, rboxGeometry, bevelCylinderGeometry } from './materials.js';
import { paintRunes, paintMetal, toTexture, PAL } from './textures.js';

export const CH = { w: 5, h: 2.2, d: 3.4, t: 0.25, lidH: 0.9 };

// Regroupe les pièces statiques par matériau : une géométrie fusionnée = un draw call.
class Batch {
  constructor() {
    this.parts = new Map();
  }
  add(geo, mat, x = 0, y = 0, z = 0, rx = 0, ry = 0, rz = 0) {
    const g = (geo.index ? geo.toNonIndexed() : geo.clone());
    const m = new THREE.Matrix4().compose(new THREE.Vector3(x, y, z), new THREE.Quaternion().setFromEuler(new THREE.Euler(rx, ry, rz)), new THREE.Vector3(1, 1, 1));
    g.applyMatrix4(m);
    for (const k of Object.keys(g.attributes)) if (!['position', 'normal', 'uv'].includes(k)) g.deleteAttribute(k);
    if (!this.parts.has(mat)) this.parts.set(mat, []);
    this.parts.get(mat).push(g);
    return this;
  }
  build(parent, { castShadow = true } = {}) {
    for (const [mat, list] of this.parts) {
      const mesh = new THREE.Mesh(mergeGeometries(list, false), mat);
      mesh.castShadow = castShadow;
      mesh.receiveShadow = true;
      parent.add(mesh);
    }
    return parent;
  }
}

function gearGeometry(r, teeth, thick) {
  const shape = new THREE.Shape();
  const rOut = r + 0.08;
  const steps = teeth * 4;
  for (let i = 0; i <= steps; i++) {
    const a = (i / steps) * Math.PI * 2;
    const phase = i % 4;
    const rr = phase === 1 || phase === 2 ? rOut : r;
    const x = Math.cos(a) * rr;
    const y = Math.sin(a) * rr;
    if (i === 0) shape.moveTo(x, y); else shape.lineTo(x, y);
  }
  // Rayons ajourés.
  if (r > 0.3) {
    const holes = 5;
    for (let k = 0; k < holes; k++) {
      const a = (k / holes) * Math.PI * 2 + 0.3;
      const h = new THREE.Path();
      h.absarc(Math.cos(a) * r * 0.58, Math.sin(a) * r * 0.58, r * 0.18, 0, Math.PI * 2, true);
      shape.holes.push(h);
    }
  }
  const g = new THREE.ExtrudeGeometry(shape, { depth: thick, bevelEnabled: true, bevelThickness: 0.025, bevelSize: 0.022, bevelSegments: 2, curveSegments: 8 });
  g.translate(0, 0, -thick / 2);
  g.computeVertexNormals();
  return g;
}

function rivet() {
  const g = new THREE.SphereGeometry(0.045, 10, 6, 0, Math.PI * 2, 0, Math.PI / 2);
  return g;
}

export function buildFallbackChest() {
  const { w, h, d, t, lidH } = CH;
  const M = {
    wood: FALLBACK.chestWood(),
    iron: FALLBACK.iron(),
    darkIron: FALLBACK.darkIron(),
    gold: FALLBACK.gold(),
    velvet: FALLBACK.velvet(),
    wick: FALLBACK.wick(),
    paper: FALLBACK.paper(),
    wax: FALLBACK.wax(),
  };

  const root = new THREE.Group();
  root.name = 'chest_root';
  const body = new THREE.Group();
  body.name = 'body';
  root.add(body);

  /* ---------- Caisse ---------- */
  const B = new Batch();
  const box = (bw, bh, bd, r = 0.05) => rboxGeometry(bw, bh, bd, { r, seg: 2 });
  B.add(box(w, t, d), M.wood, 0, t / 2, 0);
  B.add(box(w, h, t, 0.06), M.wood, 0, h / 2, d / 2 - t / 2);
  B.add(box(w, h, t, 0.06), M.wood, 0, h / 2, -d / 2 + t / 2);
  B.add(box(t, h, d - 2 * t, 0.06), M.wood, -w / 2 + t / 2, h / 2, 0);
  B.add(box(t, h, d - 2 * t, 0.06), M.wood, w / 2 - t / 2, h / 2, 0);
  B.add(box(w - 2 * t, 0.08, d - 2 * t, 0.03), M.velvet, 0, t + 0.04, 0);
  // Cerclage de fer en haut de la caisse, avec rivets.
  const o = 0.05;
  B.add(box(w + o * 2, 0.22, 0.08, 0.03), M.iron, 0, h - 0.2, d / 2 + 0.02);
  B.add(box(w + o * 2, 0.22, 0.08, 0.03), M.iron, 0, h - 0.2, -d / 2 - 0.02);
  B.add(box(0.08, 0.22, d + o * 2, 0.03), M.iron, -w / 2 - 0.02, h - 0.2, 0);
  B.add(box(0.08, 0.22, d + o * 2, 0.03), M.iron, w / 2 + 0.02, h - 0.2, 0);
  for (let k = -5; k <= 5; k++) {
    if (Math.abs(k) === 4) continue;
    B.add(rivet(), M.darkIron, k * 0.44, h - 0.2, d / 2 + 0.06, Math.PI / 2, 0, 0);
  }
  // Bandes verticales.
  for (const x of [-1.85, 1.85]) {
    B.add(box(0.32, h, 0.07, 0.025), M.iron, x, h / 2, d / 2 + 0.03);
    B.add(box(0.32, h, 0.07, 0.025), M.iron, x, h / 2, -d / 2 - 0.03);
    for (const y of [0.35, 0.95, 1.55]) {
      B.add(rivet(), M.darkIron, x, y, d / 2 + 0.065, Math.PI / 2, 0, 0);
      B.add(rivet(), M.darkIron, x, y, -d / 2 - 0.065, -Math.PI / 2, 0, 0);
    }
  }
  // Coins dorés ciselés.
  for (const sx of [-1, 1]) for (const sz of [-1, 1]) {
    B.add(box(0.42, 0.42, 0.42, 0.07), M.gold, sx * (w / 2 - 0.12), 0.21, sz * (d / 2 - 0.12));
    B.add(box(0.42, 0.32, 0.42, 0.07), M.gold, sx * (w / 2 - 0.12), h - 0.15, sz * (d / 2 - 0.12));
    B.add(box(0.5, 0.12, 0.5, 0.04), M.darkIron, sx * (w / 2 - 0.25), 0.02, sz * (d / 2 - 0.25));
  }
  // Plaque de serrure ouvragée.
  B.add(box(0.78, 1.0, 0.1, 0.05), M.gold, 0, 1.3, d / 2 + 0.06);
  B.add(box(0.6, 0.82, 0.06, 0.03), M.darkIron, 0, 1.3, d / 2 + 0.1);
  B.add(box(0.5, 0.72, 0.06, 0.03), M.gold, 0, 1.3, d / 2 + 0.13);
  B.add(bevelCylinderGeometry(0.075, 0.05, { bevel: 0.01, seg: 16 }), M.wick, 0, 1.42, d / 2 + 0.165, Math.PI / 2, 0, 0);
  B.add(box(0.07, 0.22, 0.05, 0.015), M.wick, 0, 1.28, d / 2 + 0.165);
  for (const [x, y] of [[-0.3, 1.72], [0.3, 1.72], [-0.3, 0.88], [0.3, 0.88]]) B.add(rivet(), M.gold, x, y, d / 2 + 0.12, Math.PI / 2, 0, 0);
  // Pièces au fond du coffre.
  const coin = bevelCylinderGeometry(0.24, 0.07, { bevel: 0.025, seg: 20 });
  [[-1.7, -0.9], [1.6, 0.9], [1.9, -0.7], [-1.5, 1.0], [-1.9, 0.6], [1.2, -1.1]].forEach(([x, z], i) => B.add(coin, M.gold, x, t + 0.12, z, (i % 3) * 0.08, i, 0.04));
  B.build(body);

  /* ---------- Engrenages ---------- */
  const gearSpecs = [
    ['gear_L_big', -1.0, 1.05, 0.48, 10, 0],
    ['gear_R_big', 1.0, 1.05, 0.48, 10, 0.3],
    ['gear_L_small', -1.05, 1.75, 0.22, 6, 0],
    ['gear_R_small', 1.05, 1.75, 0.22, 6, 0],
  ];
  const gearGeoCache = {};
  for (const [name, x, y, r, teeth, rot] of gearSpecs) {
    const pivot = new THREE.Group();
    pivot.name = name;
    pivot.position.set(x, y, d / 2 + 0.1);
    pivot.rotation.z = rot;
    const key = `${r}:${teeth}`;
    gearGeoCache[key] = gearGeoCache[key] || gearGeometry(r, teeth, 0.1);
    const gm = new THREE.Mesh(gearGeoCache[key], M.gold);
    gm.castShadow = true;
    gm.receiveShadow = true;
    pivot.add(gm);
    const hub = new THREE.Mesh(bevelCylinderGeometry(r * 0.3, 0.2, { bevel: 0.03, seg: 16 }), M.darkIron);
    hub.rotation.x = Math.PI / 2;
    hub.castShadow = true;
    pivot.add(hub);
    root.add(pivot);
  }

  /* ---------- Couvercle en deux battants ---------- */
  function buildLid(side) {
    const hw = w / 2;
    const pivot = new THREE.Group();
    pivot.name = side < 0 ? 'lid_L' : 'lid_R';
    pivot.position.set(side * hw, h, 0);
    const L = new Batch();
    const cx = (-side * hw) / 2;
    const inner = -side * (hw - t / 2);
    L.add(box(hw, t, d, 0.06), M.wood, cx, lidH - t / 2, 0);
    L.add(box(hw, lidH - t, t, 0.05), M.wood, cx, (lidH - t) / 2, d / 2 - t / 2);
    L.add(box(hw, lidH - t, t, 0.05), M.wood, cx, (lidH - t) / 2, -d / 2 + t / 2);
    L.add(box(t, lidH - t, d - 2 * t, 0.05), M.wood, (-side * t) / 2, (lidH - t) / 2, 0);
    L.add(box(t, lidH - t, d - 2 * t, 0.05), M.wood, inner, (lidH - t) / 2, 0);
    L.add(box(hw - 2 * t, 0.05, d - 2 * t, 0.02), M.velvet, cx, lidH - t - 0.03, 0);
    for (const z of [-1.1, 1.1]) {
      L.add(box(hw + 0.04, 0.07, 0.32, 0.025), M.iron, cx, lidH + 0.03, z);
      for (const k of [0.2, 0.5, 0.8]) L.add(rivet(), M.darkIron, -side * hw * k, lidH + 0.065, z);
    }
    L.add(box(hw + 0.04, 0.2, 0.07, 0.025), M.iron, cx, 0.12, d / 2 + 0.03);
    L.add(box(hw + 0.04, 0.2, 0.07, 0.025), M.iron, cx, 0.12, -d / 2 - 0.03);
    // Liseré doré le long de la jointure.
    L.add(box(0.16, 0.09, d + 0.04, 0.03), M.gold, -side * (hw - 0.08), lidH + 0.035, 0);
    for (const sz of [-1, 1]) L.add(box(0.42, 0.42, 0.42, 0.07), M.gold, -side * 0.12, lidH - 0.15, sz * (d / 2 - 0.12));
    // Charnières.
    for (const z of [-1.1, 1.1]) L.add(bevelCylinderGeometry(0.12, 0.5, { bevel: 0.03, seg: 14 }), M.darkIron, side * 0.03, 0.05, z, Math.PI / 2, 0, 0);
    L.build(pivot);
    return pivot;
  }
  root.add(buildLid(-1), buildLid(1));

  /* ---------- Sceau central ---------- */
  const seal = new THREE.Group();
  seal.name = 'seal';
  seal.position.set(0, h + lidH + 0.06, 0);
  root.add(seal);
  const sealSpin = new THREE.Group();
  sealSpin.name = 'seal_spin';
  seal.add(sealSpin);
  const S = new Batch();
  S.add(bevelCylinderGeometry(0.82, 0.14, { bevel: 0.04, seg: 40 }), M.gold);
  S.add(bevelCylinderGeometry(0.4, 0.2, { bevel: 0.04, seg: 24 }), M.darkIron);
  for (let i = 0; i < 4; i++) {
    const a = (i / 4) * Math.PI * 2 + Math.PI / 4;
    S.add(box(0.16, 0.2, 0.16, 0.04), M.gold, Math.cos(a) * 0.74, 0.05, Math.sin(a) * 0.74, 0, -a, 0);
  }
  S.build(sealSpin);
  // Runes gravées : disque émissif posé sur le sceau.
  const runesMat = new THREE.MeshStandardMaterial({
    name: 'seal_runes',
    map: toTexture(paintMetal({ ramp: PAL.gold, seed: 41 }), { repeat: false }),
    emissive: new THREE.Color('#b46cf2'),
    emissiveMap: toTexture(paintRunes({ size: 512 }), { repeat: false, srgb: true }),
    emissiveIntensity: 0.2,
    roughness: 0.32,
    metalness: 0.85,
  });
  const runesGeo = new THREE.CircleGeometry(0.8, 48);
  runesGeo.rotateX(-Math.PI / 2);
  const runes = new THREE.Mesh(runesGeo, runesMat);
  runes.name = 'seal_runes';
  runes.position.y = 0.071;
  runes.receiveShadow = true;
  sealSpin.add(runes);
  // Gemme taillée.
  const gemMat = new THREE.MeshStandardMaterial({ name: 'gem', color: new THREE.Color('#b46cf2'), emissive: new THREE.Color('#8b3be0'), emissiveIntensity: 0.8, roughness: 0.15, metalness: 0.1, flatShading: true });
  const gem = new THREE.Mesh(new THREE.OctahedronGeometry(0.3, 0), gemMat);
  gem.name = 'gem';
  gem.position.y = 0.2;
  gem.scale.y = 0.7;
  gem.castShadow = true;
  sealSpin.add(gem);

  // Loquets : la géométrie part du pivot vers l'extérieur (scale.x animé).
  for (const side of [-1, 1]) for (const z of [0.42, -0.42]) {
    const pivot = new THREE.Group();
    pivot.name = `latch_${side < 0 ? 'L' : 'R'}_${z > 0 ? 'front' : 'back'}`;
    pivot.position.set(side * 0.6, -0.02, z);
    const Lb = new Batch();
    Lb.add(box(1.3, 0.1, 0.22, 0.03), M.iron, side * 0.65, 0, 0);
    Lb.add(box(0.2, 0.16, 0.3, 0.04), M.darkIron, side * 1.3, 0, 0);
    Lb.build(pivot);
    seal.add(pivot);
  }

  /* ---------- Intérieur : le parchemin roulé ---------- */
  const scroll = new THREE.Group();
  scroll.name = 'scroll_roll';
  scroll.position.set(0, t + 0.42, 0.1);
  scroll.rotation.y = 0.12;
  root.add(scroll);
  const Sc = new Batch();
  Sc.add(bevelCylinderGeometry(0.32, 3.0, { bevel: 0.05, seg: 24 }), M.paper, 0, 0, 0, 0, 0, Math.PI / 2);
  for (const s of [-1, 1]) {
    Sc.add(bevelCylinderGeometry(0.4, 0.16, { bevel: 0.04, seg: 24 }), M.gold, s * 1.56, 0, 0, 0, 0, Math.PI / 2);
    Sc.add(bevelCylinderGeometry(0.14, 0.2, { bevel: 0.04, seg: 16 }), M.gold, s * 1.72, 0, 0, 0, 0, Math.PI / 2);
  }
  Sc.add(bevelCylinderGeometry(0.335, 0.22, { bevel: 0.02, seg: 24 }), M.wax, 0, 0, 0, 0, 0, Math.PI / 2);
  Sc.add(bevelCylinderGeometry(0.2, 0.08, { bevel: 0.03, seg: 20 }), M.wax, 0, 0, 0.35, Math.PI / 2, 0, 0);
  Sc.build(scroll);

  /* ---------- Repères ---------- */
  const innerLight = new THREE.Object3D();
  innerLight.name = 'inner_light';
  innerLight.position.set(0, 1.4, 0);
  root.add(innerLight);
  const keyhole = new THREE.Object3D();
  keyhole.name = 'keyhole';
  keyhole.position.set(0, 1.35, 1.82);
  root.add(keyhole);

  return root;
}
