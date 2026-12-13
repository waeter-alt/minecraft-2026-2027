// Boîte à outils des interactions : interpolations pilotées par la boucle du moteur
// (donc aussi par engine.advance() dans les tests), lueurs, positions monde.
import * as THREE from 'three';

export const clamp01 = (v) => Math.max(0, Math.min(1, v));
export const lerp = (a, b, k) => a + (b - a) * k;
export const ease = {
  linear: (x) => x,
  inOut: (x) => (x < 0.5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2),
  out: (x) => 1 - Math.pow(1 - x, 3),
  in: (x) => x * x * x,
  outBack: (x) => 1 + 2.4 * Math.pow(x - 1, 3) + 1.4 * Math.pow(x - 1, 2),
  outElastic: (x) => (x === 0 || x === 1 ? x : Math.pow(2, -9 * x) * Math.sin((x * 10 - 0.75) * ((2 * Math.PI) / 3)) + 1),
};
// Petite cloche 0 → 1 → 0.
export const hump = (x) => Math.sin(Math.PI * clamp01(x));

export function createKit(engine) {
  const reduced = engine.reducedMotion;
  const jobs = new Set();
  let time = 0;
  engine.onTick((dt) => {
    time += dt;
    for (const j of [...jobs]) {
      j.t += dt;
      const k = j.dur > 0 ? clamp01(j.t / j.dur) : 1;
      try {
        j.fn(j.ease(k), k, dt);
      } catch (err) {
        jobs.delete(j);
        j.reject(err);
        continue;
      }
      if (k >= 1) {
        jobs.delete(j);
        j.resolve();
      }
    }
  });

  // tween(durée, fn(k eased, k brut, dt)) → promesse. En reduced-motion : résultat immédiat.
  function tween(dur, fn, easing = ease.inOut, { force = false } = {}) {
    if (reduced && !force) {
      fn(1, 1, 0);
      return Promise.resolve();
    }
    return new Promise((resolve, reject) => {
      jobs.add({ t: 0, dur, fn, ease: typeof easing === 'string' ? ease[easing] : easing, resolve, reject });
    });
  }
  const wait = (s) => tween(s, () => {}, ease.linear, { force: true });

  // Racine, porteur de soulèvement et contenu d'un objet du moteur.
  function parts(id) {
    const root = engine.get(id);
    if (!root) return null;
    const lifter = root.children.find((c) => c.name === `${id}_lifter`) || root;
    const content = lifter.children[lifter.children.length - 1] || lifter;
    return { root, lifter, content };
  }

  // Position monde : nœud nommé, sinon centre de la boîte de l'objet.
  const _box = new THREE.Box3();
  function world(id, name = null, out = new THREE.Vector3()) {
    if (name) {
      const n = engine.node(id, name);
      if (n) return n.getWorldPosition(out);
    }
    if (id === 'hearth' || id === 'window') {
      const p = engine.bg.hotspot(id);
      return p ? out.copy(p) : null;
    }
    const r = engine.get(id);
    if (!r) return null;
    _box.setFromObject(r);
    if (_box.isEmpty()) return r.getWorldPosition(out);
    return _box.getCenter(out);
  }
  function top(id, out = new THREE.Vector3()) {
    const r = engine.get(id);
    if (!r) return null;
    _box.setFromObject(r);
    if (_box.isEmpty()) return r.getWorldPosition(out);
    _box.getCenter(out);
    out.y = _box.max.y;
    return out;
  }

  // Lueur additive sur l'émissif des matériaux d'un nœud (restaurée exactement à 0).
  const _c = new THREE.Color();
  function glow(node, amount, color = '#ffd86b') {
    if (!node) return;
    const col = typeof color === 'string' ? _c.set(color) : color;
    node.traverse((o) => {
      if (!o.isMesh) return;
      for (const m of Array.isArray(o.material) ? o.material : [o.material]) {
        if (!m || !m.emissive) continue;
        if (!m.userData.g0) m.userData.g0 = { color: m.emissive.clone(), ei: m.emissiveIntensity };
        const g0 = m.userData.g0;
        if (amount <= 0) {
          m.emissive.copy(g0.color);
          m.emissiveIntensity = g0.ei;
        } else {
          m.emissive.copy(g0.color).multiplyScalar(g0.ei).add(new THREE.Color(col).multiplyScalar(amount));
          m.emissiveIntensity = 1;
        }
      }
    });
  }

  // Projection monde → écran (pixels CSS).
  const _p = new THREE.Vector3();
  function toScreen(v) {
    if (!v) return null;
    _p.copy(v).project(engine.camera);
    if (_p.z > 1) return null;
    const r = engine.renderer.domElement.getBoundingClientRect();
    return { x: r.left + ((_p.x + 1) / 2) * r.width, y: r.top + ((1 - _p.y) / 2) * r.height };
  }

  // Rayon du pointeur → plan horizontal y = h.
  const ray = new THREE.Raycaster();
  const _n = new THREE.Vector2();
  const plane = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0);
  function pointerOnPlane(clientX, clientY, h = 0, out = new THREE.Vector3()) {
    const r = engine.renderer.domElement.getBoundingClientRect();
    _n.set(((clientX - r.left) / r.width) * 2 - 1, -((clientY - r.top) / r.height) * 2 + 1);
    ray.setFromCamera(_n, engine.camera);
    plane.constant = -h;
    return ray.ray.intersectPlane(plane, out);
  }

  // Sprite additif rond (feu follet, éclats de lumière).
  let glowTex = null;
  function glowSprite(color = '#ffffff', size = 1) {
    if (!glowTex) {
      const c = document.createElement('canvas');
      c.width = c.height = 64;
      const g = c.getContext('2d');
      const grd = g.createRadialGradient(32, 32, 0, 32, 32, 32);
      grd.addColorStop(0, 'rgba(255,255,255,1)');
      grd.addColorStop(0.25, 'rgba(255,255,255,.55)');
      grd.addColorStop(1, 'rgba(255,255,255,0)');
      g.fillStyle = grd;
      g.fillRect(0, 0, 64, 64);
      glowTex = new THREE.CanvasTexture(c);
      glowTex.colorSpace = THREE.SRGBColorSpace;
    }
    const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: new THREE.Color(color).multiplyScalar(2.5), blending: THREE.AdditiveBlending, depthWrite: false, transparent: true }));
    s.scale.setScalar(size);
    s.renderOrder = 5;
    return s;
  }

  return { THREE, reduced, tween, wait, parts, world, top, glow, toScreen, pointerOnPlane, glowSprite, get time() { return time; } };
}
