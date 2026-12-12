// Éclairage de la taverne (DESIGN §1.4) : key « lustre », fill, contre-jour lunaire, âtre,
// 3 bougies, lanterne, champignons ; scintillement, ancrage sur les nœuds des assets, API bougies/flare.
import * as THREE from 'three';
import { createFlame, FLAME_COLORS } from './flames.js';

export function createLighting(scene, preset) {
  const lights = {};
  const flames = {};
  const anchors = {}; // nom → () => Vector3 monde (ou null)
  const base = {}; // intensité de référence
  const flares = {};
  const dim = { value: 1 }; // assombrissement global (easter egg des bougies)

  const add = (name, light, intensity) => {
    lights[name] = light;
    base[name] = intensity;
    light.intensity = intensity;
    scene.add(light);
    return light;
  };

  const key = add('key', new THREE.DirectionalLight('#ffd6a0', 2.2), 2.2);
  key.position.set(-4, 16, 9);
  key.target.position.set(0, 0, -0.5);
  scene.add(key.target);
  key.castShadow = true;
  key.shadow.mapSize.set(preset.keyShadow, preset.keyShadow);
  Object.assign(key.shadow.camera, { left: -17, right: 17, top: 13, bottom: -13, near: 2, far: 45 });
  key.shadow.bias = -0.0004;
  key.shadow.normalBias = 0.025;
  key.shadow.radius = 3;

  add('fill', new THREE.HemisphereLight('#6b4a8a', '#2a1608', 0.55), 0.55);

  const moon = add('moon', new THREE.DirectionalLight('#7f9fff', 1.3), 1.3);
  moon.position.set(12, 9, -16);

  const hearth = add('hearth', new THREE.PointLight('#ff7a2e', 90, 0, 2), 90);
  hearth.position.set(-12, 4, -14);

  for (let i = 0; i < 3; i++) {
    const l = add(`candle${i}`, new THREE.PointLight('#ffb35c', 16, 0, 2), 16);
    l.position.set(4.6 + (i - 1) * 0.7, 2.4, -4.8);
    const f = createFlame({ width: 0.26, height: 0.5, seed: i * 0.37 + 0.1, glowSize: 1.6 });
    flames[`candle${i}`] = f;
    scene.add(f.object);
  }
  const candleShadow = lights.candle1;
  candleShadow.shadow.mapSize.set(1024, 1024);
  candleShadow.shadow.bias = -0.003;
  candleShadow.shadow.radius = 4;
  candleShadow.shadow.camera.near = 0.2;
  candleShadow.shadow.camera.far = 30;
  candleShadow.castShadow = preset.pointShadow;

  const lantern = add('lantern', new THREE.PointLight('#ffc46b', 14, 0, 2), 14);
  lantern.position.set(-8.8, 1.2, -5.8);
  flames.lantern = createFlame({ width: 0.22, height: 0.42, seed: 0.77, glowSize: 1.8, glowColor: '#ffc46b', glowOpacity: 0.6 });
  scene.add(flames.lantern.object);

  const shrooms = add('mushrooms', new THREE.PointLight('#4fe3d0', 4, 0, 2), 4);
  shrooms.position.set(12.2, 1.8, -6.2);

  // Bougies : état voulu (allumée / soufflée), avec transition.
  const candleOn = [1, 1, 1];
  const candleLevel = [1, 1, 1];

  const _v = new THREE.Vector3();

  function update(dt, time, camera, reduced) {
    for (const name in anchors) {
      const p = anchors[name]();
      if (!p) continue;
      if (lights[name]) lights[name].position.copy(p);
      if (flames[name]) flames[name].object.position.copy(p);
      if (name.startsWith('candle') && lights[name]) lights[name].position.y += 0.25;
    }
    const flick = (seed) => (reduced ? 1 : 0.86 + 0.08 * Math.sin(time * 9.3 + seed) + 0.05 * Math.sin(time * 23.7 + 1.3 * seed) + 0.04 * Math.sin(time * 4.1 + seed * 2));
    for (const name in flares) {
      const fl = flares[name];
      fl.t += dt;
      if (fl.t >= fl.dur) delete flares[name];
    }
    const flareMul = (name) => {
      const fl = flares[name];
      if (!fl) return 1;
      const k = 1 - fl.t / fl.dur;
      return 1 + fl.force * k * k;
    };
    for (let i = 0; i < 3; i++) {
      candleLevel[i] += (candleOn[i] - candleLevel[i]) * Math.min(1, dt * (candleOn[i] ? 5 : 9));
      const name = `candle${i}`;
      lights[name].intensity = base[name] * candleLevel[i] * flick(i + 1) * flareMul(name);
      flames[name].target = candleOn[i] * flareMul(name);
    }
    lights.hearth.intensity = base.hearth * (reduced ? 1 : 0.8 + 0.12 * Math.sin(time * 5.1) + 0.08 * Math.sin(time * 13.3 + 0.7) + 0.06 * Math.sin(time * 2.3)) * flareMul('hearth');
    lights.lantern.intensity = base.lantern * flick(7) * flareMul('lantern');
    flames.lantern.target = flareMul('lantern');
    lights.mushrooms.intensity = base.mushrooms * (reduced ? 1 : 0.85 + 0.15 * Math.sin(time * 1.3)) * flareMul('mushrooms');
    lights.key.intensity = base.key * dim.value * flareMul('key');
    lights.fill.intensity = base.fill * (0.45 + 0.55 * dim.value) * flareMul('fill');
    lights.moon.intensity = base.moon * (1 + (1 - dim.value) * 0.6) * flareMul('moon');
    for (const name in flames) flames[name].update(dt, time, camera, reduced);
    if (lights.chest && flares.chest) lights.chest.userData.flare = flareMul('chest');
    _v.set(0, 0, 0);
  }

  return {
    lights,
    flames,
    dim,
    update,
    // Ancre une lumière (et sa flamme) sur une position monde recalculée à chaque frame.
    anchor(name, fn) {
      anchors[name] = fn;
    },
    // Ajoute une lumière gérée ailleurs (ex. intérieur du coffre) pour qu'elle réponde à flare().
    register(name, light) {
      lights[name] = light;
    },
    get(name) {
      return lights[name] || null;
    },
    candle(i, on) {
      if (i < 0 || i > 2) return;
      candleOn[i] = on ? 1 : 0;
    },
    candleState(i) {
      return candleOn[i] === 1;
    },
    flare(name, force = 1.5, duration = 0.8) {
      flares[name] = { force, dur: Math.max(0.05, duration), t: 0 };
    },
    flareMul(name) {
      const fl = flares[name];
      if (!fl) return 1;
      const k = 1 - fl.t / fl.dur;
      return 1 + fl.force * k * k;
    },
    setFlameColors(colors) {
      for (const name in flames) flames[name].setColors(colors || FLAME_COLORS.candle);
    },
    applyPreset(p) {
      key.shadow.mapSize.set(p.keyShadow, p.keyShadow);
      if (key.shadow.map) {
        key.shadow.map.dispose();
        key.shadow.map = null;
      }
      candleShadow.castShadow = p.pointShadow;
      if (!p.pointShadow && candleShadow.shadow.map) {
        candleShadow.shadow.map.dispose();
        candleShadow.shadow.map = null;
      }
    },
  };
}
