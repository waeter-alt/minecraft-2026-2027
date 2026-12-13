// Matériaux : liseré de contre-jour (rim/Fresnel) injecté par onBeforeCompile, surbrillance au survol,
// matériaux peints de repli, géométries biseautées (DESIGN §1.3).
import * as THREE from 'three';
import { RoundedBoxGeometry } from 'three/addons/geometries/RoundedBoxGeometry.js';
import { PAL, paintPlanks, paintMetal, paintVelvet, paintParchment, toTexture, cached } from './textures.js';

export const RIM_REST = { color: new THREE.Color('#ffb35c'), strength: 0.12 };
export const RIM_HOVER = { color: new THREE.Color('#ffd86b'), strength: 0.9 };

// Uniformes de rim partagés par tous les matériaux d'un même objet.
export function createRimUniforms() {
  return {
    uRimColor: { value: RIM_REST.color.clone() },
    uRimStrength: { value: RIM_REST.strength },
  };
}

// `this` = le matériau ; ses uniformes de rim sont dans userData.rim.
function rimOnBeforeCompile(shader) {
  const rim = this.userData.rim;
  if (!rim) return;
  shader.uniforms.uRimColor = rim.uRimColor;
  shader.uniforms.uRimStrength = rim.uRimStrength;
  shader.fragmentShader = shader.fragmentShader
    .replace('#include <common>', '#include <common>\nuniform vec3 uRimColor;\nuniform float uRimStrength;')
    .replace(
      '#include <emissivemap_fragment>',
      `#include <emissivemap_fragment>
      {
        float rimF = 1.0 - saturate(dot(normal, normalize(vViewPosition)));
        totalEmissiveRadiance += uRimColor * uRimStrength * rimF * rimF * rimF;
      }`,
    );
}

// Carte d'environnement (RoomEnvironment PMREM). Posée matériau par matériau et non via
// scene.environment : avec scene.environment, Three r170 ignore envMapIntensity du matériau.
let ENV = null;
export function setEnvironment(tex) {
  ENV = tex;
}

export function isRimable(m) {
  return m && (m.isMeshStandardMaterial || m.isMeshPhysicalMaterial);
}

// Pose le rim sur un matériau (une seule fois ; l'objet propriétaire fournit les uniformes).
export function attachRim(material, rimUniforms) {
  if (!isRimable(material)) return;
  material.userData.rim = rimUniforms;
  if (material.onBeforeCompile !== rimOnBeforeCompile) {
    material.onBeforeCompile = rimOnBeforeCompile;
    material.needsUpdate = true;
  }
}

// Passe tous les matériaux d'un objet au rim, règle l'environnement et lisse les textures.
// Les matériaux partagés avec un autre objet sont clonés pour que le survol reste individuel.
export function prepareObject(root, rimUniforms, { shadows = true, owner = null } = {}) {
  root.traverse((o) => {
    if (!o.isMesh) return;
    if (shadows) {
      o.castShadow = o.userData.noCastShadow ? false : true;
      o.receiveShadow = true;
    }
    const mats = Array.isArray(o.material) ? o.material : [o.material];
    const out = mats.map((m) => {
      if (!m) return m;
      let mm = m;
      if (owner && m.userData.owner && m.userData.owner !== owner) mm = m.clone();
      mm.userData.owner = owner;
      smoothTextures(mm);
      if (isRimable(mm)) {
        if (ENV && !mm.envMap) {
          mm.envMap = ENV;
          mm.envMapIntensity = mm.metalness > 0.5 ? 0.5 : 0.15;
          mm.needsUpdate = true;
        }
        attachRim(mm, rimUniforms);
      }
      return mm;
    });
    o.material = Array.isArray(o.material) ? out : out[0];
  });
}

// Aucune texture en NearestFilter (DESIGN §1.1).
export function smoothTextures(m) {
  for (const key of ['map', 'emissiveMap', 'roughnessMap', 'metalnessMap', 'normalMap', 'aoMap', 'alphaMap']) {
    const t = m[key];
    if (!t) continue;
    if (t.magFilter !== THREE.LinearFilter || t.minFilter === THREE.NearestFilter || t.minFilter === THREE.NearestMipmapNearestFilter || t.minFilter === THREE.NearestMipmapLinearFilter) {
      t.magFilter = THREE.LinearFilter;
      t.minFilter = THREE.LinearMipmapLinearFilter;
      t.generateMipmaps = true;
      t.needsUpdate = true;
    }
    t.anisotropy = Math.max(t.anisotropy, 8);
  }
}

// Fondu d'apparition (assets non critiques) : passe les matériaux en transparent le temps du fondu.
export function startFade(root) {
  const mats = [];
  root.traverse((o) => {
    if (!o.isMesh) return;
    for (const m of Array.isArray(o.material) ? o.material : [o.material]) {
      if (!m || mats.some((e) => e.m === m)) continue;
      mats.push({ m, transparent: m.transparent, opacity: m.opacity, depthWrite: m.depthWrite });
      m.transparent = true;
      m.opacity = 0;
      m.needsUpdate = true;
    }
  });
  return {
    set(k) {
      for (const e of mats) e.m.opacity = e.opacity * k;
    },
    end() {
      for (const e of mats) {
        e.m.opacity = e.opacity;
        e.m.transparent = e.transparent;
        e.m.depthWrite = e.depthWrite;
        e.m.needsUpdate = true;
      }
    },
  };
}

/* ---------- Géométries ---------- */

