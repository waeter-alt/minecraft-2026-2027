// Contrat d'assets (DESIGN §4.4) : lecture du manifeste, chargement GLB/textures, placeholders.
// Une entrée dont le fichier manque ou échoue est remplacée par son placeholder, sans erreur bloquante.
// Pour éviter des 404 dans la console, seules les entrées en statut « done » sont demandées
// (?assets=all force l'essai de toutes).
import * as THREE from 'three';
import { GLTFLoader } from 'three/addons/loaders/GLTFLoader.js';
import { mergeGeometries } from 'three/addons/utils/BufferGeometryUtils.js';
import { FALLBACK, rbox, rboxGeometry, bcyl, bevelCylinderGeometry, placeholderMaterial } from './materials.js';
import { paintMap, paintDiceAtlas, toTexture, cached } from './textures.js';

const MINIMAL_MANIFEST = {
  version: 1,
  models: [
    { id: 'chest', file: 'models/chest.glb', status: 'todo', priority: 'critical', position: [0, 0, 0], rotationY: 0, scale: 1, footprint: [5.2, 3.3, 3.6], placeholder: { shape: 'code' }, interactive: true, label: "Le coffre de l'Interrègne", hint: "Clic : l'ouvrir" },
    { id: 'table', file: 'models/table.glb', status: 'todo', priority: 'critical', position: [0, 0, 0], rotationY: 0, scale: 1, footprint: [30, 1.2, 17], placeholder: { shape: 'box', color: '#6b3f22' }, interactive: false, bounds: { x: [-15, 15], z: [-9, 8] } },
  ],
  backgrounds: [],
  ui: [],
};

export async function loadManifest(url) {
  try {
    const res = await fetch(url, { cache: 'no-cache' });
    if (!res.ok) return MINIMAL_MANIFEST;
    const json = await res.json();
    if (!json || !Array.isArray(json.models)) return MINIMAL_MANIFEST;
    return json;
  } catch {
    return MINIMAL_MANIFEST;
  }
}

export function shouldLoad(entry, all = false) {
  if (!entry || !entry.file) return false;
  return all || entry.status === 'done';
}

const PRIORITY = { critical: 0, high: 1, normal: 2, bonus: 3 };
export function byPriority(a, b) {
  return (PRIORITY[a.priority] ?? 2) - (PRIORITY[b.priority] ?? 2);
}

let gltfLoader = null;
export function loadGLB(url) {
  if (!gltfLoader) gltfLoader = new GLTFLoader();
  return new Promise((resolve, reject) => gltfLoader.load(url, resolve, undefined, reject));
}

const texLoader = new THREE.TextureLoader();
export function loadTexture(url) {
  return new Promise((resolve, reject) => texLoader.load(url, resolve, undefined, reject));
}

/* =========================================================================
   Placeholders : même id, mêmes points de pose, mêmes nœuds nommés quand c'est utile.
   ========================================================================= */

function empty(name, x, y, z, parent) {
  const o = new THREE.Object3D();
  o.name = name;
  o.position.set(x, y, z);
  parent.add(o);
  return o;
}
function named(obj, name) {
  obj.name = name;
  return obj;
}

// Position locale (dans le repère de l'objet) d'un point monde (x, z) du manifeste.
export function worldToLocalXZ(entry, x, z) {
  const p = entry.position || [0, 0, 0];
  const ry = entry.rotationY || 0;
  const dx = x - p[0];
  const dz = z - p[2];
  const c = Math.cos(-ry);
  const s = Math.sin(-ry);
  return [dx * c + dz * s, -dx * s + dz * c];
}

// Coordonnées locales d'un point (u, v) de la carte (haut de la carte vers -z).
export function mapUvToLocal(u, v, size = [6, 4.4]) {
  return [(u - 0.5) * size[0], -(v - 0.5) * size[1]];
}

