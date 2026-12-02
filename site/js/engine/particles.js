// Particules (DESIGN §2.4) : un ShaderMaterial de points doux (taille en unités monde),
// poussière dorée, lucioles capturables, braises de l'âtre, et deux réserves d'émission
// (additive : sparks/spores/embers/fireflies ; normale : smoke/bubbles/foam/shards).
import * as THREE from 'three';
import { rng } from './textures.js';

const R = rng(4242);

function pointsMaterial(additive) {
  return new THREE.ShaderMaterial({
    uniforms: { uScale: { value: 500 } },
    vertexShader: /* glsl */ `
      attribute float aSize;
      attribute vec4 aColor;
      uniform float uScale;
      varying vec4 vColor;
      void main() {
        vec4 mv = modelViewMatrix * vec4(position, 1.0);
        gl_PointSize = clamp(aSize * uScale / max(-mv.z, 0.1), 0.0, 96.0);
        gl_Position = projectionMatrix * mv;
        vColor = aColor;
      }
    `,
    fragmentShader: /* glsl */ `
      varying vec4 vColor;
      void main() {
        vec2 p = gl_PointCoord - 0.5;
        float r = length(p) * 2.0;
        if (r > 1.0) discard;
        float a = exp(-r * r * 3.5) * (1.0 - r * r) * vColor.a;
        gl_FragColor = vec4(vColor.rgb, a);
      }
    `,
    transparent: true,
    depthWrite: false,
    blending: additive ? THREE.AdditiveBlending : THREE.NormalBlending,
  });
}

function makePoints(count, additive) {
  const geo = new THREE.BufferGeometry();
  const pos = new Float32Array(count * 3).fill(0);
  const col = new Float32Array(count * 4);
  const size = new Float32Array(count);
  geo.setAttribute('position', new THREE.BufferAttribute(pos, 3).setUsage(THREE.DynamicDrawUsage));
  geo.setAttribute('aColor', new THREE.BufferAttribute(col, 4).setUsage(THREE.DynamicDrawUsage));
  geo.setAttribute('aSize', new THREE.BufferAttribute(size, 1).setUsage(THREE.DynamicDrawUsage));
  const mat = pointsMaterial(additive);
  const points = new THREE.Points(geo, mat);
  points.frustumCulled = false;
  points.renderOrder = additive ? 6 : 3;
  return { geo, pos, col, size, mat, points };
}

const TYPE = {
  sparks: { pool: 'add', colors: ['#ffd34d', '#ffe9a0', '#c77dff', '#9b5cff', '#ffb347'], speed: 2.2, up: 1.6, life: [0.8, 1.6], size: 0.13, gravity: -0.8, drag: 0.8, bright: 2.2 },
  embers: { pool: 'add', colors: ['#ff7a2e', '#ffa257', '#ffd27a'], speed: 0.4, up: 1.4, life: [1.2, 2.4], size: 0.1, gravity: 0.3, drag: 0.3, bright: 2.4, zigzag: 1 },
  spores: { pool: 'add', colors: ['#4fe3d0', '#a8fff2', '#b46cf2'], speed: 0.6, up: 0.5, life: [2, 3.5], size: 0.11, gravity: 0.08, drag: 0.6, bright: 1.8, zigzag: 0.5 },
  fireflies: { pool: 'add', colors: ['#a8fff2', '#ffd86b'], speed: 1.2, up: 0.6, life: [2.5, 4], size: 0.16, gravity: 0, drag: 0.4, bright: 2.2, zigzag: 0.8, blink: 1 },
  smoke: { pool: 'norm', colors: ['#8b8079', '#a59a90', '#6f655e'], speed: 0.12, up: 0.7, life: [1.8, 3], size: 0.35, grow: 1.2, gravity: 0.1, drag: 0.5, alpha: 0.28, zigzag: 0.3 },
  bubbles: { pool: 'norm', colors: ['#f4fbff', '#e8f4ff'], speed: 0.25, up: 0.9, life: [0.6, 1.2], size: 0.08, gravity: 0.2, drag: 0.8, alpha: 0.7 },
  foam: { pool: 'norm', colors: ['#fff6e0', '#fbe9c2'], speed: 0.8, up: 0.8, life: [0.8, 1.4], size: 0.14, gravity: -5, drag: 0.4, alpha: 0.95, floor: true },
  shards: { pool: 'norm', colors: ['#f2b636', '#ffd86b', '#a3271f'], speed: 2.4, up: 2.2, life: [0.9, 1.5], size: 0.09, gravity: -9, drag: 0.2, alpha: 1, floor: true },
};

