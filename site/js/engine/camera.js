// Caméra (DESIGN §2.1) : cadrage d'accueil à 42° (52° en portrait), parallaxe souris/gyroscope,
// pan horizontal mobile, vol vers un objet (focus), secousses, plongée dans le coffre.
import * as THREE from 'three';

const BASE_FOV = 35;
const DIVE_FOV = 44;
const DIVE_LOOK = new THREE.Vector3(0, 0.4, 0.05);
const DIVE_DIR = new THREE.Vector3(0, 0.95, 0.31).normalize();
export const DIVE_START = 2.0;
export const T_END = 3.7;
const PORTRAIT_HALF_W = 4.4;
const PORTRAIT_LOOK_Z = 1.2;

const clamp01 = (v) => Math.max(0, Math.min(1, v));
const seg = (t, a, b) => clamp01((t - a) / (b - a));
const inOut = (x) => (x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2);

function hfovTan(fov, aspect) {
  return Math.tan(THREE.MathUtils.degToRad(fov) / 2) * aspect;
}

// Coordonnées écran normalisées d'un point vu depuis pos → look.
const _f = new THREE.Vector3();
const _r = new THREE.Vector3();
const _u = new THREE.Vector3();
const _d = new THREE.Vector3();
function ndc(p, pos, look, fov, aspect) {
  _f.subVectors(look, pos).normalize();
  _r.crossVectors(_f, THREE.Object3D.DEFAULT_UP).normalize();
  _u.crossVectors(_r, _f);
  _d.subVectors(p, pos);
  const z = _d.dot(_f);
  const t = Math.tan(THREE.MathUtils.degToRad(fov) / 2);
  return { x: _d.dot(_r) / (z * t * aspect), y: _d.dot(_u) / (z * t), z };
}

