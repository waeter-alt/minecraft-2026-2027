// Flammes en shader additif (bougies, lanterne, lustre, âtre) + halo doux.
// Toujours tournées vers la caméra autour de l'axe vertical.
import * as THREE from 'three';
import { paintRadial, toTexture, cached } from './textures.js';

const flameGeo = new THREE.PlaneGeometry(1, 1, 1, 1);
flameGeo.translate(0, 0.5, 0); // origine à la base de la flamme

const FLAME_VS = /* glsl */ `
  varying vec2 vUv;
  void main() {
    vUv = uv;
    gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0);
  }
`;
const FLAME_FS = /* glsl */ `
  uniform float uTime, uSeed, uIntensity, uWild;
  uniform vec3 uCore, uMid, uOuter, uBase;
  varying vec2 vUv;
  float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
  float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), u.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), u.x), u.y);
  }
  void main() {
    float y = vUv.y;
    float t = uTime * (2.2 + uWild) + uSeed * 17.0;
    float n = noise(vec2(vUv.x * 3.0 + uSeed, y * 3.5 - t)) * 0.65 + noise(vec2(vUv.x * 7.0, y * 7.0 - t * 1.7)) * 0.35;
    float sway = (n - 0.5) * (0.18 + 0.25 * uWild) * y * y + sin(t * 0.7) * 0.03 * y;
    float x = vUv.x - 0.5 - sway;
    float h = clamp(y / 0.92, 0.0, 1.0);
    float w = 0.34 * sin(3.14159 * pow(h, 0.55)) * (0.85 + 0.3 * n);
    float d = abs(x) / max(w, 1e-3);
    float a = (1.0 - smoothstep(0.55, 1.0, d)) * step(y, 0.98);
    a *= smoothstep(0.0, 0.06, y);
    float core = 1.0 - smoothstep(0.0, 0.7, d * 0.8 + h * 0.75);
    vec3 col = mix(uOuter, uMid, smoothstep(0.0, 0.8, 1.0 - d));
    col = mix(col, uCore, core);
    col = mix(uBase, col, smoothstep(0.02, 0.22, y));
    // AdditiveBlending (SRC_ALPHA, ONE) : la couleur est déjà pondérée par l'alpha.
    gl_FragColor = vec4(col * uIntensity, a);
  }
`;

export const FLAME_COLORS = {
  candle: { core: '#fff6dc', mid: '#ffc35a', outer: '#ff6a1a', base: '#5a86ff' },
  hearth: { core: '#ffd27a', mid: '#ff8a24', outer: '#c8360a', base: '#a8280a' },
  gold: { core: '#fffbe6', mid: '#ffe27a', outer: '#f2b636', base: '#ffd86b' },
};

export function createFlame({ width = 0.32, height = 0.62, colors = FLAME_COLORS.candle, intensity = 3, seed = Math.random(), glow = true, glowSize = 2.2, glowColor = '#ffb35c', glowOpacity = 0.55 } = {}) {
  const uniforms = {
    uTime: { value: 0 },
    uSeed: { value: seed },
    uIntensity: { value: intensity },
    uWild: { value: 0 },
    uCore: { value: new THREE.Color(colors.core) },
    uMid: { value: new THREE.Color(colors.mid) },
    uOuter: { value: new THREE.Color(colors.outer) },
    uBase: { value: new THREE.Color(colors.base) },
  };
  const mat = new THREE.ShaderMaterial({
    uniforms,
    vertexShader: FLAME_VS,
    fragmentShader: FLAME_FS,
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
    side: THREE.DoubleSide,
  });
  const group = new THREE.Group();
  group.name = 'flame_fx';
  const mesh = new THREE.Mesh(flameGeo, mat);
  mesh.scale.set(width, height, 1);
  mesh.renderOrder = 5;
  mesh.frustumCulled = false;
  group.add(mesh);

  let halo = null;
  if (glow) {
    const tex = cached('tex:glow', () => toTexture(paintRadial({ size: 128, inner: 'rgba(255,255,255,0.9)', mid: 'rgba(255,255,255,0.25)', stop: 0.25 }), { repeat: false }));
    halo = new THREE.Sprite(new THREE.SpriteMaterial({ map: tex, color: new THREE.Color(glowColor), transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, opacity: glowOpacity }));
    halo.position.y = height * 0.45;
    halo.scale.setScalar(glowSize);
    halo.renderOrder = 4;
    group.add(halo);
  }

  const base = { width, height, intensity, glowOpacity, glowSize };
  const flame = {
    object: group,
    mesh,
    halo,
    uniforms,
    level: 1, // 0 = éteinte, 1 = normale, >1 = ravivée
    target: 1,
    flicker: 1,
    update(dt, time, camera, reduced) {
      flame.level += (flame.target - flame.level) * Math.min(1, dt * 6);
      uniforms.uTime.value = reduced ? 0 : time;
      const f = reduced ? 1 : 0.86 + 0.08 * Math.sin(time * 9.3 + seed * 10) + 0.05 * Math.sin(time * 23.7 + 1.3 + seed) + 0.04 * Math.sin(time * 4.1);
      flame.flicker = f;
      const L = flame.level;
      mesh.visible = L > 0.02;
      mesh.scale.set(base.width * (0.6 + 0.4 * L) * (0.95 + (f - 0.86)), base.height * L * f, 1);
      uniforms.uIntensity.value = base.intensity * Math.min(L, 1.6);
      if (halo) {
        halo.visible = L > 0.02;
        halo.material.opacity = base.glowOpacity * Math.min(L, 1.5) * (0.8 + (f - 0.86) * 2);
        halo.scale.setScalar(base.glowSize * (0.8 + 0.2 * L));
      }
      // Face à la caméra autour de Y (les flammes vivent dans le repère monde, sans parent tourné).
      group.getWorldPosition(_p);
      mesh.rotation.y = Math.atan2(camera.position.x - _p.x, camera.position.z - _p.z);
    },
    setColors(c) {
      uniforms.uCore.value.set(c.core);
      uniforms.uMid.value.set(c.mid);
      uniforms.uOuter.value.set(c.outer);
      uniforms.uBase.value.set(c.base);
    },
  };
  return flame;
}