function createPool(capacity, additive) {
  const p = makePoints(capacity, additive);
  const st = [];
  for (let i = 0; i < capacity; i++) st.push({ life: 0, max: 1, v: new THREE.Vector3(), c: new THREE.Color(), a: 1, s: 0.1, g: 0, drag: 0, grow: 0, zig: 0, phase: 0, blink: 0, floor: false, bright: 1 });
  let cursor = 0;
  return {
    ...p,
    spawn(x, y, z, vx, vy, vz, o) {
      const i = cursor;
      cursor = (cursor + 1) % capacity;
      const s = st[i];
      s.life = s.max = o.life;
      s.v.set(vx, vy, vz);
      s.c.set(o.color);
      s.a = o.alpha;
      s.s = o.size;
      s.g = o.gravity;
      s.drag = o.drag;
      s.grow = o.grow || 0;
      s.zig = o.zigzag || 0;
      s.phase = R() * 10;
      s.blink = o.blink || 0;
      s.floor = !!o.floor;
      s.bright = o.bright || 1;
      p.pos[i * 3] = x;
      p.pos[i * 3 + 1] = y;
      p.pos[i * 3 + 2] = z;
    },
    update(dt, time) {
      for (let i = 0; i < capacity; i++) {
        const s = st[i];
        const k = i * 3;
        if (s.life <= 0) {
          p.size[i] = 0;
          continue;
        }
        s.life -= dt;
        if (s.life <= 0) {
          p.size[i] = 0;
          p.col[i * 4 + 3] = 0;
          continue;
        }
        s.v.y += s.g * dt;
        s.v.multiplyScalar(Math.max(0, 1 - dt * s.drag));
        const zx = s.zig ? Math.sin(time * 3 + s.phase) * s.zig * 0.6 : 0;
        const zz = s.zig ? Math.cos(time * 2.3 + s.phase) * s.zig * 0.4 : 0;
        p.pos[k] += (s.v.x + zx) * dt;
        p.pos[k + 1] += s.v.y * dt;
        p.pos[k + 2] += (s.v.z + zz) * dt;
        if (s.floor && p.pos[k + 1] < 0.03) {
          p.pos[k + 1] = 0.03;
          s.v.y = Math.abs(s.v.y) * 0.3;
          s.v.x *= 0.6;
          s.v.z *= 0.6;
        }
        const f = s.life / s.max;
        const fadeIn = Math.min(1, (s.max - s.life) / 0.12);
        let a = s.a * Math.min(f * 1.6, 1) * fadeIn;
        if (s.blink) a *= 0.45 + 0.55 * Math.max(0, Math.sin(time * 5 + s.phase * 3));
        const b = additive ? s.bright * (0.7 + 0.3 * Math.sin(time * 20 + i)) : 1;
        p.col[i * 4] = s.c.r * b;
        p.col[i * 4 + 1] = s.c.g * b;
        p.col[i * 4 + 2] = s.c.b * b;
        p.col[i * 4 + 3] = a;
        p.size[i] = s.s * (1 + s.grow * (1 - f));
      }
      p.geo.attributes.position.needsUpdate = true;
      p.geo.attributes.aColor.needsUpdate = true;
      p.geo.attributes.aSize.needsUpdate = true;
    },
  };
}

