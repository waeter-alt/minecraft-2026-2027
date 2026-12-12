// Renderer WebGL + chaîne de post-process (DESIGN §1.4 tone mapping, §1.5 passes).
import * as THREE from 'three';
import { EffectComposer } from 'three/addons/postprocessing/EffectComposer.js';
import { RenderPass } from 'three/addons/postprocessing/RenderPass.js';
import { UnrealBloomPass } from 'three/addons/postprocessing/UnrealBloomPass.js';
import { ShaderPass } from 'three/addons/postprocessing/ShaderPass.js';
import { OutputPass } from 'three/addons/postprocessing/OutputPass.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import { GradeShader } from './postfx.js';

export function hasWebGL() {
  try {
    const c = document.createElement('canvas');
    return !!(window.WebGL2RenderingContext && c.getContext('webgl2'));
  } catch {
    return false;
  }
}

export function createRenderer(canvas, preset) {
  const renderer = new THREE.WebGLRenderer({
    canvas,
    antialias: false, // l'anticrénelage vient du MSAA de la cible du composer
    powerPreference: 'high-performance',
    stencil: false,
  });
  renderer.setPixelRatio(preset.pixelRatio);
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.NeutralToneMapping;
  renderer.toneMappingExposure = 1.0;
  renderer.shadowMap.enabled = true;
  renderer.shadowMap.type = THREE.PCFSoftShadowMap;
  return renderer;
}

export function createEnvironment(renderer) {
  const pmrem = new THREE.PMREMGenerator(renderer);
  const env = pmrem.fromScene(new RoomEnvironment(), 0.04).texture;
  pmrem.dispose();
  return env;
}

export function createComposer(renderer, scene, camera, preset) {
  const size = renderer.getSize(new THREE.Vector2());
  const target = new THREE.WebGLRenderTarget(size.x, size.y, {
    type: THREE.HalfFloatType,
    samples: preset.msaa,
  });
  const composer = new EffectComposer(renderer, target);
  composer.setPixelRatio(preset.pixelRatio);

  const renderPass = new RenderPass(scene, camera);
  composer.addPass(renderPass);

  const bloom = new UnrealBloomPass(new THREE.Vector2(size.x, size.y), preset.bloomStrength, 0.6, 0.85);
  // Basse qualité : bloom en demi-résolution.
  const baseSetSize = bloom.setSize.bind(bloom);
  bloom.userData = { scale: preset.bloomScale };
  bloom.setSize = (w, h) => baseSetSize(Math.max(1, Math.round(w * bloom.userData.scale)), Math.max(1, Math.round(h * bloom.userData.scale)));
  composer.addPass(bloom);

  const grade = new ShaderPass(GradeShader);
  grade.uniforms.uGrain.value = preset.grain ? 0.02 : 0;
  composer.addPass(grade);

  composer.addPass(new OutputPass());

  function setSize(w, h, pixelRatio) {
    renderer.setPixelRatio(pixelRatio);
    renderer.setSize(w, h, false);
    composer.setPixelRatio(pixelRatio);
    composer.setSize(w, h);
    grade.uniforms.uAspect.value = w / h;
    grade.uniforms.uRes.value.set(w * pixelRatio, h * pixelRatio);
  }

  // Applique un autre niveau de qualité sans recharger la page.
  function applyPreset(p, w, h) {
    for (const rt of [composer.renderTarget1, composer.renderTarget2]) {
      rt.samples = p.msaa;
      rt.dispose();
    }
    bloom.strength = p.bloomStrength;
    bloom.userData.scale = p.bloomScale;
    grade.uniforms.uGrain.value = p.grain ? 0.02 : 0;
    setSize(w, h, p.pixelRatio);
  }

  return { composer, renderPass, bloom, grade, setSize, applyPreset };
}