const _p = new THREE.Vector3();

// Feu de cheminée : un seul quad, flammes en bruit fractal qui montent (1 draw call).
export function createFire({ intensity = 1.2 } = {}) {
  const uniforms = {
    uTime: { value: 0 },
    uIntensity: { value: intensity },
    uWild: { value: 0 },
  };
  const mat = new THREE.ShaderMaterial({
    uniforms,
    vertexShader: FLAME_VS,
    fragmentShader: /* glsl */ `
      uniform float uTime, uIntensity, uWild;
      varying vec2 vUv;
      float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
      float noise(vec2 p) {
        vec2 i = floor(p), f = fract(p);
        vec2 u = f * f * (3.0 - 2.0 * f);
        return mix(mix(hash(i), hash(i + vec2(1, 0)), u.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), u.x), u.y);
      }
      float fbm(vec2 p) {
        float v = 0.0, a = 0.5;
        for (int i = 0; i < 4; i++) { v += a * noise(p); p *= 2.03; a *= 0.5; }
        return v;
      }
      void main() {
        vec2 uv = vUv;
        float t = uTime * (1.3 + uWild);
        // Distorsion horizontale qui monte : les langues ondulent.
        float warp = fbm(vec2(uv.x * 3.0, uv.y * 2.0 - t * 1.2)) - 0.5;
        float x = uv.x + warp * 0.18 * uv.y;
        // Langues de feu : colonnes dont la hauteur varie dans le temps.
        float cols = 0.5 + 0.5 * cos((x - 0.5) * 6.2832 * 2.5 + fbm(vec2(x * 4.0, t * 0.6)) * 3.0);
        float cx = abs(x - 0.5) * 2.0;
        float envelope = (1.0 - cx * cx) * (0.75 + 0.25 * cols);
        float height = 0.2 + 0.72 * envelope + uWild * 0.2;
        float n = fbm(vec2(x * 6.0, uv.y * 4.0 - t * 2.2));
        float f = (1.0 - uv.y / height) * 1.15 + (n - 0.5) * 1.3 - 0.05;
        f *= smoothstep(1.0, 0.45, cx);
        f = clamp(f, 0.0, 1.0);
        float a = smoothstep(0.04, 0.22, f) * smoothstep(0.0, 0.06, uv.y);
        vec3 col = mix(vec3(0.45, 0.05, 0.0), vec3(0.95, 0.3, 0.04), smoothstep(0.04, 0.4, f));
        col = mix(col, vec3(1.0, 0.62, 0.16), smoothstep(0.45, 0.75, f));
        col = mix(col, vec3(1.0, 0.88, 0.55), smoothstep(0.85, 1.0, f));
        gl_FragColor = vec4(col * uIntensity, a);
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
  });
  const mesh = new THREE.Mesh(flameGeo, mat);
  mesh.renderOrder = 5;
  mesh.frustumCulled = false;
  return { mesh, uniforms };
}
