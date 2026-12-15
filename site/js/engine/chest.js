// Le coffre emblème : liaison aux nœuds du GLB (ou du coffre de repli) et chronologie d'ouverture,
// port fidèle de applyTimeline (README) :
//   0 → 0.5     loquets qui se rétractent
//   0.35 → 1.35 rotation du sceau (les runes s'allument)
//   1.1 → 1.6   envol du sceau (gerbe d'étincelles à 1.45)
//   1.35 → 2.5  ouverture des battants
//   1.5 → 2.4   lumière intérieure
//   2.0 → 3.7   plongée de la caméra (camera.js)
// La fermeture rejoue la chronologie à l'envers, 1,7 fois plus vite.
import * as THREE from 'three';
import { buildFallbackChest } from './fallback-chest.js';
import { T_END } from './camera.js';

const clamp01 = (v) => Math.max(0, Math.min(1, v));
const seg = (t, a, b) => clamp01((t - a) / (b - a));
const inOut = (x) => (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2);
const outCubic = (x) => 1 - Math.pow(1 - x, 3);
const inCubic = (x) => x * x * x;
const outBack = (x) => 1 + 2.2 * Math.pow(x - 1, 3) + 1.2 * Math.pow(x - 1, 2);
const bump = (t, a, b) => Math.sin(Math.PI * seg(t, a, b));

const DEFAULT_GEARS = {
  gear_L_big: { radius: 0.48, dir: 1 },
  gear_R_big: { radius: 0.48, dir: -1 },
  gear_L_small: { radius: 0.22, dir: -1 },
  gear_R_small: { radius: 0.22, dir: 1 },
};
const LATCHES = ['latch_L_front', 'latch_L_back', 'latch_R_front', 'latch_R_back'];

