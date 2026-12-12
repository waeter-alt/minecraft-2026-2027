// Cadre portrait (demande de Duncan) : un cadre posé sur la table. Chaque clic joue la voix
// suivante (3 en boucle) et le cadre pivote sur son chevalet pour montrer la photo suivante.
// Hors curiosités : il ne change pas le compteur x/21. La voix se joue même son coupé, car le
// clic est explicite et c'est tout l'intérêt du cadre.
import * as THREE from 'three';

const BASE = 'assets/portrait/';
const PHOTOS = ['photo_1.webp', 'photo_2.webp', 'photo_3.webp'];
const VOICES = ['voix_1.mp3', 'voix_2.mp3', 'voix_3.mp3'];
// Entre le bougeoir et le sablier, hors de l'axe du titre : au centre, le haut du cadre passait sous le sous-titre.
const POS = new THREE.Vector3(6.4, 0, -7.0);
const SCALE = 1.35;
const W = 1.2; // photo 3:4
const H = 1.6;
const B = 0.16; // largeur de la moulure
const TILT = -0.26; // inclinaison du chevalet

function box(w, h, d, mat, x, y, z) {
  const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), mat);
  m.position.set(x, y, z);
  m.castShadow = true;
  return m;
}

export default function portraitProp({ engine, audio }) {
  const loader = new THREE.TextureLoader();
  const textures = PHOTOS.map((f) => {
    const t = loader.load(BASE + f);
    t.colorSpace = THREE.SRGBColorSpace;
    t.anisotropy = 4;
    return t;
  });
  const voices = VOICES.map((f) => {
    const a = new Audio(BASE + f);
    a.preload = 'auto';
    a.volume = 0.95;
    return a;
  });

  const wood = new THREE.MeshStandardMaterial({ color: '#5a3216', roughness: 0.62, metalness: 0.05 });
  const gold = new THREE.MeshStandardMaterial({ color: '#e2b04a', roughness: 0.32, metalness: 0.85, emissive: '#3a2406', emissiveIntensity: 0.4 });
  const photoMat = new THREE.MeshStandardMaterial({ map: textures[0], roughness: 0.55, metalness: 0 });

  // Le cadre pivote autour de son axe vertical pour changer de photo ; le chevalet reste fixe.
  const group = new THREE.Group();
  const swivel = new THREE.Group();
  const frame = new THREE.Group();
  frame.rotation.x = TILT;
  swivel.add(frame);
  group.add(swivel);

  const cy = H / 2 + B + 0.02;
  const d = 0.12;
  // moulure en bois, liseré doré à l'intérieur, coins dorés
  frame.add(box(W + 2 * B, B, d, wood, 0, cy - H / 2 - B / 2, 0));
  frame.add(box(W + 2 * B, B, d, wood, 0, cy + H / 2 + B / 2, 0));
  frame.add(box(B, H, d, wood, -W / 2 - B / 2, cy, 0));
  frame.add(box(B, H, d, wood, W / 2 + B / 2, cy, 0));
  const g = 0.035;
  frame.add(box(W + 2 * g, g, d + 0.02, gold, 0, cy - H / 2 - g / 2, 0.005));
  frame.add(box(W + 2 * g, g, d + 0.02, gold, 0, cy + H / 2 + g / 2, 0.005));
  frame.add(box(g, H, d + 0.02, gold, -W / 2 - g / 2, cy, 0.005));
  frame.add(box(g, H, d + 0.02, gold, W / 2 + g / 2, cy, 0.005));
  for (const sx of [-1, 1]) for (const sy of [-1, 1]) {
    frame.add(box(0.2, 0.2, d + 0.05, gold, sx * (W / 2 + B / 2), cy + sy * (H / 2 + B / 2), 0.01));
  }
  // dos + photo des deux côtés (le pivot montre le dos un court instant)
  frame.add(box(W + 0.02, H + 0.02, 0.03, wood, 0, cy, -0.04));
  const photo = new THREE.Mesh(new THREE.PlaneGeometry(W, H), photoMat);
  photo.position.set(0, cy, 0.022);
  frame.add(photo);
  // petit cartouche doré sous la photo
  frame.add(box(0.5, 0.09, 0.03, gold, 0, cy - H / 2 - B / 2, d / 2 + 0.01));
  // chevalet : patte arrière
  const leg = box(0.1, 1.6, 0.08, wood, 0, 0.75, -0.78);
  leg.rotation.x = 0.36;
  group.add(leg);

  frame.scale.setScalar(SCALE);
  leg.scale.setScalar(SCALE);
  leg.position.multiplyScalar(SCALE);
  group.position.copy(POS);
  engine.scene.add(group);
  engine.register('portrait', group, {
    label: 'Le portrait',
    hint: 'Clic : lui parler',
    footprint: [(W + 2 * B) * SCALE, (H + 2 * B + 0.1) * SCALE, 1.2],
    lift: 0.12,
    shadow: true,
  });

  let index = 0; // photo affichée et prochaine voix
  let spin = null; // { t, swapped }
  let current = null;

  engine.onTick((dt) => {
    if (!spin) return;
    spin.t = Math.min(1, spin.t + dt / (engine.reducedMotion ? 0.01 : 0.55));
    const e = spin.t < 0.5 ? 2 * spin.t * spin.t : 1 - Math.pow(-2 * spin.t + 2, 2) / 2;
    swivel.rotation.y = e * Math.PI * 2;
    if (!spin.swapped && spin.t >= 0.25) {
      photoMat.map = textures[index];
      photoMat.needsUpdate = true;
      spin.swapped = true;
    }
    if (spin.t >= 1) {
      swivel.rotation.y = 0;
      spin = null;
    }
  });

  return {
    ids: ['portrait'],
    curiosity: null,
    click() {
      if (current) {
        current.pause();
        current.currentTime = 0;
      }
      current = voices[index];
      current.currentTime = 0;
      current.play().catch(() => {});
      index = (index + 1) % PHOTOS.length;
      spin = { t: 0, swapped: false };
      const p = POS.clone().setY(2.5);
      engine.fx.emit('sparks', p, 14, { color: ['#ffd98a', '#fff1c4'], speed: 1.1, up: 0.9, life: 0.7, size: 0.07 });
      if (audio && audio.play) audio.play('magic');
    },
  };
}
