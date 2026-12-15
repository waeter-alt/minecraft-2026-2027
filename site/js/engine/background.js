// Décor de fond (DESIGN §2.3) : deux plaques peintes face à la caméra derrière la table
// (bg_far ~z=-19, bg_mid ~z=-15), avec parallaxe naturelle (elles restent fixes dans le monde
// quand la caméra bouge). Par-dessus : flammes de l'âtre, braises, halo de lune, étoile filante,
// flammes du lustre, ondulation des bannières. Repli peint en code si les images manquent.
import * as THREE from 'three';
import { createFlame, createFire } from './flames.js';
import { makeCanvas, rng, toTexture, paintRadial, cached } from './textures.js';

// Hotspots de la peinture de repli : le décor n'est visible que dans une bande étroite au-dessus
// du bord arrière de la table (environ v ∈ [0,78 ; 1] en 16:9), on y range donc tout le décor.
// Quand l'image du lot A arrive, ce sont les hotspots_uv du manifeste qui s'appliquent.
const FALLBACK_HOTSPOTS_FAR = {
  hearth: [0.03, 0.74, 0.17, 0.2],
  window: [0.78, 0.8, 0.12, 0.17],
  moon: [0.835, 0.9, 0.022, 0.044],
  chandelier: [0.42, 0.87, 0.16, 0.1],
  shelves: [0.28, 0.76, 0.44, 0.2],
};
const FALLBACK_HOTSPOTS_MID = {
  banner_1: [0.235, 0.76, 0.045, 0.24],
  banner_2: [0.72, 0.76, 0.045, 0.24],
};

/* =========================================================================
   Peinture de repli (si bg/taverne_far.webp ou taverne_mid.webp manquent)
   ========================================================================= */