function generic(entry) {
  const g = new THREE.Group();
  const [l, h, p] = entry.footprint || [1, 1, 1];
  const ph = entry.placeholder || {};
  const color = ph.color || '#8a5530';
  const metal = /^#(b97a17|f2b636|c9d1da|8d96a3|4a4f58)$/i.test(color);
  const emissive = /^#(4fe3d0|7c3aed)$/i.test(color);
  const mat = placeholderMaterial(color, { metal, emissive });
  let mesh;
  if (ph.shape === 'cylinder') {
    mesh = bcyl(Math.min(l, p) / 2, h, mat, { bevel: Math.min(0.08, h * 0.2), seg: 28 });
  } else {
    mesh = rbox(l, h, p, mat, { r: Math.min(0.08, h * 0.3, l * 0.2, p * 0.2) });
  }
  mesh.position.y = h / 2;
  mesh.name = `${entry.id}_placeholder`;
  g.add(mesh);
  return g;
}

const builders = {
  table(entry) {
    const g = new THREE.Group();
    const b = entry.bounds || { x: [-15, 15], z: [-9, 8] };
    const W = b.x[1] - b.x[0];
    const D = b.z[1] - b.z[0];
    const cz = (b.z[0] + b.z[1]) / 2;
    const top = rbox(W, 1.2, D, FALLBACK.tableWood(), { r: 0.12, seg: 3, ppu: 0.5 });
    top.position.set((b.x[0] + b.x[1]) / 2, -0.6, cz);
    top.castShadow = false;
    g.add(named(top, 'table_top'));
    // Rebord biseauté en bois plus sombre.
    const rim = new THREE.Group();
    rim.name = 'table_rim';
    const M = FALLBACK.darkWood();
    const t = 0.7;
    const parts = [
      [W + t * 2, 1.5, t, 0, b.z[0] - t / 2],
      [W + t * 2, 1.5, t, 0, b.z[1] + t / 2],
      [t, 1.5, D, b.x[0] - t / 2, cz],
      [t, 1.5, D, b.x[1] + t / 2, cz],
    ];
    for (const [w, h, d, x, z] of parts) {
      const m = rbox(w, h, d, M, { r: 0.18, seg: 3, ppu: 0.5 });
      m.position.set(x, -0.6, z);
      m.castShadow = false;
      rim.add(m);
    }
    g.add(rim);
    return g;
  },

  candles(entry) {
    const g = new THREE.Group();
    const holder = new THREE.Group();
    holder.name = 'holder';
    const dish = bcyl(0.95, 0.12, FALLBACK.gold(), { bevel: 0.05, seg: 32 });
    dish.position.y = 0.06;
    dish.scale.z = 0.55;
    holder.add(dish);
    const bar = rbox(1.7, 0.1, 0.14, FALLBACK.gold(), { r: 0.04 });
    bar.position.y = 0.42;
    holder.add(bar);
    const stem = bcyl(0.08, 0.36, FALLBACK.gold(), { bevel: 0.02, seg: 12 });
    stem.position.y = 0.26;
    holder.add(stem);
    g.add(holder);
    const heights = [1.25, 1.75, 1.05];
    [-0.7, 0, 0.7].forEach((x, i) => {
      const cup = bcyl(0.2, 0.12, FALLBACK.gold(), { bevel: 0.03, seg: 16 });
      cup.position.set(x, 0.5, 0);
      holder.add(cup);
      const c = bcyl(0.15, heights[i], FALLBACK.candleWax(), { bevel: 0.05, seg: 18 });
      c.position.set(x, 0.56 + heights[i] / 2, 0);
      c.name = `candle_${i}`;
      g.add(c);
      const wick = bcyl(0.018, 0.1, FALLBACK.wick(), { bevel: 0.005, seg: 6 });
      wick.position.set(x, 0.56 + heights[i] + 0.04, 0);
      g.add(wick);
      empty(`flame_${i}`, x, 0.56 + heights[i] + 0.06, 0, g);
    });
    return g;
  },

  lantern(entry) {
    const g = new THREE.Group();
    const body = new THREE.Group();
    body.name = 'lantern_body';
    const iron = FALLBACK.darkIron();
    const base = rbox(0.95, 0.18, 0.95, iron, { r: 0.05 });
    base.position.y = 0.09;
    body.add(base);
    for (const [x, z] of [[-0.4, -0.4], [0.4, -0.4], [-0.4, 0.4], [0.4, 0.4]]) {
      const post = rbox(0.09, 1.3, 0.09, iron, { r: 0.02 });
      post.position.set(x, 0.83, z);
      body.add(post);
    }
    const roof = new THREE.Mesh(new THREE.ConeGeometry(0.7, 0.5, 4, 1), iron);
    roof.rotation.y = Math.PI / 4;
    roof.position.y = 1.72;
    roof.castShadow = true;
    body.add(roof);
    const glass = rbox(0.74, 1.2, 0.74, FALLBACK.glass(), { r: 0.03 });
    glass.position.y = 0.8;
    glass.castShadow = false;
    glass.userData.noCastShadow = true;
    body.add(glass);
    g.add(body);
    const handle = new THREE.Mesh(new THREE.TorusGeometry(0.28, 0.04, 8, 20, Math.PI), iron);
    handle.position.y = 1.95;
    handle.name = 'handle';
    g.add(handle);
    const door = new THREE.Group();
    door.name = 'door';
    door.position.set(-0.37, 0.8, 0.4);
    g.add(door);
    empty('flame', 0, 0.75, 0, g);
    const candle = bcyl(0.12, 0.4, FALLBACK.candleWax(), { bevel: 0.03, seg: 12 });
    candle.position.y = 0.38;
    g.add(candle);
    return g;
  },

  mushrooms(entry) {
    const g = new THREE.Group();
    const pot = new THREE.Mesh(new THREE.LatheGeometry([new THREE.Vector2(0, 0), new THREE.Vector2(0.45, 0), new THREE.Vector2(0.55, 0.25), new THREE.Vector2(0.5, 0.55), new THREE.Vector2(0.58, 0.62), new THREE.Vector2(0.5, 0.66), new THREE.Vector2(0, 0.6)], 24), placeholderMaterial('#9a4f2c'));
    pot.castShadow = pot.receiveShadow = true;
    pot.name = 'pot';
    g.add(pot);
    const caps = [['#4fe3d0', 0.12, 0.85, 0.05, 0.3], ['#b46cf2', -0.18, 0.7, -0.1, 0.24], ['#4fe3d0', 0.05, 0.6, 0.22, 0.16]];
    caps.forEach(([col, x, h, z, r], i) => {
      const m = new THREE.Group();
      m.name = `mushroom_${i}`;
      m.position.set(x, 0.6, z);
      const stem = bcyl(r * 0.28, h, placeholderMaterial('#e8dcc0'), { bevel: 0.02, seg: 10 });
      stem.position.y = h / 2;
      m.add(stem);
      const capMat = new THREE.MeshStandardMaterial({ color: new THREE.Color(col), emissive: new THREE.Color(col), emissiveIntensity: 1.6, roughness: 0.35 });
      const cap = new THREE.Mesh(new THREE.SphereGeometry(r, 20, 10, 0, Math.PI * 2, 0, Math.PI / 2), capMat);
      cap.position.y = h - 0.02;
      cap.scale.y = 0.7;
      cap.castShadow = true;
      m.add(cap);
      g.add(m);
    });
    empty('glow', 0, 1.5, 0, g);
    return g;
  },

  mug(entry) {
    const g = new THREE.Group();
    const body = new THREE.Group();
    body.name = 'mug_body';
    const wood = FALLBACK.chestWood();
    const c = bcyl(0.6, 1.55, wood, { bevel: 0.06, seg: 12 });
    c.position.y = 0.78;
    body.add(c);
    for (const y of [0.3, 1.25]) {
      const hoop = bcyl(0.63, 0.12, FALLBACK.iron(), { bevel: 0.03, seg: 24 });
      hoop.position.y = y;
      body.add(hoop);
    }
    const h1 = rbox(0.42, 0.16, 0.22, wood, { r: 0.05 });
    h1.position.set(0.78, 1.2, 0);
    const h2 = rbox(0.16, 0.9, 0.22, wood, { r: 0.05 });
    h2.position.set(0.95, 0.82, 0);
    const h3 = rbox(0.42, 0.16, 0.22, wood, { r: 0.05 });
    h3.position.set(0.78, 0.45, 0);
    body.add(h1, h2, h3);
    g.add(body);
    const foamGeo = new THREE.SphereGeometry(0.66, 24, 12, 0, Math.PI * 2, 0, Math.PI / 2);
    const pos = foamGeo.attributes.position;
    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i);
      const y = pos.getY(i);
      const z = pos.getZ(i);
      const n = 1 + 0.08 * Math.sin(x * 9) * Math.cos(z * 11) + 0.05 * Math.sin((x + z) * 17);
      pos.setXYZ(i, x * n, y * 0.55 * n, z * n);
    }
    foamGeo.computeVertexNormals();
    const foam = new THREE.Mesh(foamGeo, FALLBACK.foam());
    foam.castShadow = true;
    const foamNode = new THREE.Group();
    foamNode.name = 'foam';
    foamNode.position.y = 1.5;
    foamNode.add(foam);
    g.add(foamNode);
    return g;
  },

  potions(entry) {
    const g = new THREE.Group();
    const rack = rbox(2.4, 0.14, 0.8, FALLBACK.darkWood(), { r: 0.04 });
    rack.position.y = 0.07;
    rack.name = 'rack';
    g.add(rack);
    const bottle = new THREE.LatheGeometry([new THREE.Vector2(0, 0), new THREE.Vector2(0.28, 0), new THREE.Vector2(0.32, 0.12), new THREE.Vector2(0.3, 0.55), new THREE.Vector2(0.12, 0.8), new THREE.Vector2(0.1, 1.05), new THREE.Vector2(0.13, 1.1), new THREE.Vector2(0, 1.1)], 20);
    const liquid = new THREE.LatheGeometry([new THREE.Vector2(0, 0.03), new THREE.Vector2(0.25, 0.03), new THREE.Vector2(0.28, 0.14), new THREE.Vector2(0.26, 0.5), new THREE.Vector2(0, 0.5)], 18);
    [['red', '#c9302c', -0.75], ['blue', '#3b7bff', 0], ['violet', '#b46cf2', 0.75]].forEach(([n, col, x]) => {
      const p = new THREE.Group();
      p.name = `potion_${n}`;
      p.position.set(x, 0.14, 0);
      const glass = new THREE.Mesh(bottle, FALLBACK.glass());
      glass.userData.noCastShadow = true;
      p.add(glass);
      const lm = new THREE.MeshStandardMaterial({ color: new THREE.Color(col), emissive: new THREE.Color(col), emissiveIntensity: 1.3, roughness: 0.2 });
      const l = new THREE.Mesh(liquid, lm);
      l.name = `liquid_${n}`;
      p.add(l);
      const cork = bcyl(0.1, 0.16, placeholderMaterial('#8a5530'), { bevel: 0.02, seg: 10 });
      cork.position.y = 1.15;
      p.add(cork);
      g.add(p);
    });
    return g;
  },

  map(entry) {
    const g = new THREE.Group();
    const [l, , p] = entry.footprint || [6, 0.1, 4.4];
    const tex = cached('tex:map', () => toTexture(paintMap({ w: 1024, h: 752 }), { repeat: false }));
    const mat = new THREE.MeshStandardMaterial({ map: tex, roughness: 0.9 });
    const geo = new THREE.PlaneGeometry(l, p, 16, 12);
    const pos = geo.attributes.position;
    // Coins légèrement roulés.
    for (let i = 0; i < pos.count; i++) {
      const x = pos.getX(i) / (l / 2);
      const y = pos.getY(i) / (p / 2);
      const curl = Math.pow(Math.max(0, Math.abs(x) - 0.82) / 0.18, 2) * 0.12 + Math.pow(Math.max(0, Math.abs(y) - 0.85) / 0.15, 2) * 0.06;
      pos.setZ(i, curl + 0.02);
    }
    geo.computeVertexNormals();
    geo.rotateX(-Math.PI / 2);
    const sheet = new THREE.Mesh(geo, mat);
    sheet.name = 'map_sheet';
    sheet.receiveShadow = true;
    g.add(sheet);
    const weights = new THREE.Group();
    weights.name = 'map_weights';
    for (const [x, z] of [[-l / 2 + 0.4, -p / 2 + 0.4], [l / 2 - 0.45, p / 2 - 0.4]]) {
      const c = bcyl(0.21, 0.09, FALLBACK.gold(), { bevel: 0.03, seg: 24 });
      c.position.set(x, 0.08, z);
      weights.add(c);
    }
    g.add(weights);
    return g;
  },

  dice(entry) {
    const g = new THREE.Group();
    const atlas = cached('tex:dice', () => toTexture(paintDiceAtlas(), { repeat: false }));
    const mat = new THREE.MeshStandardMaterial({ map: atlas, roughness: 0.5 });
    const geo = rboxGeometry(0.5, 0.5, 0.5, { r: 0.08, seg: 3, ppu: 2 });
    // ppu 2 sur 0.5 → UV de 0 à 1 par face ; on range chaque face dans sa cellule de l'atlas.
    const uv = geo.attributes.uv;
    const per = uv.count / 6;
    for (let i = 0; i < uv.count; i++) {
      const f = Math.min(5, Math.floor(i / per));
      const cu = f % 3;
      const cv = Math.floor(f / 3);
      uv.setXY(i, (cu + THREE.MathUtils.clamp(uv.getX(i), 0, 1)) / 3, 1 - (cv + 1 - THREE.MathUtils.clamp(uv.getY(i), 0, 1)) / 2);
    }
    for (const n of ['die_a', 'die_b']) {
      const d = new THREE.Mesh(geo, mat);
      d.castShadow = d.receiveShadow = true;
      d.name = n;
      g.add(d);
    }
    const cup = new THREE.Group();
    cup.name = 'cup';
    const cupMesh = new THREE.Mesh(new THREE.LatheGeometry([new THREE.Vector2(0.3, 0), new THREE.Vector2(0.4, 0.9), new THREE.Vector2(0.36, 0.9), new THREE.Vector2(0.26, 0.04), new THREE.Vector2(0, 0.04), new THREE.Vector2(0, 0)], 20), FALLBACK.leather());
    cupMesh.material.side = THREE.DoubleSide;
    cupMesh.castShadow = cupMesh.receiveShadow = true;
    cupMesh.rotation.z = Math.PI / 2;
    cupMesh.position.x = 0.45;
    cup.add(cupMesh);
    g.add(cup);
    return g;
  },

  compass(entry) {
    const g = new THREE.Group();
    const body = bcyl(0.5, 0.22, FALLBACK.gold(), { bevel: 0.06, seg: 32 });
    body.position.y = 0.11;
    body.name = 'compass_body';
    g.add(body);
    const face = bcyl(0.4, 0.02, placeholderMaterial('#f1dfb4'), { bevel: 0.005, seg: 32 });
    face.position.y = 0.225;
    g.add(face);
    const needle = new THREE.Group();
    needle.name = 'needle';
    needle.position.y = 0.25;
    const red = rbox(0.06, 0.03, 0.34, placeholderMaterial('#a3271f'), { r: 0.01 });
    red.position.z = -0.17;
    const dark = rbox(0.06, 0.03, 0.34, placeholderMaterial('#2b2e34'), { r: 0.01 });
    dark.position.z = 0.17;
    needle.add(red, dark);
    g.add(needle);
    return g;
  },

  sword(entry) {
    const g = new THREE.Group();
    const s = new THREE.Group();
    s.name = 'sword';
    const blade = rbox(2.4, 0.06, 0.26, FALLBACK.iron(), { r: 0.025 });
    blade.position.set(1.25, 0.1, 0);
    const guard = rbox(0.16, 0.14, 0.8, FALLBACK.gold(), { r: 0.05 });
    guard.position.set(0, 0.1, 0);
    const grip = bcyl(0.07, 0.7, FALLBACK.leather(), { bevel: 0.02, seg: 10 });
    grip.rotation.z = Math.PI / 2;
    grip.position.set(-0.43, 0.1, 0);
    const pommel = new THREE.Mesh(new THREE.OctahedronGeometry(0.13, 0), FALLBACK.gold());
    pommel.position.set(-0.85, 0.1, 0);
    s.add(blade, guard, grip, pommel);
    s.position.x = -0.5;
    g.add(s);
    return g;
  },

  dagger(entry) {
    const g = new THREE.Group();
    const s = new THREE.Group();
    s.name = 'dagger';
    const blade = rbox(1.2, 0.05, 0.2, FALLBACK.iron(), { r: 0.02 });
    blade.position.set(0.65, 0.08, 0);
    const guard = rbox(0.1, 0.1, 0.5, FALLBACK.gold(), { r: 0.03 });
    guard.position.set(0, 0.08, 0);
    const grip = bcyl(0.05, 0.45, FALLBACK.leather(), { bevel: 0.015, seg: 10 });
    grip.rotation.z = Math.PI / 2;
    grip.position.set(-0.28, 0.08, 0);
    const gem = new THREE.Mesh(new THREE.OctahedronGeometry(0.09, 0), new THREE.MeshStandardMaterial({ color: '#a3271f', emissive: '#a3271f', emissiveIntensity: 0.8, roughness: 0.2, flatShading: true }));
    gem.position.set(-0.55, 0.08, 0);
    s.add(blade, guard, grip, gem);
    empty('tip', 1.27, 0.08, 0, s);
    g.add(s);
    return g;
  },

  key(entry) {
    const g = new THREE.Group();
    const k = new THREE.Group();
    k.name = 'key';
    const ring = new THREE.Mesh(new THREE.TorusGeometry(0.2, 0.06, 10, 24), FALLBACK.gold());
    ring.rotation.x = Math.PI / 2;
    ring.position.y = 0.07;
    ring.castShadow = true;
    const shaft = rbox(0.9, 0.08, 0.09, FALLBACK.gold(), { r: 0.03 });
    shaft.position.set(0.65, 0.07, 0);
    const bit1 = rbox(0.12, 0.08, 0.26, FALLBACK.gold(), { r: 0.02 });
    bit1.position.set(1.0, 0.07, 0.12);
    const bit2 = rbox(0.1, 0.08, 0.18, FALLBACK.gold(), { r: 0.02 });
    bit2.position.set(0.84, 0.07, 0.08);
    k.add(ring, shaft, bit1, bit2);
    empty('bit', 1.06, 0.07, 0, k);
    g.add(k);
    return g;
  },

  letter(entry) {
    const g = new THREE.Group();
    const body = rbox(1.8, 0.06, 1.2, FALLBACK.paper(), { r: 0.02, ppu: 0.6 });
    body.position.y = 0.03;
    body.name = 'letter_body';
    g.add(body);
    const seal = bcyl(0.2, 0.06, FALLBACK.wax(), { bevel: 0.025, seg: 18 });
    seal.position.y = 0.08;
    seal.name = 'wax_seal';
    g.add(seal);
    return g;
  },

  book(entry) {
    const g = new THREE.Group();
    const [l, h, p] = entry.footprint || [2.2, 0.55, 1.6];
    const back = rbox(l, 0.1, p, FALLBACK.leather(), { r: 0.04 });
    back.position.y = 0.05;
    back.name = 'cover_back';
    g.add(back);
    const pages = rbox(l - 0.16, h - 0.2, p - 0.12, FALLBACK.paper(), { r: 0.03, ppu: 0.5 });
    pages.position.set(0.04, h / 2, 0);
    pages.name = 'pages';
    g.add(pages);
    const front = new THREE.Group();
    front.name = 'cover_front';
    front.position.set(-l / 2, h - 0.05, 0);
    const cover = rbox(l, 0.1, p, FALLBACK.leather(), { r: 0.04 });
    cover.position.x = l / 2;
    front.add(cover);
    for (const [x, z] of [[0.15, -p / 2 + 0.15], [0.15, p / 2 - 0.15], [l - 0.15, -p / 2 + 0.15], [l - 0.15, p / 2 - 0.15]]) {
      const c = rbox(0.26, 0.04, 0.26, FALLBACK.gold(), { r: 0.015 });
      c.position.set(x, 0.06, z);
      front.add(c);
    }
    g.add(front);
    const ribbon = rbox(0.12, 0.02, 0.5, FALLBACK.wax(), { r: 0.005 });
    ribbon.position.set(0.5, 0.02, p / 2 + 0.2);
    ribbon.name = 'ribbon';
    g.add(ribbon);
    return g;
  },

  hourglass(entry) {
    const g = new THREE.Group();
    const frame = new THREE.Group();
    frame.name = 'frame';
    const wood = FALLBACK.darkWood();
    for (const y of [-0.82, 0.82]) {
      const d = rbox(0.9, 0.14, 0.9, wood, { r: 0.04 });
      d.position.y = y;
      frame.add(d);
    }
    for (let k = 0; k < 3; k++) {
      const a = (k / 3) * Math.PI * 2;
      const post = bcyl(0.05, 1.5, wood, { bevel: 0.015, seg: 8 });
      post.position.set(Math.cos(a) * 0.36, 0, Math.sin(a) * 0.36);
      frame.add(post);
    }
    g.add(frame);
    const glassGeo = new THREE.LatheGeometry([new THREE.Vector2(0.01, -0.75), new THREE.Vector2(0.3, -0.7), new THREE.Vector2(0.28, -0.3), new THREE.Vector2(0.05, 0), new THREE.Vector2(0.28, 0.3), new THREE.Vector2(0.3, 0.7), new THREE.Vector2(0.01, 0.75)], 20);
    const glass = new THREE.Mesh(glassGeo, FALLBACK.glass());
    glass.name = 'glass';
    g.add(glass);
    const sandMat = placeholderMaterial('#e3b86a');
    const top = new THREE.Group();
    top.name = 'sand_top';
    const tm = new THREE.Mesh(new THREE.ConeGeometry(0.24, 0.4, 18), sandMat);
    tm.rotation.x = Math.PI;
    tm.position.y = 0.2;
    top.add(tm);
    top.position.y = 0.05;
    g.add(top);
    const bottom = new THREE.Group();
    bottom.name = 'sand_bottom';
    const bm = new THREE.Mesh(new THREE.ConeGeometry(0.26, 0.25, 18), sandMat);
    bm.position.y = 0.125;
    bottom.add(bm);
    bottom.position.y = -0.72;
    bottom.scale.y = 0.6;
    g.add(bottom);
    return g;
  },

  pawns(entry) {
    const g = new THREE.Group();
    const red = placeholderMaterial('#8e1f2a');
    const blue = placeholderMaterial('#1c2547');
    const base = (mat) => {
      const b = bcyl(0.22, 0.1, mat, { bevel: 0.03, seg: 18 });
      b.position.y = 0.05;
      return b;
    };
    const knight = new THREE.Group();
    knight.name = 'pawn_knight';
    knight.add(base(red));
    const kb = bcyl(0.14, 0.45, red, { bevel: 0.04, seg: 14 });
    kb.position.y = 0.32;
    const kh = rbox(0.22, 0.22, 0.32, red, { r: 0.05 });
    kh.position.set(0, 0.62, 0.04);
    knight.add(kb, kh);
    const tower = new THREE.Group();
    tower.name = 'pawn_tower';
    tower.add(base(blue));
    const tb = bcyl(0.16, 0.6, blue, { bevel: 0.04, seg: 14 });
    tb.position.y = 0.4;
    tower.add(tb);
    const flag = (name, mat) => {
      const f = new THREE.Group();
      f.name = name;
      f.add(base(mat));
      const pole = bcyl(0.025, 0.8, FALLBACK.gold(), { bevel: 0.01, seg: 8 });
      pole.position.y = 0.45;
      const cloth = rbox(0.34, 0.22, 0.03, mat, { r: 0.01 });
      cloth.position.set(0.18, 0.7, 0);
      f.add(pole, cloth);
      return f;
    };
    g.add(knight, tower, flag('pawn_banner_red', red), flag('pawn_banner_blue', blue));
    return g;
  },

  scrolls(entry) {
    const g = new THREE.Group();
    [[0, 0.2, -0.25, 1.9], [0.1, 0.2, 0.2, 1.7], [-0.05, 0.52, 0, 1.8]].forEach(([x, y, z, len], i) => {
      const s = new THREE.Group();
      s.name = `scroll_${i + 1}`;
      s.position.set(x, y, z);
      const c = bcyl(0.2, len, FALLBACK.paper(), { bevel: 0.04, seg: 18 });
      c.rotation.z = Math.PI / 2;
      s.add(c);
      g.add(s);
    });
    const ribbon = bcyl(0.36, 0.14, FALLBACK.wax(), { bevel: 0.02, seg: 18 });
    ribbon.rotation.z = Math.PI / 2;
    ribbon.position.y = 0.32;
    ribbon.scale.set(1, 1, 1.4);
    ribbon.name = 'ribbon';
    g.add(ribbon);
    return g;
  },

  purse(entry) {
    const g = new THREE.Group();
    const body = new THREE.Mesh(new THREE.SphereGeometry(0.55, 24, 16), FALLBACK.leather());
    body.scale.set(1, 0.8, 0.95);
    body.position.y = 0.42;
    body.castShadow = body.receiveShadow = true;
    body.name = 'purse_body';
    g.add(body);
    const tie = new THREE.Mesh(new THREE.TorusGeometry(0.2, 0.04, 8, 20), placeholderMaterial('#c9a46a'));
    tie.rotation.x = Math.PI / 2;
    tie.position.y = 0.86;
    tie.name = 'purse_tie';
    g.add(tie);
    const neck = bcyl(0.2, 0.22, FALLBACK.leather(), { bevel: 0.05, seg: 14 });
    neck.position.y = 0.95;
    g.add(neck);
    return g;
  },

  shield(entry) {
    const g = new THREE.Group();
    const stand = rbox(1.2, 0.16, 0.6, FALLBACK.darkWood(), { r: 0.05 });
    stand.position.y = 0.08;
    stand.name = 'shield_stand';
    g.add(stand);
    const sh = new THREE.Group();
    sh.name = 'shield';
    sh.position.y = 1.25;
    sh.rotation.x = -0.12;
    const plate = rbox(1.6, 2.0, 0.16, placeholderMaterial('#8e1f2a'), { r: 0.07 });
    const band = rbox(0.3, 2.04, 0.2, FALLBACK.gold(), { r: 0.04 });
    const band2 = rbox(1.64, 0.3, 0.2, FALLBACK.gold(), { r: 0.04 });
    band2.position.y = 0.25;
    sh.add(plate, band, band2);
    g.add(sh);
    return g;
  },
};

