// Textures peintes en code (canvas 2D), lissées : servent au coffre de repli et aux placeholders.
// Plus de pixel 16×16 : dégradés, veinure, arêtes éclaircies, creux assombris (DESIGN §1.1).
import * as THREE from 'three';
import { drawCityPlan } from './city-plan.js';

export const PAL = {
  night: ['#0d0704', '#140a06', '#1e0f08'],
  table: ['#2a160b', '#3e2213', '#6b3f22', '#8a5530', '#b9773f'],
  chestWood: ['#4a2812', '#7a4520', '#c07a3a', '#d9964f', '#f0b96e'],
  gold: ['#6e430b', '#b97a17', '#f2b636', '#ffd86b', '#fff3c4'],
  iron: ['#2b2e34', '#4a4f58', '#8d96a3', '#c9d1da', '#eef3f8'],
  velvet: ['#2e0810', '#4d0f18', '#8e1f2a', '#b8343e'],
  wax: ['#4e120d', '#7a1c15', '#a3271f', '#c9473c'],
  paper: ['#8a5a2b', '#c9a46a', '#e3c58d', '#f1dfb4', '#fbf1d6'],
  ink: ['#1f1208', '#3b2412', '#5a3a1c'],
  arcane: ['#3b1670', '#7c3aed', '#b46cf2', '#d9b3ff', '#f3e6ff'],
  fey: ['#0e4f4a', '#1f9e90', '#4fe3d0', '#a8fff2'],
  emerald: ['#0b3a1c', '#17562c', '#2f8f4e', '#5fcf7c', '#c9ffd8'],
  candle: '#ffb35c',
  hearth: '#ff7a2e',
  moon: '#7f9fff',
};