function rgbaHex(hex, a) {
  const n = parseInt(hex.slice(1), 16);
  return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`;
}

function paintFar(hs, W = 1536, H = 768) {
  const R = rng(777);
  const c = makeCanvas(W, H);
  const g = c.getContext('2d');
  const X = (u) => u * W;
  const Y = (v) => (1 - v) * H;
  const rect = (r) => ({ x: X(r[0]), y: Y(r[1] + r[3]), w: r[2] * W, h: r[3] * H });

  // Fond : mur sombre et chaud.
  let grd = g.createLinearGradient(0, 0, 0, H);
  grd.addColorStop(0, '#120804');
  grd.addColorStop(0.35, '#2a150b');
  grd.addColorStop(1, '#1a0d06');
  g.fillStyle = grd;
  g.fillRect(0, 0, W, H);

  // Pierres taillées en blocs (ADN Minecraft : grille régulière).
  const bw = W / 32;
  const bh = bw * 0.62;
  for (let row = 0; row * bh < H; row++) {
    const off = row % 2 ? bw / 2 : 0;
    for (let col = -1; col * bw < W; col++) {
      const x = col * bw + off;
      const y = row * bh;
      const t = 0.45 + R() * 0.25;
      g.fillStyle = `rgba(${Math.round(70 * t + 20)},${Math.round(50 * t + 14)},${Math.round(38 * t + 10)},0.55)`;
      g.fillRect(x + 2, y + 2, bw - 4, bh - 4);
      g.fillStyle = 'rgba(255,200,150,0.05)';
      g.fillRect(x + 2, y + 2, bw - 4, 3);
    }
  }
  // Colombages : poutres horizontales et poteaux.
  const beam = (x, y, w, h) => {
    const gg = g.createLinearGradient(x, y, x, y + h);
    gg.addColorStop(0, '#4a2a16');
    gg.addColorStop(0.5, '#2e180b');
    gg.addColorStop(1, '#1a0d06');
    g.fillStyle = gg;
    g.fillRect(x, y, w, h);
  };
  beam(0, Y(0.97), W, H * 0.05);
  beam(0, Y(0.84), W, H * 0.035);
  for (const u of [0.235, 0.755, 0.995]) beam(X(u) - W * 0.012, Y(0.84), W * 0.024, H);
  // Poutres du plafond (en fuite).
  for (let k = 0; k < 7; k++) {
    const x = X(0.05 + k * 0.15);
    g.fillStyle = 'rgba(20,10,5,0.85)';
    g.beginPath();
    g.moveTo(x - 10, 0);
    g.lineTo(x + 10, 0);
    g.lineTo(x + 24, Y(0.94));
    g.lineTo(x - 24, Y(0.94));
    g.fill();
  }

  // Étagères chargées (deux rangées).
  const sh = rect(hs.shelves);
  const k = (sh.h * 0.45) / 60;
  for (let s = 0; s < 2; s++) {
    const y = sh.y + sh.h * (0.47 + s * 0.48);
    beam(sh.x, y, sh.w, Math.max(4, sh.h * 0.05));
    let x = sh.x + 8;
    while (x < sh.x + sh.w - 30 * k) {
      const kind = R();
      const tint = ['#5d8a4a', '#b8862f', '#7a3020', '#3d5d8a', '#8a6a3a', '#c9a46a'][Math.floor(R() * 6)];
      if (kind < 0.35) {
        const w = (18 + R() * 14) * k;
        const h = (26 + R() * 18) * k;
        g.fillStyle = rgbaHex(tint, 0.75);
        g.beginPath();
        g.roundRect(x, y - h, w, h, 6 * k);
        g.fill();
        g.fillStyle = 'rgba(255,240,200,0.25)';
        g.fillRect(x + 3 * k, y - h + 4 * k, 3 * k, h - 8 * k);
        x += w + 6 * k;
      } else if (kind < 0.6) {
        const w = (8 + R() * 6) * k;
        const h = (34 + R() * 20) * k;
        g.fillStyle = rgbaHex(tint, 0.8);
        g.fillRect(x, y - h * 0.7, w + 4 * k, h * 0.7);
        g.fillRect(x + 3 * k, y - h, w - 2 * k, h * 0.3);
        x += w + 10 * k;
      } else if (kind < 0.8) {
        const n = 4 + Math.floor(R() * 4);
        for (let b = 0; b < n; b++) {
          const w = (6 + R() * 4) * k;
          const h = (26 + R() * 12) * k;
          g.fillStyle = rgbaHex(['#6c1a14', '#2a4a6a', '#5a3a1c', '#2f5a2e'][Math.floor(R() * 4)], 0.9);
          g.fillRect(x, y - h, w, h);
          x += w + k;
        }
        x += 6 * k;
      } else {
        g.fillStyle = 'rgba(200,150,60,0.8)';
        g.beginPath();
        g.ellipse(x + 16 * k, y - 12 * k, 16 * k, 12 * k, 0, 0, Math.PI * 2);
        g.fill();
        x += 38 * k;
      }
    }
  }

  // Cheminée.
  const hr = rect(hs.hearth);
  g.fillStyle = '#3a2c24';
  g.fillRect(hr.x - hr.w * 0.12, hr.y - hr.h * 0.35, hr.w * 1.24, hr.h * 1.35);
  for (let k = 0; k < 40; k++) {
    g.fillStyle = `rgba(${90 + R() * 40},${75 + R() * 30},${62 + R() * 20},0.5)`;
    g.fillRect(hr.x - hr.w * 0.12 + R() * hr.w * 1.2, hr.y - hr.h * 0.35 + R() * hr.h * 1.3, hr.w * 0.12, hr.h * 0.08);
  }
  beam(hr.x - hr.w * 0.18, hr.y - hr.h * 0.08, hr.w * 1.36, hr.h * 0.1);
  g.fillStyle = '#0d0603';
  g.beginPath();
  g.moveTo(hr.x + hr.w * 0.08, hr.y + hr.h);
  g.lineTo(hr.x + hr.w * 0.08, hr.y + hr.h * 0.25);
  g.quadraticCurveTo(hr.x + hr.w * 0.5, hr.y + hr.h * 0.02, hr.x + hr.w * 0.92, hr.y + hr.h * 0.25);
  g.lineTo(hr.x + hr.w * 0.92, hr.y + hr.h);
  g.fill();
  grd = g.createRadialGradient(hr.x + hr.w / 2, hr.y + hr.h * 0.85, 4, hr.x + hr.w / 2, hr.y + hr.h * 0.7, hr.w * 0.55);
  grd.addColorStop(0, 'rgba(255,170,80,0.95)');
  grd.addColorStop(0.35, 'rgba(255,110,40,0.6)');
  grd.addColorStop(1, 'rgba(120,30,5,0)');
  g.fillStyle = grd;
  g.fillRect(hr.x, hr.y, hr.w, hr.h);
  g.fillStyle = '#1a0c05';
  g.fillRect(hr.x + hr.w * 0.25, hr.y + hr.h * 0.86, hr.w * 0.5, hr.h * 0.06);

  // Fenêtre à meneaux sur la nuit.
  const wr = rect(hs.window);
  g.fillStyle = '#1a0d06';
  g.fillRect(wr.x - 14, wr.y - 14, wr.w + 28, wr.h + 28);
  grd = g.createLinearGradient(0, wr.y, 0, wr.y + wr.h);
  grd.addColorStop(0, '#0a1230');
  grd.addColorStop(1, '#25386a');
  g.fillStyle = grd;
  g.fillRect(wr.x, wr.y, wr.w, wr.h);
  for (let k = 0; k < 40; k++) {
    g.fillStyle = `rgba(220,230,255,${0.3 + R() * 0.6})`;
    g.fillRect(wr.x + R() * wr.w, wr.y + R() * wr.h * 0.6, 1.5, 1.5);
  }
  const mr = rect(hs.moon);
  grd = g.createRadialGradient(mr.x + mr.w / 2, mr.y + mr.h / 2, 0, mr.x + mr.w / 2, mr.y + mr.h / 2, mr.w * 1.6);
  grd.addColorStop(0, 'rgba(240,245,255,1)');
  grd.addColorStop(0.35, 'rgba(220,230,255,1)');
  grd.addColorStop(0.42, 'rgba(160,185,255,0.35)');
  grd.addColorStop(1, 'rgba(127,159,255,0)');
  g.fillStyle = grd;
  g.fillRect(mr.x - mr.w * 1.2, mr.y - mr.h * 1.2, mr.w * 3.4, mr.h * 3.4);
  // Collines et donjon lointain.
  g.fillStyle = '#0c1430';
  g.beginPath();
  g.moveTo(wr.x, wr.y + wr.h);
  for (let k = 0; k <= 10; k++) g.lineTo(wr.x + (k / 10) * wr.w, wr.y + wr.h * (0.78 + Math.sin(k * 1.3) * 0.06));
  g.lineTo(wr.x + wr.w, wr.y + wr.h);
  g.fill();
  g.fillRect(wr.x + wr.w * 0.25, wr.y + wr.h * 0.62, wr.w * 0.08, wr.h * 0.2);
  g.fillRect(wr.x + wr.w * 0.22, wr.y + wr.h * 0.6, wr.w * 0.14, wr.h * 0.03);
  // Meneaux.
  g.fillStyle = '#24130a';
  g.fillRect(wr.x + wr.w / 2 - 6, wr.y, 12, wr.h);
  g.fillRect(wr.x, wr.y + wr.h * 0.42, wr.w, 10);

  // Lustre.
  const cr = rect(hs.chandelier);
  g.strokeStyle = 'rgba(20,12,8,0.9)';
  g.lineWidth = 6;
  g.beginPath();
  g.ellipse(cr.x + cr.w / 2, cr.y + cr.h * 0.7, cr.w * 0.45, cr.h * 0.14, 0, 0, Math.PI * 2);
  g.stroke();
  g.beginPath();
  g.moveTo(cr.x + cr.w / 2, 0);
  g.lineTo(cr.x + cr.w / 2, cr.y + cr.h * 0.6);
  g.stroke();

  // Lumières chaudes (âtre, lustre) en addition.
  g.globalCompositeOperation = 'lighter';
  const pool = (x, y, r, col, a) => {
    const gg = g.createRadialGradient(x, y, 0, x, y, r);
    gg.addColorStop(0, rgbaHex(col, a));
    gg.addColorStop(1, rgbaHex(col, 0));
    g.fillStyle = gg;
    g.fillRect(x - r, y - r, r * 2, r * 2);
  };
  pool(hr.x + hr.w / 2, hr.y + hr.h * 0.7, W * 0.22, '#ff7a2e', 0.35);
  pool(cr.x + cr.w / 2, cr.y + cr.h * 0.6, W * 0.2, '#ffb35c', 0.22);
  pool(wr.x + wr.w / 2, wr.y + wr.h / 2, W * 0.1, '#7f9fff', 0.12);
  g.globalCompositeOperation = 'source-over';

  return blurCanvas(c, 5);
}

function paintMid(hs, W = 1536, H = 768) {
  const c = makeCanvas(W, H);
  const g = c.getContext('2d');
  const X = (u) => u * W;
  const Y = (v) => (1 - v) * H;
  // Poteaux de bois aux deux bords.
  const post = (x, w) => {
    const gg = g.createLinearGradient(x, 0, x + w, 0);
    gg.addColorStop(0, '#120804');
    gg.addColorStop(0.4, '#3a2010');
    gg.addColorStop(1, '#0d0603');
    g.fillStyle = gg;
    g.fillRect(x, 0, w, H);
  };
  post(X(0.0), W * 0.045);
  post(X(0.965), W * 0.04);
  // Bannières.
  const banner = (r, field, metal, charge) => {
    const x = X(r[0]);
    const y = Y(r[1] + r[3]);
    const w = r[2] * W;
    const h = r[3] * H;
    g.fillStyle = '#2a170b';
    g.fillRect(x - w * 0.15, y - 6, w * 1.3, 8);
    g.fillStyle = field;
    g.beginPath();
    g.moveTo(x, y);
    g.lineTo(x + w, y);
    g.lineTo(x + w, y + h);
    g.lineTo(x + w / 2, y + h * 0.84);
    g.lineTo(x, y + h);
    g.closePath();
    g.fill();
    g.strokeStyle = metal;
    g.lineWidth = Math.max(2, w * 0.05);
    g.stroke();
    // Plis.
    for (let k = 1; k < 4; k++) {
      const gx = x + (k / 4) * w;
      const gg = g.createLinearGradient(gx - w * 0.1, 0, gx + w * 0.1, 0);
      gg.addColorStop(0, 'rgba(0,0,0,0)');
      gg.addColorStop(0.5, 'rgba(0,0,0,0.25)');
      gg.addColorStop(1, 'rgba(255,255,255,0.05)');
      g.fillStyle = gg;
      g.fillRect(gx - w * 0.1, y, w * 0.2, h * 0.86);
    }
    g.fillStyle = metal;
    charge(x + w / 2, y + h * 0.38, w * 0.3);
  };
  banner(hs.banner_1, '#8e1f2a', '#f2b636', (cx, cy, s) => {
    g.beginPath();
    g.moveTo(cx - s, cy - s * 0.4);
    g.lineTo(cx, cy + s * 0.6);
    g.lineTo(cx + s, cy - s * 0.4);
    g.lineTo(cx + s, cy - s * 0.1);
    g.lineTo(cx, cy + s * 0.9);
    g.lineTo(cx - s, cy - s * 0.1);
    g.fill();
  });
  banner(hs.banner_2, '#1c2547', '#c9d1da', (cx, cy, s) => {
    g.fillRect(cx - s * 0.45, cy - s * 0.3, s * 0.9, s * 1.1);
    for (let k = -1; k <= 1; k++) g.fillRect(cx + k * s * 0.32 - s * 0.12, cy - s * 0.55, s * 0.24, s * 0.3);
  });
  // Tonneau et banc dans l'ombre, en bas.
  g.fillStyle = 'rgba(14,7,3,0.95)';
  g.beginPath();
  g.ellipse(X(0.12), Y(0.08), W * 0.05, H * 0.09, 0, 0, Math.PI * 2);
  g.fill();
  g.fillRect(X(0.78), Y(0.12), W * 0.16, H * 0.03);
  return blurCanvas(c, 5);
}

function blurCanvas(src, px) {
  const c = makeCanvas(src.width, src.height);
  const g = c.getContext('2d');
  g.filter = `blur(${px}px)`;
  g.drawImage(src, 0, 0);
  g.filter = 'none';
  return c;
}

/* =========================================================================
   Plaques et effets
   ========================================================================= */

export function createBackground(scene, { reduced = false } = {}) {
  const group = new THREE.Group();
  group.name = 'background';
  scene.add(group);

  const layers = {
    far: { depthZ: -19, aspect: 2, hotspots: { ...FALLBACK_HOTSPOTS_FAR }, pending: null, mesh: null, mat: null, w: 1, h: 1, fallback: true },
    mid: { depthZ: -15, aspect: 2, hotspots: { ...FALLBACK_HOTSPOTS_MID }, pending: null, mesh: null, mat: null, w: 1, h: 1, fallback: true },
  };
  // Réglage du cadrage des plaques : vTop = coordonnée v de l'image calée en haut de l'écran.
  const layout = { vTop: 1.0, ndcTop: 1.04, margin: 1.12, panRange: 9 };

  const uniforms = {
    uTime: { value: 0 },
    uB1: { value: new THREE.Vector4(...FALLBACK_HOTSPOTS_MID.banner_1) },
    uB2: { value: new THREE.Vector4(...FALLBACK_HOTSPOTS_MID.banner_2) },
    uAmp: { value: reduced ? 0 : 1 },
  };

  function makeLayerMesh(layer, transparent) {
    const geo = new THREE.PlaneGeometry(1, 1, transparent ? 96 : 1, transparent ? 48 : 1);
    const mat = new THREE.MeshBasicMaterial({
      color: new THREE.Color(transparent ? 0.9 : 0.85, transparent ? 0.9 : 0.85, transparent ? 0.9 : 0.85),
      transparent,
      depthWrite: !transparent,
      fog: false,
    });
    if (transparent) {
      // Ondulation des bannières : déformation des sommets dans leurs rectangles.
      mat.onBeforeCompile = (shader) => {
        Object.assign(shader.uniforms, uniforms);
        shader.vertexShader = shader.vertexShader
          .replace('#include <common>', '#include <common>\nuniform float uTime, uAmp;\nuniform vec4 uB1, uB2;\nfloat bannerWave(vec2 uvv, vec4 b, float seed) {\n  if (uvv.x < b.x - 0.01 || uvv.x > b.x + b.z + 0.01 || uvv.y < b.y - 0.02 || uvv.y > b.y + b.w) return 0.0;\n  float k = clamp((b.y + b.w - uvv.y) / b.w, 0.0, 1.0);\n  return sin(uTime * 1.7 + uvv.y * 40.0 + seed) * 0.006 * k * k + sin(uTime * 2.9 + uvv.y * 23.0 + seed * 2.0) * 0.003 * k;\n}')
          .replace('#include <begin_vertex>', '#include <begin_vertex>\nfloat bw = (bannerWave(uv, uB1, 0.0) + bannerWave(uv, uB2, 1.7)) * uAmp;\ntransformed.x += bw;\ntransformed.z += bw * 0.6;');
      };
    }
    const mesh = new THREE.Mesh(geo, mat);
    mesh.renderOrder = transparent ? -1 : -2;
    mesh.frustumCulled = false;
    mesh.name = transparent ? 'bg_mid' : 'bg_far';
    layer.mesh = mesh;
    layer.mat = mat;
    group.add(mesh);
  }
  makeLayerMesh(layers.far, false);
  makeLayerMesh(layers.mid, true);

  function setFallbackTextures() {
    if (layers.far.fallback) {
      const t = toTexture(paintFar(layers.far.hotspots), { repeat: false });
      t.generateMipmaps = false;
      t.minFilter = THREE.LinearFilter;
      layers.far.mat.map = t;
      layers.far.mat.needsUpdate = true;
    }
    if (layers.mid.fallback) {
      const t = toTexture(paintMid(layers.mid.hotspots), { repeat: false });
      t.generateMipmaps = false;
      t.minFilter = THREE.LinearFilter;
      layers.mid.mat.map = t;
      layers.mid.mat.needsUpdate = true;
    }
  }

  /* ---------- Effets animés aux hotspots ---------- */
  const fx = new THREE.Group();
  group.add(fx);

  const fire = createFire({ intensity: 0.75 });
  fx.add(fire.mesh);
  const glowTexH = cached('tex:glow', () => toTexture(paintRadial({ size: 128, inner: 'rgba(255,255,255,0.9)', mid: 'rgba(255,255,255,0.25)', stop: 0.25 }), { repeat: false }));
  const fireGlow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTexH, color: new THREE.Color('#ff7a2e'), transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, opacity: 0.45 }));
  fireGlow.renderOrder = 4;
  fx.add(fireGlow);
  const chandelierFlames = [];
  for (let i = 0; i < 5; i++) {
    const f = createFlame({ width: 1, height: 1, intensity: 2.2, seed: i * 0.53 + 0.4, glow: i === 0, glowSize: 1, glowOpacity: 0.4 });
    chandelierFlames.push(f);
    fx.add(f.object);
  }
  const glowTex = cached('tex:glow', () => toTexture(paintRadial({ size: 128, inner: 'rgba(255,255,255,0.9)', mid: 'rgba(255,255,255,0.25)', stop: 0.25 }), { repeat: false }));
  const moonHalo = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTex, color: new THREE.Color('#b9ccff'), transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, opacity: 0.6 }));
  moonHalo.renderOrder = 2;
  fx.add(moonHalo);

  // Étoile filante : quad allongé avec dégradé tête → queue.
  const starMat = new THREE.ShaderMaterial({
    uniforms: { uAlpha: { value: 0 } },
    vertexShader: 'varying vec2 vUv; void main(){ vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position,1.0); }',
    fragmentShader: 'uniform float uAlpha; varying vec2 vUv; void main(){ float head = smoothstep(0.0, 1.0, vUv.x); float w = 1.0 - abs(vUv.y - 0.5) * 2.0; float a = pow(head, 2.5) * pow(w, 2.0) * uAlpha; gl_FragColor = vec4(vec3(0.85, 0.9, 1.0) * 3.0, a); }',
    transparent: true,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
  });
  const star = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), starMat);
  star.visible = false;
  star.renderOrder = 3;
  fx.add(star);
  const starAnim = { t: -1, dur: 0.9, from: new THREE.Vector3(), to: new THREE.Vector3(), len: 1 };

  // Zones cliquables (invisibles) : cheminée et fenêtre.
  const proxies = {};
  for (const name of ['hearth', 'window']) {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial());
    m.visible = false;
    m.name = `bg_${name}`;
    m.userData.pickProxy = true;
    proxies[name] = m;
    group.add(m);
  }

  const hover = { hearth: 0, window: 0 };
  const hoverTarget = { hearth: 0, window: 0 };
  let roar = 0;

  const _v = new THREE.Vector3();

  // Place les plaques d'après la caméra d'accueil (appelé à chaque redimensionnement).
  function place(camera, homePos, homeLook, { portrait = false } = {}) {
    const cam = camera.clone();
    cam.position.copy(homePos);
    cam.lookAt(homeLook);
    cam.updateMatrixWorld(true);
    const fwd = new THREE.Vector3();
    cam.getWorldDirection(fwd);
    const up = new THREE.Vector3(0, 1, 0).applyQuaternion(cam.quaternion);
    const tanH = Math.tan(THREE.MathUtils.degToRad(cam.fov) / 2);
    for (const key of ['far', 'mid']) {
      const L = layers[key];
      // Profondeur le long du regard jusqu'au point (0, 0, depthZ).
      const D = _v.set(0, 0, L.depthZ).sub(homePos).dot(fwd);
      const halfH = D * tanH;
      const halfW = halfH * cam.aspect;
      L.w = 2 * (halfW * layout.margin + (portrait ? layout.panRange : 0));
      L.h = L.w / L.aspect;
      const yTop = layout.ndcTop * halfH;
      const vTop = typeof L.vTop === 'number' ? L.vTop : layout.vTop;
      const yc = yTop - (vTop - 0.5) * L.h;
      L.mesh.position.copy(homePos).addScaledVector(fwd, D).addScaledVector(up, yc);
      L.mesh.quaternion.copy(cam.quaternion);
      L.mesh.scale.set(L.w, L.h, 1);
      L.mesh.updateMatrixWorld(true);
    }
    layoutFx();
  }

  function layoutFx() {
    const far = layers.far;
    // Le mesh est mis à l'échelle (w, h) : uvToWorld travaille en local non mis à l'échelle,
    // donc on repasse par une matrice sans échelle.
    const m = new THREE.Matrix4().compose(far.mesh.position, far.mesh.quaternion, new THREE.Vector3(1, 1, 1));
    const toWorld = (u, v, lift = 0.1) => new THREE.Vector3((u - 0.5) * far.w, (v - 0.5) * far.h, lift).applyMatrix4(m);
    const unit = far.w / 60; // taille de référence des effets
    const h = far.hotspots.hearth;
    // Feu : un quad dans l'ouverture de la cheminée.
    const fw = h[2] * far.w * 0.5;
    const fh = h[3] * far.h * 1.05;
    fire.mesh.position.copy(toWorld(h[0] + h[2] / 2, h[1] + h[3] * 0.04, 0.2));
    fire.mesh.quaternion.copy(far.mesh.quaternion);
    fire.mesh.userData.base = [fw, fh];
    fireGlow.position.copy(toWorld(h[0] + h[2] / 2, h[1] + h[3] * 0.3, 0.15));
    fireGlow.userData.base = fw * 2.4;
    const ch = far.hotspots.chandelier;
    chandelierFlames.forEach((f, i) => {
      const a = (i / chandelierFlames.length) * Math.PI * 2;
      const u = ch[0] + ch[2] * (0.5 + Math.cos(a) * 0.42);
      const v = ch[1] + ch[3] * (0.32 + Math.sin(a) * 0.08);
      f.object.position.copy(toWorld(u, v, 0.2));
      f.mesh.userData.base = unit * 0.32;
      if (f.halo) f.halo.userData.offset = toWorld(ch[0] + ch[2] * 0.5, ch[1] + ch[3] * 0.32, 0.15).sub(f.object.position);
    });
    const mo = far.hotspots.moon;
    moonHalo.position.copy(toWorld(mo[0] + mo[2] / 2, mo[1] + mo[3] / 2, 0.15));
    moonHalo.userData.base = far.w * mo[2] * 3.2;
    for (const name of ['hearth', 'window']) {
      const r = far.hotspots[name];
      const p = proxies[name];
      p.position.copy(toWorld(r[0] + r[2] / 2, r[1] + r[3] / 2, 0.3));
      p.quaternion.copy(far.mesh.quaternion);
      p.scale.set(r[2] * far.w, r[3] * far.h, 1);
      p.updateMatrixWorld(true);
    }
    layoutFx.toWorld = toWorld;
    layoutFx.unit = unit;
  }

  function hotspot(name) {
    const far = layers.far;
    const mid = layers.mid;
    const layer = far.hotspots[name] ? far : mid.hotspots[name] ? mid : null;
    if (!layer) return null;
    const r = layer.hotspots[name];
    const m = new THREE.Matrix4().compose(layer.mesh.position, layer.mesh.quaternion, new THREE.Vector3(1, 1, 1));
    return new THREE.Vector3((r[0] + r[2] / 2 - 0.5) * layer.w, (r[1] + r[3] / 2 - 0.5) * layer.h, 0.1).applyMatrix4(m);
  }

  function shootingStar() {
    const far = layers.far;
    const w = far.hotspots.window;
    const toWorld = layoutFx.toWorld;
    if (!toWorld) return;
    starAnim.from.copy(toWorld(w[0] + w[2] * 0.15, w[1] + w[3] * 0.92, 0.2));
    starAnim.to.copy(toWorld(w[0] + w[2] * 0.85, w[1] + w[3] * 0.55, 0.2));
    starAnim.len = far.w * w[2] * 0.45;
    starAnim.t = 0;
    star.visible = true;
  }

  function update(dt, time, camera) {
    uniforms.uTime.value = time;
    for (const k in hover) hover[k] += (hoverTarget[k] - hover[k]) * Math.min(1, dt * 6);
    roar = Math.max(0, roar - dt * 0.4);
    const boost = 1 + hover.hearth * 0.35 + roar * 1.2;
    fire.uniforms.uTime.value = reduced ? 0 : time;
    fire.uniforms.uWild.value = roar * 1.2 + hover.hearth * 0.4;
    const fb = fire.mesh.userData.base || [1, 1];
    fire.mesh.scale.set(fb[0] * (1 + roar * 0.15), fb[1] * boost, 1);
    fireGlow.scale.setScalar((fireGlow.userData.base || 1) * (0.9 + 0.25 * boost + (reduced ? 0 : Math.sin(time * 7.3) * 0.04)));
    fireGlow.material.opacity = 0.35 + 0.15 * boost;
    chandelierFlames.forEach((f) => {
      f.update(dt, time, camera, reduced);
      const s = f.mesh.userData.base || 1;
      f.mesh.scale.set(s * 0.5, s * f.flicker, 1);
      f.mesh.rotation.y = 0;
      if (f.halo) {
        f.halo.scale.setScalar(s * 14);
        if (f.halo.userData.offset) f.halo.position.copy(f.halo.userData.offset);
      }
    });
    const mb = moonHalo.userData.base || 1;
    moonHalo.scale.setScalar(mb * (1 + hover.window * 0.35 + (reduced ? 0 : Math.sin(time * 0.8) * 0.04)));
    moonHalo.material.opacity = 0.45 + hover.window * 0.35;
    if (starAnim.t >= 0) {
      starAnim.t += dt;
      const k = starAnim.t / starAnim.dur;
      if (k >= 1) {
        starAnim.t = -1;
        star.visible = false;
      } else {
        const head = _v.lerpVectors(starAnim.from, starAnim.to, k);
        const dir = starAnim.to.clone().sub(starAnim.from).normalize();
        star.position.copy(head).addScaledVector(dir, -starAnim.len / 2);
        star.quaternion.copy(layers.far.mesh.quaternion);
        // Orientation dans le plan de la plaque.
        const local = dir.clone().applyQuaternion(layers.far.mesh.quaternion.clone().invert());
        star.rotateZ(Math.atan2(local.y, local.x));
        star.scale.set(starAnim.len, starAnim.len * 0.04, 1);
        starMat.uniforms.uAlpha.value = Math.sin(Math.PI * k);
      }
    }
  }

  setFallbackTextures();

  return {
    group,
    layers,
    layout,
    proxies,
    place,
    update,
    hotspot,
    shootingStar,
    // Feu qui s'emballe (cheminée cliquée).
    roar(force = 1) {
      roar = Math.min(1.5, roar + force);
    },
    setHover(name, on) {
      if (name in hoverTarget) hoverTarget[name] = on ? 1 : 0;
    },
    // Remplace la plaque peinte en code par l'image livrée par le lot A.
    setImage(key, texture, entry) {
      const L = layers[key];
      if (!L) return;
      texture.colorSpace = THREE.SRGBColorSpace;
      texture.minFilter = THREE.LinearMipmapLinearFilter;
      texture.magFilter = THREE.LinearFilter;
      texture.anisotropy = 8;
      L.mat.map = texture;
      L.mat.needsUpdate = true;
      L.fallback = false;
      if (texture.image && texture.image.width) L.aspect = texture.image.width / texture.image.height;
      const hs = (entry && entry.hotspots_uv) || L.pending;
      if (hs) {
        for (const k in hs) if (Array.isArray(hs[k])) L.hotspots[k] = hs[k];
        if (key === 'mid') {
          if (L.hotspots.banner_1) uniforms.uB1.value.set(...L.hotspots.banner_1);
          if (L.hotspots.banner_2) uniforms.uB2.value.set(...L.hotspots.banner_2);
        }
      }
      // Cadrage propre à chaque plaque (manifeste : "view": {"vTop": v}) ; sinon réglage commun.
      if (entry && entry.view && typeof entry.view.vTop === 'number') L.vTop = entry.view.vTop;
    },
    // Hotspots du manifeste : appliqués quand l'image correspondante est chargée.
    setHotspots(key, entry) {
      const L = layers[key];
      if (!L || !entry || !entry.hotspots_uv) return;
      L.pending = entry.hotspots_uv;
    },
    hearthPosition() {
      return fire.mesh.position.clone();
    },
  };
}