// Construit le placeholder d'une entrée. Retourne null pour shape 'none' (rien à afficher).
export function buildPlaceholder(entry) {
  const ph = entry.placeholder || {};
  if (ph.shape === 'none') return null;
  const b = builders[entry.id];
  const g = b ? b(entry) : generic(entry);
  g.name = `${entry.id}_content`;
  g.userData.placeholder = true;
  batchStatic(g);
  return g;
}

// Fusionne, sous chaque nœud, les meshes anonymes qui partagent un matériau (un draw call par
// matériau et par nœud). Les meshes nommés restent séparés : ce sont les points d'animation.
function batchStatic(root) {
  const nodes = [];
  root.traverse((o) => nodes.push(o));
  for (const node of nodes) {
    const groups = new Map();
    for (const c of node.children) {
      if (!c.isMesh || c.isInstancedMesh || c.name || c.children.length || Array.isArray(c.material)) continue;
      const key = `${c.material.uuid}|${c.castShadow && !c.userData.noCastShadow}|${c.receiveShadow}|${c.renderOrder}`;
      if (!groups.has(key)) groups.set(key, []);
      groups.get(key).push(c);
    }
    for (const list of groups.values()) {
      if (list.length < 2) continue;
      const geos = list.map((m) => {
        m.updateMatrix();
        let geo = m.geometry.index ? m.geometry.toNonIndexed() : m.geometry.clone();
        for (const name of Object.keys(geo.attributes)) if (!['position', 'normal', 'uv'].includes(name)) geo.deleteAttribute(name);
        if (!geo.attributes.uv) geo.setAttribute('uv', new THREE.Float32BufferAttribute(new Float32Array(geo.attributes.position.count * 2), 2));
        if (!geo.attributes.normal) geo.computeVertexNormals();
        geo.morphAttributes = {};
        return geo.applyMatrix4(m.matrix);
      });
      const merged = mergeGeometries(geos, false);
      geos.forEach((g) => g.dispose());
      if (!merged) continue;
      const first = list[0];
      const mesh = new THREE.Mesh(merged, first.material);
      mesh.castShadow = first.castShadow;
      mesh.receiveShadow = first.receiveShadow;
      mesh.renderOrder = first.renderOrder;
      Object.assign(mesh.userData, first.userData);
      for (const m of list) node.remove(m);
      node.add(mesh);
    }
  }
}

export { bevelCylinderGeometry };