export function rng(seed) {
  let s = seed | 0;
  return () => {
    s = (s + 0x6d2b79f5) | 0;
    let t = Math.imul(s ^ (s >>> 15), 1 | s);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

export function makeCanvas(w, h) {
  const c = document.createElement('canvas');
  c.width = w;
  c.height = h;
  return c;
}

export function toTexture(canvas, { repeat = true, srgb = true } = {}) {
  const t = new THREE.CanvasTexture(canvas);
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  t.magFilter = THREE.LinearFilter;
  t.minFilter = THREE.LinearMipmapLinearFilter;
  t.generateMipmaps = true;
  t.anisotropy = 8;
  if (repeat) t.wrapS = t.wrapT = THREE.RepeatWrapping;
  return t;
}

function hexToRgb(hex) {
  const n = parseInt(hex.slice(1), 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}
export function mixHex(a, b, t) {
  const A = hexToRgb(a);
  const B = hexToRgb(b);
  const c = A.map((v, i) => Math.round(v + (B[i] - v) * t));
  return `rgb(${c[0]},${c[1]},${c[2]})`;
}
function rgba(hex, a) {
  const [r, g, b] = hexToRgb(hex);
  return `rgba(${r},${g},${b},${a})`;
}

// Tache douce (pinceau rond) : base de toute la « peinture ».
function blob(g, x, y, r, hex, a) {
  const grd = g.createRadialGradient(x, y, 0, x, y, r);
  grd.addColorStop(0, rgba(hex, a));
  grd.addColorStop(1, rgba(hex, 0));
  g.fillStyle = grd;
  g.fillRect(x - r, y - r, r * 2, r * 2);
}
// Même tache répétée aux bords pour une texture qui se raccorde.
function blobWrap(g, x, y, r, hex, a, size) {
  for (const dx of [-size, 0, size]) for (const dy of [-size, 0, size]) {
    if (x + dx + r < 0 || x + dx - r > size || y + dy + r < 0 || y + dy - r > size) continue;
    blob(g, x + dx, y + dy, r, hex, a);
  }
}

/* ---------- Bois en planches (4 planches par bloc, comme Minecraft) ---------- */
export function paintPlanks({ size = 512, boards = 4, ramp = PAL.table, seed = 1, joints = true } = {}) {
  const R = rng(seed);
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  const [deep, shadow, base, light, glint] = ramp;
  const bh = size / boards;
  for (let b = 0; b < boards; b++) {
    const y0 = b * bh;
    // Teinte propre à chaque planche, k ∈ [-1, 1] : vers l'ombre ou vers la lumière.
    const k = (R() - 0.5) * 0.7;
    const shade = (v) => (v >= 0 ? mixHex(base, light, Math.min(1, v)) : mixHex(base, shadow, Math.min(1, -v)));
    // Corps de la planche : léger dégradé vertical (lumière « du haut » intégrée).
    const grd = g.createLinearGradient(0, y0, 0, y0 + bh);
    grd.addColorStop(0, shade(k + 0.3));
    grd.addColorStop(0.5, shade(k));
    grd.addColorStop(1, shade(k - 0.45));
    g.fillStyle = grd;
    g.fillRect(0, y0, size, bh);
    // Veinure : lignes ondulées, périodiques en x pour raccorder la texture.
    const lines = 26;
    for (let k = 0; k < lines; k++) {
      const yy = y0 + 4 + R() * (bh - 8);
      const amp = 1 + R() * 3;
      const per = 1 + Math.floor(R() * 3);
      const ph = R() * Math.PI * 2;
      g.strokeStyle = R() < 0.6 ? rgba(shadow, 0.10 + R() * 0.18) : rgba(light, 0.08 + R() * 0.12);
      g.lineWidth = 0.6 + R() * 1.6;
      g.beginPath();
      for (let x = 0; x <= size; x += 8) {
        const y = yy + Math.sin((x / size) * Math.PI * 2 * per + ph) * amp;
        if (x === 0) g.moveTo(x, y); else g.lineTo(x, y);
      }
      g.stroke();
    }
    // Nœud (pas sur toutes les planches).
    if (R() < 0.55) {
      const kx = 30 + R() * (size - 60);
      const ky = y0 + bh * (0.3 + R() * 0.4);
      for (let r = 4; r > 0; r--) {
        g.strokeStyle = rgba(r === 1 ? deep : shadow, 0.25 + 0.12 * (4 - r));
        g.lineWidth = 1.2;
        g.beginPath();
        g.ellipse(kx, ky, r * 5, r * 1.8, 0, 0, Math.PI * 2);
        g.stroke();
      }
      blob(g, kx, ky, 7, deep, 0.6);
    }
    // Usure : taches sombres et claires.
    for (let k = 0; k < 10; k++) blob(g, R() * size, y0 + R() * bh, 8 + R() * 20, R() < 0.5 ? shadow : light, 0.10);
    // Joint en creux + arête éclaircie au-dessus.
    g.fillStyle = rgba(deep, 0.95);
    g.fillRect(0, y0 + bh - 2.5, size, 2.5);
    g.fillStyle = rgba(deep, 0.35);
    g.fillRect(0, y0 + bh - 5, size, 2.5);
    g.fillStyle = rgba(glint, 0.35);
    g.fillRect(0, y0, size, 1.5);
    // Bout de planche (joint vertical) avec ses deux arêtes.
    if (joints) {
      const jx = Math.floor(R() * size);
      g.fillStyle = rgba(deep, 0.9);
      g.fillRect(jx, y0, 2.5, bh - 2);
      g.fillStyle = rgba(glint, 0.3);
      g.fillRect(jx + 2.5, y0, 1.5, bh - 2);
      g.fillStyle = rgba(deep, 0.3);
      g.fillRect(jx - 3, y0, 3, bh - 2);
    }
  }
  return c;
}

/* ---------- Métaux ---------- */
export function paintMetal({ size = 256, ramp = PAL.gold, seed = 3, hammered = false } = {}) {
  const R = rng(seed);
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  const [deep, shadow, base, light, glint] = ramp;
  g.fillStyle = base;
  g.fillRect(0, 0, size, size);
  for (let k = 0; k < 40; k++) blobWrap(g, R() * size, R() * size, 10 + R() * 40, R() < 0.5 ? shadow : light, 0.18, size);
  if (hammered) for (let k = 0; k < 60; k++) blobWrap(g, R() * size, R() * size, 4 + R() * 8, R() < 0.5 ? deep : glint, 0.12, size);
  // Brossé horizontal.
  for (let k = 0; k < 90; k++) {
    const y = R() * size;
    g.strokeStyle = rgba(R() < 0.5 ? light : shadow, 0.08 + R() * 0.1);
    g.lineWidth = 0.5 + R();
    g.beginPath();
    g.moveTo(0, y);
    g.lineTo(size, y + (R() - 0.5) * 3);
    g.stroke();
  }
  // Rayures fines et reflets.
  for (let k = 0; k < 14; k++) {
    const x = R() * size;
    const y = R() * size;
    g.strokeStyle = rgba(glint, 0.25);
    g.lineWidth = 0.7;
    g.beginPath();
    g.moveTo(x, y);
    g.lineTo(x + (R() - 0.5) * 40, y + (R() - 0.5) * 12);
    g.stroke();
  }
  for (let k = 0; k < 8; k++) blobWrap(g, R() * size, R() * size, 3 + R() * 5, glint, 0.5, size);
  return c;
}

/* ---------- Velours ---------- */
export function paintVelvet({ size = 256, seed = 5 } = {}) {
  const R = rng(seed);
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  const [deep, shadow, base, light] = PAL.velvet;
  g.fillStyle = base;
  g.fillRect(0, 0, size, size);
  // Plis : bandes douces.
  for (let k = 0; k < 7; k++) {
    const x = (k / 7) * size + R() * 20;
    const grd = g.createLinearGradient(x - 24, 0, x + 24, 0);
    grd.addColorStop(0, rgba(shadow, 0));
    grd.addColorStop(0.45, rgba(light, 0.35));
    grd.addColorStop(0.55, rgba(deep, 0.35));
    grd.addColorStop(1, rgba(shadow, 0));
    g.fillStyle = grd;
    g.fillRect(x - 24, 0, 48, size);
  }
  for (let k = 0; k < 80; k++) blobWrap(g, R() * size, R() * size, 2 + R() * 10, R() < 0.5 ? deep : light, 0.12, size);
  return c;
}

/* ---------- Parchemin ---------- */
export function paintParchment({ w = 512, h = 512, seed = 7, burnt = false } = {}) {
  const R = rng(seed);
  const c = makeCanvas(w, h);
  const g = c.getContext('2d');
  const [burn, shadow, base, light, glint] = PAL.paper;
  g.fillStyle = base;
  g.fillRect(0, 0, w, h);
  for (let k = 0; k < 60; k++) blob(g, R() * w, R() * h, 20 + R() * 70, R() < 0.5 ? light : shadow, 0.16);
  for (let k = 0; k < 14; k++) blob(g, R() * w, R() * h, 6 + R() * 26, shadow, 0.22);
  // Fibres.
  for (let k = 0; k < 260; k++) {
    const x = R() * w;
    const y = R() * h;
    const a = R() * Math.PI;
    const l = 3 + R() * 10;
    g.strokeStyle = rgba(R() < 0.6 ? shadow : glint, 0.18);
    g.lineWidth = 0.6;
    g.beginPath();
    g.moveTo(x, y);
    g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l);
    g.stroke();
  }
  if (burnt) {
    const grd = g.createRadialGradient(w / 2, h / 2, Math.min(w, h) * 0.3, w / 2, h / 2, Math.max(w, h) * 0.62);
    grd.addColorStop(0, rgba(burn, 0));
    grd.addColorStop(0.75, rgba(burn, 0.35));
    grd.addColorStop(1, rgba('#3a2010', 0.9));
    g.fillStyle = grd;
    g.fillRect(0, 0, w, h);
  }
  return c;
}

/* ---------- Plan de la Cité impériale (repli de la texture peinte de map.glb) ---------- */
export function paintMap({ w = 1024, h = 768, seed = 11 } = {}) {
  const c = paintParchment({ w, h, seed, burnt: true });
  const g = c.getContext('2d');
  drawCityPlan(g, w, h);
  // Rose des vents en bas à gauche, comme sur le plan peint.
  const cx = w * 0.085;
  const cy = h * 0.86;
  const r = w * 0.05;
  g.fillStyle = 'rgba(241,223,180,.85)';
  g.beginPath();
  g.arc(cx, cy, r * 1.08, 0, Math.PI * 2);
  g.fill();
  g.fillStyle = PAL.wax[2];
  for (let k = 0; k < 4; k++) {
    const a = (k * Math.PI) / 2;
    g.beginPath();
    g.moveTo(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
    g.lineTo(cx + Math.cos(a + 0.4) * r * 0.22, cy + Math.sin(a + 0.4) * r * 0.22);
    g.lineTo(cx + Math.cos(a - 0.4) * r * 0.22, cy + Math.sin(a - 0.4) * r * 0.22);
    g.closePath();
    g.fill();
  }
  g.strokeStyle = PAL.ink[1];
  g.lineWidth = 2;
  g.beginPath();
  g.arc(cx, cy, r * 1.08, 0, Math.PI * 2);
  g.stroke();
  return c;
}

/* ---------- Faces de dés en os, atlas 3×2 ---------- */
// Cellules : 0:+x(3) 1:-x(4) 2:+y(1) 3:-y(6) 4:+z(2) 5:-z(5)
export const DICE_FACE_OF_SIDE = [3, 4, 1, 6, 2, 5];
export function paintDiceAtlas({ cell = 128 } = {}) {
  const c = makeCanvas(cell * 3, cell * 2);
  const g = c.getContext('2d');
  const pips = {
    1: [[0.5, 0.5]],
    2: [[0.27, 0.27], [0.73, 0.73]],
    3: [[0.25, 0.25], [0.5, 0.5], [0.75, 0.75]],
    4: [[0.27, 0.27], [0.73, 0.27], [0.27, 0.73], [0.73, 0.73]],
    5: [[0.25, 0.25], [0.75, 0.25], [0.5, 0.5], [0.25, 0.75], [0.75, 0.75]],
    6: [[0.27, 0.22], [0.73, 0.22], [0.27, 0.5], [0.73, 0.5], [0.27, 0.78], [0.73, 0.78]],
  };
  DICE_FACE_OF_SIDE.forEach((n, i) => {
    const ox = (i % 3) * cell;
    const oy = Math.floor(i / 3) * cell;
    const grd = g.createRadialGradient(ox + cell * 0.4, oy + cell * 0.35, 4, ox + cell / 2, oy + cell / 2, cell * 0.75);
    grd.addColorStop(0, '#fbf6ea');
    grd.addColorStop(0.7, '#eadfc6');
    grd.addColorStop(1, '#c9b892');
    g.fillStyle = grd;
    g.fillRect(ox, oy, cell, cell);
    for (const [px, py] of pips[n]) {
      const r = n === 1 ? cell * 0.11 : cell * 0.075;
      const x = ox + px * cell;
      const y = oy + py * cell;
      const pg = g.createRadialGradient(x - r * 0.3, y - r * 0.3, 0, x, y, r);
      pg.addColorStop(0, n === 1 ? '#6c1a14' : '#1a0f08');
      pg.addColorStop(0.8, n === 1 ? '#a3271f' : '#3b2412');
      pg.addColorStop(1, 'rgba(120,90,60,0.6)');
      g.fillStyle = pg;
      g.beginPath();
      g.arc(x, y, r, 0, Math.PI * 2);
      g.fill();
    }
  });
  return c;
}

/* ---------- Runes du sceau (carte émissive, noir = éteint) ---------- */
export function paintRunes({ size = 512, seed = 13 } = {}) {
  const R = rng(seed);
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  g.fillStyle = '#000';
  g.fillRect(0, 0, size, size);
  const cx = size / 2;
  const cy = size / 2;
  g.lineCap = 'round';
  g.shadowColor = '#ffffff';
  g.shadowBlur = 6;
  g.strokeStyle = '#ffffff';
  // Anneau extérieur et anneau intérieur.
  g.lineWidth = 5;
  g.beginPath();
  g.arc(cx, cy, size * 0.45, 0, Math.PI * 2);
  g.stroke();
  g.lineWidth = 3;
  g.beginPath();
  g.arc(cx, cy, size * 0.3, 0, Math.PI * 2);
  g.stroke();
  // Glyphes entre les deux anneaux.
  const n = 14;
  for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2;
    const r = size * 0.375;
    g.save();
    g.translate(cx + Math.cos(a) * r, cy + Math.sin(a) * r);
    g.rotate(a + Math.PI / 2);
    g.lineWidth = 4;
    g.beginPath();
    const s = size * 0.045;
    const strokes = 2 + Math.floor(R() * 3);
    for (let k = 0; k < strokes; k++) {
      const x0 = (R() - 0.5) * s * 1.6;
      const y0 = (R() - 0.5) * s * 2;
      g.moveTo(x0, y0);
      g.lineTo((R() - 0.5) * s * 1.6, (R() - 0.5) * s * 2);
    }
    g.stroke();
    g.restore();
  }
  return c;
}

/* ---------- Dégradés radiaux (ombres de contact, halos) ---------- */
export function paintRadial({ size = 128, inner = 'rgba(255,255,255,1)', mid = 'rgba(255,255,255,0.35)', stop = 0.35 } = {}) {
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  const grd = g.createRadialGradient(size / 2, size / 2, 0, size / 2, size / 2, size / 2);
  grd.addColorStop(0, inner);
  grd.addColorStop(stop, mid);
  grd.addColorStop(1, 'rgba(255,255,255,0)');
  g.fillStyle = grd;
  g.fillRect(0, 0, size, size);
  return c;
}

// Ombre de contact : rectangle aux coins très arrondis, bords flous.
export function paintContactShadow({ size = 128 } = {}) {
  const c = makeCanvas(size, size);
  const g = c.getContext('2d');
  // Fond noir opaque : un alphaMap lit le canal vert, pas l'alpha du canvas.
  g.fillStyle = '#000';
  g.fillRect(0, 0, size, size);
  g.filter = `blur(${size * 0.09}px)`;
  g.fillStyle = '#fff';
  const m = size * 0.2;
  const r = size * 0.2;
  g.beginPath();
  g.roundRect(m, m, size - 2 * m, size - 2 * m, r);
  g.fill();
  g.filter = 'none';
  return c;
}

/* ---------- Cache partagé ---------- */
const cache = new Map();
export function cached(key, make) {
  if (!cache.has(key)) cache.set(key, make());
  return cache.get(key);
}