export function createParticles(scene, { quality = 1, reduced = false } = {}) {
  let q = quality;
  const add = createPool(300, true);
  const norm = createPool(160, false);
  scene.add(add.points, norm.points);

  /* ---------- Poussière dorée dans la lumière ---------- */
  const DUST = 160;
  const dust = makePoints(DUST, true);
  const dustVel = [];
  for (let i = 0; i < DUST; i++) {
    dust.pos.set([(R() - 0.5) * 26, 0.4 + R() * 8, -8 + R() * 14], i * 3);
    dustVel.push([(R() - 0.5) * 0.05, (R() - 0.3) * 0.04, (R() - 0.5) * 0.05, R() * 10]);
    dust.size[i] = 0.05 + R() * 0.05;
  }
  scene.add(dust.points);
  const dustColor = new THREE.Color('#ffd9a0');

  /* ---------- Lucioles ---------- */
  const FF = 24;
  const ff = makePoints(FF, true);
  scene.add(ff.points);
  const ffAnchors = [new THREE.Vector3(-8.8, 1.6, -5.8), new THREE.Vector3(12.2, 1.6, -6.2), new THREE.Vector3(11, 3, -10)];
  const flies = [];
  const FF_COLORS = [new THREE.Color('#a8fff2'), new THREE.Color('#ffd86b')];
  for (let i = 0; i < FF; i++) {
    flies.push({
      anchor: i % 3,
      phase: R() * Math.PI * 2,
      speed: 0.35 + R() * 0.35,
      rx: 0.8 + R() * 1.4,
      rz: 0.6 + R() * 1.0,
      h: 0.4 + R() * 1.6,
      color: FF_COLORS[i % 5 === 0 ? 1 : 0],
      pos: new THREE.Vector3(),
      mode: 'orbit', // orbit | swarm | gather | crown | caught
      t: 0,
      dur: 0,
      from: new THREE.Vector3(),
      target: new THREE.Vector3(),
      flash: 0,
      respawn: 0,
    });
  }
  const _o = new THREE.Vector3();

  function orbitPos(f, time, out) {
    const a = ffAnchors[f.anchor];
    const t = time * f.speed + f.phase;
    return out.set(a.x + Math.sin(t) * f.rx, a.y + f.h * 0.5 + Math.sin(t * 2) * 0.35, a.z + Math.sin(t * 2) * f.rz * 0.5);
  }
  const ease = (x) => (x < 0.5 ? 2 * x * x : 1 - Math.pow(-2 * x + 2, 2) / 2);

  function updateFireflies(dt, time) {
    const activeCount = Math.max(4, Math.round(FF * q));
    for (let i = 0; i < FF; i++) {
      const f = flies[i];
      let alpha = 0;
      if (i < activeCount) {
        if (f.mode === 'caught') {
          f.respawn -= dt;
          if (f.respawn <= 0) f.mode = 'orbit';
        } else if (f.mode === 'orbit') {
          orbitPos(f, time, f.pos);
          alpha = 1;
        } else {
          f.t += dt;
          const k = Math.min(1, f.t / f.dur);
          if (f.mode === 'swarm') {
            // Tour de la table puis retour à l'ancre.
            const ang = f.phase + k * Math.PI * 2;
            const loop = _o.set(Math.cos(ang) * (9 + Math.sin(i) * 3), 2.2 + Math.sin(k * Math.PI * 3 + i) * 0.8, Math.sin(ang) * 5 - 1);
            const back = orbitPos(f, time, f.target);
            if (k < 0.15) f.pos.lerpVectors(f.from, loop, ease(k / 0.15));
            else f.pos.copy(loop).lerp(back, k > 0.85 ? ease((k - 0.85) / 0.15) : 0);
          } else if (f.mode === 'gather' || f.mode === 'crown') {
            let dest = f.target;
            if (f.mode === 'crown') {
              const ang = f.phase + time * 1.2;
              dest = _o.set(f.target.x + Math.cos(ang) * 1.2, f.target.y + Math.sin(ang * 3) * 0.08, f.target.z + Math.sin(ang) * 1.2);
            } else {
              const ang = f.phase + time * 2;
              dest = _o.set(f.target.x + Math.cos(ang) * 0.5, f.target.y + Math.sin(ang * 2) * 0.2, f.target.z + Math.sin(ang) * 0.5);
            }
            f.pos.lerpVectors(f.from, dest, ease(Math.min(1, k * 3)));
            if (k > 0.85) {
              const back = orbitPos(f, time, f.target.clone());
              f.pos.lerp(back, ease((k - 0.85) / 0.15));
            }
          }
          if (k >= 1) f.mode = 'orbit';
          alpha = 1;
        }
      }
      f.flash = Math.max(0, f.flash - dt * 3);
      const blink = reduced ? 0.8 : 0.35 + 0.65 * Math.pow(Math.max(0, Math.sin(time * (1.3 + f.speed) + f.phase * 4)), 2);
      ff.pos[i * 3] = f.pos.x;
      ff.pos[i * 3 + 1] = f.pos.y;
      ff.pos[i * 3 + 2] = f.pos.z;
      const b = 2.0 + f.flash * 6;
      ff.col[i * 4] = f.color.r * b;
      ff.col[i * 4 + 1] = f.color.g * b;
      ff.col[i * 4 + 2] = f.color.b * b;
      ff.col[i * 4 + 3] = alpha * Math.min(1, blink + f.flash);
      ff.size[i] = alpha ? 0.16 + f.flash * 0.4 : 0;
    }
    ff.geo.attributes.position.needsUpdate = true;
    ff.geo.attributes.aColor.needsUpdate = true;
    ff.geo.attributes.aSize.needsUpdate = true;
  }

  /* ---------- Braises de l'âtre (continu) ---------- */
  const emberOrigin = new THREE.Vector3(-12, 3, -16);
  const emberSpread = new THREE.Vector3(1.2, 0.3, 0.2);
  let emberAcc = 0;
  let emberSize = 0.12;

  function emit(type, position, n = 10, opts = {}) {
    const T = TYPE[type];
    if (!T) return 0;
    const pool = T.pool === 'add' ? add : norm;
    const count = Math.max(1, Math.round(n * (T.pool === 'add' ? q : Math.max(q, 0.5)) * (reduced ? 0.5 : 1)));
    const colors = opts.color ? (Array.isArray(opts.color) ? opts.color : [opts.color]) : T.colors;
    const speed = opts.speed ?? T.speed;
    const up = opts.up ?? T.up;
    const spread = opts.spread ?? 0.1;
    const dir = opts.dir || null;
    for (let i = 0; i < count; i++) {
      const a = R() * Math.PI * 2;
      const sp = speed * (0.4 + R() * 0.8);
      let vx = Math.cos(a) * sp;
      let vy = up * (0.5 + R() * 0.8);
      let vz = Math.sin(a) * sp;
      if (dir) {
        vx = vx * 0.35 + dir.x * speed;
        vy = vy * 0.35 + dir.y * speed;
        vz = vz * 0.35 + dir.z * speed;
      }
      const life = opts.life ?? T.life[0] + R() * (T.life[1] - T.life[0]);
      pool.spawn(
        position.x + (R() - 0.5) * 2 * (spread.x ?? spread),
        position.y + (R() - 0.5) * 2 * (spread.y ?? spread),
        position.z + (R() - 0.5) * 2 * (spread.z ?? spread),
        vx, vy, vz,
        {
          life,
          color: colors[Math.floor(R() * colors.length)],
          alpha: opts.alpha ?? T.alpha ?? 1,
          size: (opts.size ?? T.size) * (0.7 + R() * 0.6),
          gravity: opts.gravity ?? T.gravity,
          drag: opts.drag ?? T.drag,
          grow: T.grow,
          zigzag: opts.zigzag ?? T.zigzag,
          blink: T.blink,
          floor: opts.floor ?? T.floor,
          bright: opts.bright ?? T.bright,
        },
      );
    }
    return count;
  }

  function update(dt, time) {
    add.update(dt, time);
    norm.update(dt, time);
    // Poussière
    const activeDust = Math.round(DUST * q * (reduced ? 0.5 : 1));
    for (let i = 0; i < DUST; i++) {
      const k = i * 3;
      const v = dustVel[i];
      if (!reduced) {
        dust.pos[k] += (v[0] + Math.sin(time * 0.3 + i) * 0.02) * dt;
        dust.pos[k + 1] += v[1] * dt;
        dust.pos[k + 2] += v[2] * dt;
        if (dust.pos[k + 1] > 8.5) dust.pos[k + 1] = 0.4;
        if (dust.pos[k + 1] < 0.3) dust.pos[k + 1] = 8.4;
      }
      const tw = reduced ? 0.6 : 0.4 + 0.6 * Math.max(0, Math.sin(time * 1.7 + v[3]));
      const on = i < activeDust ? 1 : 0;
      dust.col[i * 4] = dustColor.r * 1.4;
      dust.col[i * 4 + 1] = dustColor.g * 1.4;
      dust.col[i * 4 + 2] = dustColor.b * 1.4;
      dust.col[i * 4 + 3] = 0.5 * tw * on;
    }
    dust.geo.attributes.position.needsUpdate = true;
    dust.geo.attributes.aColor.needsUpdate = true;
    if (!dust.sizeSet) {
      dust.geo.attributes.aSize.needsUpdate = true;
      dust.sizeSet = true;
    }
    updateFireflies(dt, time);
    // Braises de l'âtre : 40 en vol en moyenne (15 en basse qualité).
    if (!reduced) {
      emberAcc += dt * 18 * q;
      while (emberAcc > 1) {
        emberAcc -= 1;
        add.spawn(
          emberOrigin.x + (R() - 0.5) * 2 * emberSpread.x,
          emberOrigin.y + (R() - 0.5) * 2 * emberSpread.y,
          emberOrigin.z + (R() - 0.5) * 2 * emberSpread.z,
          (R() - 0.5) * 0.3 * emberSize / 0.12, (0.8 + R() * 0.9) * emberSize / 0.12, 0,
          { life: 1.4 + R() * 1.2, color: TYPE.embers.colors[Math.floor(R() * 3)], alpha: 1, size: emberSize * (0.6 + R() * 0.7), gravity: 0.2, drag: 0.2, zigzag: 0.8, bright: 2.6 },
        );
      }
    }
  }

  function setScale(heightPx, fovDeg) {
    const s = heightPx / (2 * Math.tan(THREE.MathUtils.degToRad(fovDeg) / 2));
    add.mat.uniforms.uScale.value = s;
    norm.mat.uniforms.uScale.value = s;
    dust.mat.uniforms.uScale.value = s;
    ff.mat.uniforms.uScale.value = s;
  }

  const fireflies = {
    count: FF,
    // Positions monde des lucioles visibles : [{ index, position }]
    list() {
      const out = [];
      const activeCount = Math.max(4, Math.round(FF * q));
      for (let i = 0; i < activeCount; i++) if (flies[i].mode !== 'caught') out.push({ index: i, position: flies[i].pos });
      return out;
    },
    // Attrape une luciole : flash, puis elle disparaît et revient au bout de `respawn` secondes.
    catch(i, respawn = 8) {
      const f = flies[i];
      if (!f || f.mode === 'caught') return false;
      emit('sparks', f.pos, 8, { color: ['#a8fff2', '#ffffff'], speed: 0.8, up: 0.6 });
      f.mode = 'caught';
      f.respawn = respawn;
      return true;
    },
    // Volée qui fait le tour de la table puis revient (lanterne).
    release(from, duration = 6) {
      flies.forEach((f) => {
        if (f.mode === 'caught') return;
        f.from.copy(from || f.pos);
        f.mode = 'swarm';
        f.t = 0;
        f.dur = duration * (0.85 + R() * 0.3);
      });
    },
    // Rassemblement autour d'un point (champignons).
    gather(point, duration = 4) {
      flies.forEach((f) => {
        if (f.mode === 'caught') return;
        f.from.copy(f.pos);
        f.target.copy(point);
        f.mode = 'gather';
        f.t = 0;
        f.dur = duration;
      });
    },
    // Couronne au-dessus d'un point (5 lucioles attrapées).
    crown(point, duration = 5) {
      flies.forEach((f) => {
        f.from.copy(f.pos);
        f.target.copy(point);
        f.mode = 'crown';
        f.t = 0;
        f.dur = duration;
      });
    },
    setAnchors(points) {
      points.slice(0, 3).forEach((p, i) => p && ffAnchors[i].copy(p));
    },
  };

  return {
    emit,
    update,
    setScale,
    fireflies,
    setQuality(v) {
      q = v;
    },
    setEmberSource(origin, spread, size) {
      emberOrigin.copy(origin);
      if (spread) emberSpread.copy(spread);
      if (size) emberSize = size;
    },
  };
}