export function createCameraRig(camera, { reduced = false, resolveTarget = () => null } = {}) {
  camera.fov = BASE_FOV;
  camera.near = 0.1;
  camera.far = 200;

  const st = {
    aspect: 1,
    portrait: false,
    elev: 42,
    look: new THREE.Vector3(0, 0.5, 0.8),
    dir: new THREE.Vector3(),
    dist: 30,
    diveDist: 6,
    pan: 0,
    panTarget: 0,
    pointer: new THREE.Vector2(),
    parallax: new THREE.Vector2(),
    gyro: null,
  };

  const pose = { pos: new THREE.Vector3(), look: new THREE.Vector3(), fov: BASE_FOV };
  const fly = { active: false, t: 0, dur: 0.8, from: { pos: new THREE.Vector3(), look: new THREE.Vector3(), fov: BASE_FOV } };
  let focusId = null;
  let focusOpts = {};
  const shakeSt = { force: 0, dur: 0, t: 0 };

  function solveDistance() {
    st.portrait = st.aspect < 0.9;
    st.elev = st.portrait ? 52 : 42;
    st.look.set(0, 0.5, st.portrait ? PORTRAIT_LOOK_Z : 0.8);
    const e = THREE.MathUtils.degToRad(st.elev);
    st.dir.set(0, Math.sin(e), Math.cos(e));
    const posAt = (d) => _p.copy(st.dir).multiplyScalar(d).add(st.look);
    const _p = new THREE.Vector3();
    const search = (ok) => {
      let lo = 4;
      let hi = 120;
      for (let i = 0; i < 40; i++) {
        const mid = (lo + hi) / 2;
        if (ok(mid)) hi = mid; else lo = mid;
      }
      return hi;
    };
    if (!st.portrait) {
      // Le bord arrière de la table (z = -9) à 20 % du haut de l'image : le décor occupe la bande haute.
      const back = new THREE.Vector3(0, 0, -9);
      const dY = search((d) => ndc(back, posAt(d), st.look, BASE_FOV, st.aspect).y <= 0.56);
      // Les rangs d'objets restent dans le cadre.
      const pts = [new THREE.Vector3(14, 0.5, -6.5), new THREE.Vector3(-14, 0.5, -6.5), new THREE.Vector3(10, 0.3, 5.5), new THREE.Vector3(-10, 0.3, 5.5)];
      const dX = search((d) => pts.every((p) => Math.abs(ndc(p, posAt(d), st.look, BASE_FOV, st.aspect).x) <= 0.97));
      st.dist = Math.max(dY, dX);
    } else {
      // Portrait : cadrage sur le coffre, assez large pour que les objets voisins (livre, bougeoir,
      // bourse, dés) entrent dans le champ et racontent le monde sous le coffre.
      const W = PORTRAIT_HALF_W;
      const pts = [new THREE.Vector3(W, 0, 2), new THREE.Vector3(-W, 0, 2), new THREE.Vector3(W, 3.4, -1.9), new THREE.Vector3(-W, 3.4, -1.9)];
      st.dist = search((d) => pts.every((p) => Math.abs(ndc(p, posAt(d), st.look, BASE_FOV, st.aspect).x) <= 0.9));
    }
    st.diveDist = Math.max(5.2, 2.6 / hfovTan(DIVE_FOV, st.aspect));
  }

  function homePose(out, withParallax = true) {
    out.look.copy(st.look);
    out.look.x += st.pan;
    out.pos.copy(st.dir).multiplyScalar(st.dist).add(out.look);
    if (withParallax) {
      out.pos.x += st.parallax.x * 0.9;
      out.pos.y += st.parallax.y * 0.5;
    }
    out.fov = BASE_FOV;
    return out;
  }

  const _tp = { pos: new THREE.Vector3(), look: new THREE.Vector3(), fov: BASE_FOV };
  function targetPose(out) {
    if (focusId) {
      const t = resolveTarget(focusId);
      if (t) {
        const e = THREE.MathUtils.degToRad(focusOpts.elevation ?? 55);
        const d = focusOpts.distance ?? THREE.MathUtils.clamp(t.size * 2.2 + 3, 5, 14);
        out.look.copy(t.center);
        out.pos.set(t.center.x, t.center.y + Math.sin(e) * d, t.center.z + Math.cos(e) * d);
        out.pos.x += st.parallax.x * 0.25;
        out.pos.y += st.parallax.y * 0.15;
        out.fov = BASE_FOV;
        return out;
      }
    }
    return homePose(out);
  }

  const _s = new THREE.Vector3();
  function update(dt, T) {
    if (!reduced) st.parallax.lerp(st.pointer, Math.min(1, dt * 2.5));
    st.pan += (st.panTarget - st.pan) * Math.min(1, dt * 6);
    targetPose(_tp);
    if (fly.active) {
      fly.t += dt;
      const k = inOut(clamp01(fly.t / fly.dur));
      pose.pos.lerpVectors(fly.from.pos, _tp.pos, k);
      pose.look.lerpVectors(fly.from.look, _tp.look, k);
      pose.fov = fly.from.fov + (_tp.fov - fly.from.fov) * k;
      if (fly.t >= fly.dur) fly.active = false;
    } else {
      pose.pos.copy(_tp.pos);
      pose.look.copy(_tp.look);
      pose.fov = _tp.fov;
    }
    // Plongée dans le coffre (chronologie).
    const c = inOut(seg(T, DIVE_START, T_END));
    if (c > 0) {
      _s.copy(DIVE_DIR).multiplyScalar(st.diveDist).add(DIVE_LOOK);
      camera.position.lerpVectors(pose.pos, _s, c);
      _s.lerpVectors(pose.look, DIVE_LOOK, c);
      camera.fov = pose.fov + (DIVE_FOV - pose.fov) * c;
    } else {
      camera.position.copy(pose.pos);
      _s.copy(pose.look);
      camera.fov = pose.fov;
    }
    // Secousse.
    if (shakeSt.t < shakeSt.dur) {
      shakeSt.t += dt;
      const k = 1 - shakeSt.t / shakeSt.dur;
      const f = shakeSt.force * k * k * 0.25;
      camera.position.x += (Math.random() - 0.5) * f;
      camera.position.y += (Math.random() - 0.5) * f;
      _s.x += (Math.random() - 0.5) * f * 0.3;
    }
    camera.updateProjectionMatrix();
    camera.lookAt(_s);
  }

  function snapshotFrom() {
    fly.from.pos.copy(pose.pos);
    fly.from.look.copy(pose.look);
    fly.from.fov = pose.fov;
  }

  const rig = {
    resize(w, h) {
      st.aspect = w / h;
      camera.aspect = st.aspect;
      solveDistance();
      camera.updateProjectionMatrix();
      if (!fly.active) targetPose(pose);
    },
    // Pose d'accueil sans parallaxe ni pan (sert au placement des plaques de fond).
    home() {
      const o = { pos: new THREE.Vector3(), look: new THREE.Vector3(), fov: BASE_FOV };
      const pan = st.pan;
      st.pan = 0;
      homePose(o, false);
      st.pan = pan;
      return o;
    },
    get portrait() {
      return st.portrait;
    },
    update,
    setPointer(nx, ny) {
      st.pointer.set(THREE.MathUtils.clamp(nx, -1, 1), THREE.MathUtils.clamp(ny, -1, 1));
    },
    focus(id, opts = {}) {
      if (id === focusId) return;
      snapshotFrom();
      focusId = id || null;
      focusOpts = opts;
      fly.dur = reduced ? 0.001 : opts.duration ?? 0.8;
      fly.t = 0;
      fly.active = true;
    },
    get focused() {
      return focusId;
    },
    setPan(x) {
      st.panTarget = THREE.MathUtils.clamp(x, -9, 9);
      return st.panTarget;
    },
    get pan() {
      return st.panTarget;
    },
    shake(force = 1, duration = 0.4) {
      if (reduced) return;
      shakeSt.force = force;
      shakeSt.dur = duration;
      shakeSt.t = 0;
    },
    // Gyroscope (mobile) : à appeler dans un geste utilisateur pour iOS.
    async enableGyro() {
      if (reduced || st.gyro || typeof DeviceOrientationEvent === 'undefined') return false;
      try {
        if (typeof DeviceOrientationEvent.requestPermission === 'function') {
          const r = await DeviceOrientationEvent.requestPermission();
          if (r !== 'granted') return false;
        }
      } catch {
        return false;
      }
      let base = null;
      st.gyro = (e) => {
        if (e.beta == null || e.gamma == null) return;
        if (!base) base = { b: e.beta, g: e.gamma };
        rig.setPointer((e.gamma - base.g) / 20, (e.beta - base.b) / 20);
      };
      window.addEventListener('deviceorientation', st.gyro);
      return true;
    },
  };
  return rig;
}