// Pavé biseauté dont les UV suivent la taille réelle (ppu = répétitions de texture par bloc).
export function rboxGeometry(w, h, d, { r = 0.05, seg = 2, ppu = 1 } = {}) {
  const radius = Math.min(r, w / 2 - 1e-3, h / 2 - 1e-3, d / 2 - 1e-3);
  const g = new RoundedBoxGeometry(w, h, d, seg, Math.max(radius, 0.001));
  const uv = g.attributes.uv;
  const per = uv.count / 6;
  const dims = [[d, h], [d, h], [w, d], [w, d], [w, h], [w, h]];
  for (let i = 0; i < uv.count; i++) {
    const f = Math.min(5, Math.floor(i / per));
    uv.setXY(i, uv.getX(i) * dims[f][0] * ppu, uv.getY(i) * dims[f][1] * ppu);
  }
  return g;
}

export function rbox(w, h, d, material, opts = {}) {
  const m = new THREE.Mesh(rboxGeometry(w, h, d, opts), material);
  m.castShadow = true;
  m.receiveShadow = true;
  return m;
}

// Cylindre biseauté (profil tourné), axe Y, centré.
export function bevelCylinderGeometry(r, h, { bevel = 0.03, seg = 24 } = {}) {
  const b = Math.min(bevel, r * 0.4, h * 0.4);
  const pts = [
    new THREE.Vector2(0, -h / 2),
    new THREE.Vector2(r - b, -h / 2),
    new THREE.Vector2(r - b * 0.3, -h / 2 + b * 0.3),
    new THREE.Vector2(r, -h / 2 + b),
    new THREE.Vector2(r, h / 2 - b),
    new THREE.Vector2(r - b * 0.3, h / 2 - b * 0.3),
    new THREE.Vector2(r - b, h / 2),
    new THREE.Vector2(0, h / 2),
  ];
  const g = new THREE.LatheGeometry(pts, seg);
  g.computeVertexNormals();
  return g;
}

export function bcyl(r, h, material, opts) {
  const m = new THREE.Mesh(bevelCylinderGeometry(r, h, opts), material);
  m.castShadow = true;
  m.receiveShadow = true;
  return m;
}

/* ---------- Matériaux peints de repli ---------- */

function std(opts) {
  return new THREE.MeshStandardMaterial(opts);
}

export const FALLBACK = {
  tableWood: () => cached('m:tableWood', () => std({ map: toTexture(paintPlanks({ size: 512, boards: 4, ramp: PAL.table, seed: 21 })), roughness: 0.75 })),
  chestWood: () => cached('m:chestWood', () => std({ map: toTexture(paintPlanks({ size: 512, boards: 4, ramp: PAL.chestWood, seed: 22 })), roughness: 0.72 })),
  darkWood: () => cached('m:darkWood', () => std({ map: toTexture(paintPlanks({ size: 256, boards: 4, ramp: ['#1c0e06', '#2a160b', '#4a2a16', '#6b3f22', '#8a5530'], seed: 23 })), roughness: 0.8 })),
  gold: () => cached('m:gold', () => std({ map: toTexture(paintMetal({ ramp: PAL.gold, seed: 31 })), roughness: 0.32, metalness: 0.85, emissive: new THREE.Color('#3a2400'), emissiveIntensity: 0.3 })),
  iron: () => cached('m:iron', () => std({ map: toTexture(paintMetal({ ramp: PAL.iron, seed: 32, hammered: true })), roughness: 0.45, metalness: 0.7, color: new THREE.Color('#9aa0a8') })),
  darkIron: () => cached('m:darkIron', () => std({ map: toTexture(paintMetal({ ramp: ['#141519', '#22252b', '#3a3e46', '#5c626c', '#8d96a3'], seed: 33, hammered: true })), roughness: 0.5, metalness: 0.7 })),
  velvet: () => cached('m:velvet', () => std({ map: toTexture(paintVelvet({ seed: 34 })), roughness: 0.95 })),
  paper: () => cached('m:paper', () => std({ map: toTexture(paintParchment({ w: 256, h: 256, seed: 35 })), roughness: 0.9 })),
  wax: () => cached('m:wax', () => std({ color: new THREE.Color(PAL.wax[2]), roughness: 0.45 })),
  candleWax: () => cached('m:candleWax', () => std({ color: new THREE.Color('#efe2c2'), roughness: 0.55, emissive: new THREE.Color('#ff9a40'), emissiveIntensity: 0.06 })),
  wick: () => cached('m:wick', () => std({ color: new THREE.Color('#1a1410'), roughness: 1 })),
  leather: () => cached('m:leather', () => std({ color: new THREE.Color('#6a3218'), roughness: 0.7 })),
  bone: () => cached('m:bone', () => std({ color: new THREE.Color('#efe7d4'), roughness: 0.55 })),
  glass: () => cached('m:glass', () => std({ color: new THREE.Color('#ffe2b0'), roughness: 0.1, transparent: true, opacity: 0.35, depthWrite: false })),
  foam: () => cached('m:foam', () => std({ color: new THREE.Color('#fff6e0'), roughness: 0.85 })),
};

// Matériau générique de placeholder : couleur de palette, légèrement « peinte » par un bruit doux.
export function placeholderMaterial(hex, { metal = false, emissive = false } = {}) {
  const color = new THREE.Color(hex);
  const opts = { color, roughness: metal ? 0.35 : 0.72, metalness: metal ? 0.8 : 0 };
  if (emissive) {
    opts.emissive = color.clone();
    opts.emissiveIntensity = 1.6;
  }
  return std(opts);
}