export function createChest({ root: rootIn = null, lighting, fx, reduced = false, getHover = () => 0, onBurst = () => {} }) {
  let root = rootIn;
  let T = 0;
  let dir = 0; // 1 = ouverture, -1 = fermeture
  let state = 'closed';
  let special = false;
  let burstDone = false;
  let gearAngle = 0;
  let trickleAcc = 0;
  const listeners = new Set();
  let parts = null;
  let model = null;
  let golden = false;

  const innerLight = new THREE.PointLight('#ffc46b', 0, 9, 2);
  innerLight.name = 'chest_inner_light';
  lighting.register('chest', innerLight);
  const COL_A = new THREE.Color('#ffc46b');
  const COL_B = new THREE.Color('#d9b3ff');
  const GEM_DEFAULT = { color: new THREE.Color('#b46cf2'), emissive: new THREE.Color('#8b3be0') };
  const GEM_GOLD = { color: new THREE.Color('#ffd86b'), emissive: new THREE.Color('#f2b636') };
  const RUNES_DEFAULT = new THREE.Color('#b46cf2');
  const RUNES_GOLD = new THREE.Color('#ffd86b');

  function setState(s) {
    if (s === state) return;
    state = s;
    for (const cb of listeners) cb(state);
  }

  function collectMaterials(node, name) {
    const out = [];
    if (!node) return out;
    node.traverse((o) => {
      if (!o.isMesh) return;
      const arr = Array.isArray(o.material) ? o.material : [o.material];
      arr.forEach((m, i) => {
        if (!m || out.includes(m)) return;
        const c = m.clone();
        c.name = m.name || name;
        if (Array.isArray(o.material)) o.material[i] = c; else o.material = c;
        out.push(c);
      });
    });
    return out;
  }

  // Lie la chronologie à un modèle (GLB ou repli). Les nœuds absents sont simplement ignorés.
  function bind(newModel, entry) {
    if (model) root.remove(model);
    model = newModel;
    root.add(model);
    const find = (n) => model.getObjectByName(n) || null;
    const seal = find('seal');
    const gem = find('gem');
    const runes = find('seal_runes');
    const gemMats = collectMaterials(gem, 'gem');
    const runeMats = collectMaterials(runes, 'seal_runes');
    for (const m of gemMats) if (m.emissive && m.emissive.getHex() === 0) m.emissive.copy(GEM_DEFAULT.emissive);
    for (const m of runeMats) if (m.emissive && m.emissive.getHex() === 0) m.emissive.copy(RUNES_DEFAULT);
    const gearsSpec = (entry && entry.gears) || DEFAULT_GEARS;
    parts = {
      lidL: find('lid_L'),
      lidR: find('lid_R'),
      seal,
      sealBaseY: seal ? seal.position.y : 3.16,
      sealSpin: find('seal_spin'),
      gemMats,
      runeMats,
      latches: LATCHES.map(find).filter(Boolean),
      gears: Object.entries(gearsSpec).map(([n, g]) => ({ node: find(n), speed: (g.dir || 1) / (g.radius || 0.4), base: 0 })).filter((g) => g.node),
      inner: find('inner_light'),
      keyhole: find('keyhole'),
      scroll: find('scroll_roll'),
    };
    for (const g of parts.gears) g.base = g.node.rotation.z;
    innerLight.removeFromParent();
    if (parts.inner) parts.inner.add(innerLight);
    else {
      innerLight.position.set(0, 1.4, 0);
      model.add(innerLight);
    }
    applyGolden();
    apply(T, 0);
  }

  function applyGolden() {
    if (!parts) return;
    const g = golden ? GEM_GOLD : GEM_DEFAULT;
    for (const m of parts.gemMats) {
      if (m.color) m.color.copy(g.color);
      if (m.emissive) m.emissive.copy(g.emissive);
    }
    for (const m of parts.runeMats) if (m.emissive) m.emissive.copy(golden ? RUNES_GOLD : RUNES_DEFAULT);
  }

  function apply(t, time) {
    if (!parts) return;
    const hover = state === 'closed' ? getHover() : 0;
    const retract = inOut(seg(t, 0, 0.5));
    for (const l of parts.latches) l.scale.x = Math.max(0.001, 1 - retract);

    if (parts.sealSpin) parts.sealSpin.rotation.y = inOut(seg(t, 0.35, 1.35)) * Math.PI * 3;
    const rise = inCubic(seg(t, 1.1, 1.6));
    const s = Math.max(0.001, 1 - rise);
    if (parts.seal) {
      parts.seal.position.y = parts.sealBaseY + rise * 0.9 + hover * 0.04;
      parts.seal.visible = s > 0.002;
    }
    if (parts.sealSpin) parts.sealSpin.scale.setScalar(s);
    const gemI = 0.8 + 0.5 * Math.sin(time * 2.6) * (1 - retract) + hover * 0.8 + bump(t, 0.9, 1.5) * 4;
    for (const m of parts.gemMats) m.emissiveIntensity = gemI;
    // Runes : veilleuse au repos, s'allument pendant la rotation du sceau.
    const runeI = 0.25 + 0.1 * Math.sin(time * 1.7) + hover * 0.9 + bump(t, 0.3, 1.45) * 4.5;
    for (const m of parts.runeMats) m.emissiveIntensity = runeI;

    const open = outBack(seg(t, 1.35, 2.5)) * 2.05;
    if (parts.lidL) parts.lidL.rotation.z = open;
    if (parts.lidR) parts.lidR.rotation.z = -open;

    const li = seg(t, 1.5, 2.4);
    innerLight.intensity = outCubic(li) * 28 * lighting.flareMul('chest');
    innerLight.color.copy(COL_A).lerp(COL_B, li * 0.55);
  }

  const _w = new THREE.Vector3();
  function sealWorld(out) {
    if (parts && parts.seal) return parts.seal.getWorldPosition(out);
    return out.set(0, 3.2, 0);
  }

  function update(dt, time) {
    if (dir !== 0) {
      T += dt * (dir > 0 ? 1 : -1.7);
      if (dir > 0 && T >= T_END) {
        T = T_END;
        dir = 0;
        setState('open');
      } else if (dir < 0 && T <= 0) {
        T = 0;
        dir = 0;
        special = false;
        setState('closed');
      }
    }
    apply(T, time);

    // Engrenages : lents au repos, emballés pendant l'ouverture.
    const hover = state === 'closed' ? getHover() : 0;
    const gearSpeed = reduced ? 0 : 0.35 + hover * 0.8 + 7 * bump(T, 0, 1.8);
    gearAngle += dt * gearSpeed * (dir < 0 ? -1 : 1);
    if (parts) for (const g of parts.gears) g.node.rotation.z = g.base + gearAngle * g.speed;

    if (reduced) return;
    // Gerbe quand le sceau s'envole, puis un filet doré depuis l'intérieur.
    if (dir > 0 && !burstDone && T > 1.45) {
      burstDone = true;
      const p = sealWorld(_w);
      p.y += 0.8;
      fx.emit('sparks', p, 70, { speed: 2.5, up: 2.5 });
      if (special) {
        fx.emit('sparks', p, 90, { color: ['#ffd86b', '#fff3c4', '#f2b636'], speed: 3.4, up: 3, life: 1.8 });
        lighting.flare('chest', 1.5, 1.6);
        lighting.flare('key', 0.6, 1.2);
      }
      onBurst({ special, position: p.clone() });
    }
    if (T > 1.6 && state !== 'closed') {
      trickleAcc += dt * (state === 'open' ? 40 : 120);
      const n = Math.floor(trickleAcc);
      trickleAcc -= n;
      if (n > 0) {
        root.getWorldPosition(_w);
        _w.y += 0.8;
        fx.emit('sparks', _w, n, { spread: { x: 2, y: 0.3, z: 1.3 }, speed: 0.15, up: 1.1, life: 1.2 + Math.random() * 1.4, gravity: -0.6 });
      }
    }
  }

  const api = {
    get state() {
      return state;
    },
    get T() {
      return T;
    },
    T_END,
    get special() {
      return special;
    },
    open({ instant = false, special: sp = false } = {}) {
      if (state !== 'closed' && state !== 'closing') return false;
      special = !!sp;
      if (instant || reduced) {
        T = T_END;
        dir = 0;
        burstDone = true;
        setState('opening');
        setState('open');
        return true;
      }
      burstDone = T > 1.45;
      dir = 1;
      setState('opening');
      return true;
    },
    close({ instant = false } = {}) {
      if (state !== 'open' && state !== 'opening') return false;
      burstDone = false;
      if (instant || reduced) {
        T = 0;
        dir = 0;
        special = false;
        setState('closing');
        setState('closed');
        return true;
      }
      dir = -1;
      setState('closing');
      return true;
    },
    // Fige la chronologie à l'instant t (outil ?t=).
    freeze(t) {
      T = Math.max(0, Math.min(T_END, t));
      dir = 0;
      burstDone = true;
      setState(T >= T_END ? 'open' : 'opening');
    },
    onChange(cb) {
      listeners.add(cb);
      return () => listeners.delete(cb);
    },
    // Sceau doré (récompense des 21 curiosités) : gemme et runes passent à l'or.
    setGolden(on) {
      golden = !!on;
      applyGolden();
    },
    // Couleur de gemme forcée (easter egg arc-en-ciel) ; null pour revenir.
    setGemColor(color) {
      if (!parts) return;
      if (color == null) return applyGolden();
      for (const m of parts.gemMats) {
        if (m.color) m.color.set(color);
        if (m.emissive) m.emissive.set(color);
      }
    },
    keyholeWorld(out = new THREE.Vector3()) {
      if (parts && parts.keyhole) return parts.keyhole.getWorldPosition(out);
      return root.localToWorld(out.set(0, 1.35, 1.82));
    },
    sealWorld(out = new THREE.Vector3()) {
      return sealWorld(out);
    },
    get parts() {
      return parts;
    },
    bind,
    bindRoot(r) {
      root = r;
    },
    update,
    buildFallback: buildFallbackChest,
  };
  return api;
}
