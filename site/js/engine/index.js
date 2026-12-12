/* =============================================================================
   Moteur de rendu du site (lot B) — point d'entrée et API pour l'intégration (lot C).
   Référence : site/DESIGN.md §1.3–1.5, §2.1, §2.3, §2.4, §4.1–4.7.

   const engine = await createEngine({ canvas, manifestUrl?, quality? });

   Scène
     engine.scene, engine.camera, engine.renderer   objets Three.js (r170)
     engine.ready                  promesse : assets critiques (coffre, table, fond) prêts ou remplacés
     engine.onProgress(cb)         cb(chargés, total) à chaque asset terminé (succès ou repli)
     engine.onAsset(cb)            cb(id, { placeholder, root, content }) quand un asset est posé ou remplacé
     engine.manifest               le manifeste lu (site/assets/manifest.json)

   Objets
     engine.get(id)                Object3D racine d'un asset (GLB ou placeholder) ; c'est lui qu'on
                                   déplace/tourne. L'enfant « lifter » porte le soulèvement de survol.
     engine.node(id, name)         nœud nommé d'un asset (manifest.models[].nodes), ou null s'il manque
     engine.info(id)               { id, label, hint, interactive, footprint } pour l'info-bulle
     engine.list()                 ids interactifs (pour la liste clavier « Objets de la table »)
     engine.register(id, object3D, { label, hint, footprint:[l,h,p], lift, shadow, rim })
                                   rend un objet maison cliquable/survolable (rim + soulèvement + pick) ;
                                   l'objet doit déjà être dans la scène. Renvoie l'enregistrement.
     engine.pick(clientX, clientY, { includeStatic })
                                   { id, node, point, instanceId, index } de l'objet interactif sous le
                                   pointeur, ou null. Ids spéciaux : 'hearth' et 'window' (décor),
                                   'firefly' (avec index de luciole). includeStatic : renvoie aussi
                                   { id: 'table', point } quand on clique le bois nu.
     engine.setHover(id | null)    rim doré pulsé + soulèvement 0,06–0,12 sur l'objet survolé
     engine.mapPoint(u, v)         position monde d'un point (u, v) de la carte (hotspots_uv du manifeste)

   Coffre
     engine.chest.open({ instant, special })   special : ouverture par la clé (éclat doré en plus)
     engine.chest.close({ instant })
     engine.chest.state            'closed' | 'opening' | 'open' | 'closing'
     engine.chest.onChange(cb)     cb(state) ; renvoie une fonction de désabonnement
     engine.chest.T, T_END         temps courant de la chronologie (0 → 3.7)
     engine.chest.freeze(t)        fige la chronologie (outil ?t=)
     engine.chest.setGolden(bool), setGemColor(hex|null), keyholeWorld(), sealWorld()

   Caméra (méthodes ajoutées à engine.camera)
     engine.camera.focus(id | null, { duration = 0.8, distance, elevation })   vol vers un objet / retour
     engine.camera.setPan(x)       pan horizontal, x ∈ [-9, 9] (glissé mobile)
     engine.camera.shake(force, durée)
     engine.camera.setPointer(nx, ny)  parallaxe (-1..1) ; enableGyro() dans un geste utilisateur (iOS)

   Lumières
     engine.lights.candle(i, on)   bougies 0..2 (fumée automatique quand on souffle)
     engine.lights.candleState(i)
     engine.lights.flare(name, force, durée)   'key' | 'fill' | 'moon' | 'hearth' | 'candle0..2'
                                   | 'lantern' | 'mushrooms' | 'chest'
     engine.lights.dim(k)          assombrit la pièce (k ∈ [0, 1], 1 = normal) — easter egg des bougies
     engine.lights.setFlameColors(colors | null)   ex. FLAME_COLORS.gold (easter egg « kodistan »)

   Effets
     engine.fx.emit(type, position, n, opts)   'sparks' | 'smoke' | 'bubbles' | 'foam' | 'spores'
                                   | 'fireflies' | 'embers' | 'shards' ; opts : color (hex ou liste),
                                   speed, up, spread (nombre ou {x,y,z}), life, size, dir (Vector3),
                                   gravity, floor
     engine.fx.fireflies           list(), catch(i), release(from, durée), gather(point, durée),
                                   crown(point, durée)
     engine.bg.hotspot(name)       'hearth' | 'window' | 'moon' | 'chandelier' | 'shelves' | 'banner_1'
                                   | 'banner_2' → position monde (Vector3) sur la plaque de fond
     engine.bg.shootingStar(), engine.bg.roar(force)

   Boucle et qualité
     engine.onTick(cb)             cb(dt, time) à chaque frame ; renvoie une fonction de désabonnement
     engine.advance(s)             avance la simulation de s secondes sans rendre (tests)
     engine.setLowPower(bool)      un rendu sur quatre (fenêtre de lecture ouverte), simulation intacte
     engine.quality                'high' | 'low' ; engine.setQuality(level)
     engine.reducedMotion          true si prefers-reduced-motion
   ============================================================================= */
import * as THREE from 'three';
import { MANIFEST_URL, URL_OPTS, REDUCED_MOTION } from '../config.js';
import { detectQuality, presetFor, createFpsMonitor } from './quality.js';
import { hasWebGL, createRenderer, createEnvironment, createComposer } from './renderer.js';
import { createLighting } from './lighting.js';
import { createParticles } from './particles.js';
import { createContactShadows } from './shadows.js';
import { createBackground } from './background.js';
import { createCameraRig } from './camera.js';
import { createChest } from './chest.js';
import { buildFallbackChest } from './fallback-chest.js';
import { loadManifest, shouldLoad, byPriority, loadGLB, loadTexture, buildPlaceholder, worldToLocalXZ, mapUvToLocal } from './assets.js';
import { createRimUniforms, prepareObject, setEnvironment, startFade, RIM_REST, RIM_HOVER, FALLBACK, bevelCylinderGeometry } from './materials.js';
import { FLAME_COLORS } from './flames.js';

export { FLAME_COLORS };

const BG_LABELS = {
  hearth: { label: 'La cheminée', hint: 'Clic : attiser le feu' },
  window: { label: 'La fenêtre', hint: 'Clic : fais un vœu…' },
  firefly: { label: 'Une luciole', hint: "Clic : l'attraper" },
};

export async function createEngine({ canvas, manifestUrl = MANIFEST_URL, quality = URL_OPTS.quality, allAssets = URL_OPTS.allAssets, reducedMotion = REDUCED_MOTION } = {}) {
  if (!hasWebGL()) throw new Error('no-webgl');
  const reduced = !!reducedMotion;
  const forced = quality === 'low' || quality === 'high';
  let level = detectQuality(quality);
  let preset = presetFor(level);

  const renderer = createRenderer(canvas, preset);
  const scene = new THREE.Scene();
  scene.background = new THREE.Color('#0d0704');
  setEnvironment(createEnvironment(renderer));

  const camera = new THREE.PerspectiveCamera(35, 1, 0.1, 200);
  const post = createComposer(renderer, scene, camera, preset);
  const lighting = createLighting(scene, preset);
  const fx = createParticles(scene, { quality: preset.particles, reduced });
  const shadows = createContactShadows(scene);
  const bg = createBackground(scene, { reduced });

  /* ---------- Registre des objets ---------- */
  const records = new Map();
  const tickers = new Set();
  const progressCbs = new Set();
  const assetCbs = new Set();
  const fades = [];

  function makeRecord(id, root, { entry = null, label = '', hint = '', interactive = true, footprint = [1, 1, 1], lift, rim = true, shadow = true, canHover = null } = {}) {
    const lifter = new THREE.Group();
    lifter.name = `${id}_lifter`;
    root.add(lifter);
    const rec = {
      id,
      entry,
      root,
      lifter,
      content: null,
      label,
      hint,
      interactive,
      footprint,
      lift: lift ?? THREE.MathUtils.clamp(0.06 + footprint[1] * 0.02, 0.06, 0.12),
      hover: 0,
      hoverTarget: 0,
      rim: createRimUniforms(),
      useRim: rim,
      nodes: new Map(),
      shadow: null,
      shadowWanted: shadow,
      placeholder: true,
      canHover,
      box: new THREE.Box3(),
    };
    if (!rim) rec.rim.uRimStrength.value = 0;
    records.set(id, rec);
    return rec;
  }

  function indexNodes(rec) {
    rec.nodes.clear();
    const wanted = rec.entry && rec.entry.nodes ? Object.keys(rec.entry.nodes) : [];
    rec.root.traverse((o) => {
      if (o.name && (wanted.includes(o.name) || !rec.nodes.has(o.name))) rec.nodes.set(o.name, o);
    });
  }

  function setContent(rec, content, { placeholder, fade = false } = {}) {
    if (rec.content) rec.lifter.remove(rec.content);
    rec.content = content;
    rec.placeholder = placeholder;
    if (content) {
      rec.lifter.add(content);
      prepareObject(content, rec.rim, { owner: rec.id });
      if (fade && !reduced) fades.push({ ctrl: startFade(content), t: 0, t0: performance.now() });
    }
    indexNodes(rec);
    for (const cb of assetCbs) cb(rec.id, { placeholder, root: rec.root, content });
  }

  /* ---------- Sol sous la table ---------- */
  {
    const floorMat = FALLBACK.darkWood().clone();
    floorMat.map = floorMat.map.clone();
    floorMat.map.repeat.set(30, 30);
    floorMat.color = new THREE.Color(0.45, 0.4, 0.38);
    const floor = new THREE.Mesh(new THREE.PlaneGeometry(160, 160), floorMat);
    floor.rotation.x = -Math.PI / 2;
    floor.position.y = -7;
    floor.receiveShadow = false;
    floor.name = 'floor';
    scene.add(floor);
  }

  /* ---------- Coffre ---------- */
  const chestRoot = new THREE.Group();
  chestRoot.name = 'chest';
  scene.add(chestRoot);
  let chestRec = null;
  const chest = createChest({
    root: null,
    lighting,
    fx,
    reduced,
    getHover: () => (chestRec ? chestRec.hover : 0),
    onBurst: ({ special }) => rigApi.shake(special ? 0.6 : 0.25, special ? 0.6 : 0.35),
  });

  /* ---------- Caméra ---------- */
  const _c = new THREE.Vector3();
  function resolveTarget(id) {
    const rec = records.get(id);
    if (!rec) return null;
    rec.box.setFromObject(rec.root);
    if (rec.box.isEmpty()) return null;
    rec.box.getCenter(_c);
    const size = rec.box.getSize(new THREE.Vector3());
    return { center: _c.clone(), size: Math.max(size.x, size.z, size.y) };
  }
  const rigApi = createCameraRig(camera, { reduced, resolveTarget });
  // Ces méthodes remplacent volontairement le champ numérique `camera.focus` (stéréo), inutilisé ici.
  Object.assign(camera, {
    focus: (id, opts) => rigApi.focus(id, opts),
    setPan: (x) => rigApi.setPan(x),
    shake: (f, d) => rigApi.shake(f, d),
    setPointer: (x, y) => rigApi.setPointer(x, y),
    enableGyro: () => rigApi.enableGyro(),
  });
  Object.defineProperty(camera, 'pan', { get: () => rigApi.pan });

  /* ---------- Manifeste ---------- */
  const manifest = await loadManifest(manifestUrl);
  const base = new URL(manifestUrl, location.href);
  const urlOf = (file) => new URL(file, base).href;
  const entries = [...manifest.models].sort(byPriority);
  const bgEntries = manifest.backgrounds || [];
  const bgFar = bgEntries.find((b) => b.id === 'bg_far');
  const bgMid = bgEntries.find((b) => b.id === 'bg_mid');
  if (bgFar) bg.setHotspots('far', bgFar);
  if (bgMid) bg.setHotspots('mid', bgMid);

  function poseRoot(root, entry) {
    const p = entry.position || [0, 0, 0];
    root.position.set(p[0], p[1] + (entry.id === 'hourglass' ? 0.9 : 0), p[2]);
    root.rotation.y = entry.rotationY || 0;
    root.scale.setScalar(entry.scale || 1);
  }

  /* ---------- Placements propres à certains objets ---------- */
  const mapEntry = manifest.models.find((m) => m.id === 'map');
  function mapLocal(uv) {
    const hs = (mapEntry && mapEntry.hotspots_uv) || {};
    const v = Array.isArray(uv) ? uv : hs[uv];
    if (!v) return null;
    return mapUvToLocal(v[0], v[1], mapEntry ? [mapEntry.footprint[0], mapEntry.footprint[2]] : [6, 4.4]);
  }

  function layoutSpecial(rec) {
    const e = rec.entry;
    if (!e) return;
    if (e.id === 'dice' && e.layout) {
      const rotations = { die_a: [0, 0.5, Math.PI / 2], die_b: [-Math.PI / 2, -0.3, 0], cup: [0, 0.6, 0] };
      for (const [name, xz] of Object.entries(e.layout)) {
        const n = rec.nodes.get(name);
        if (!n) continue;
        const [lx, lz] = worldToLocalXZ(e, xz[0], xz[1]);
        n.position.set(lx, name === 'cup' ? 0.4 : 0.25, lz);
        const r = rotations[name];
        if (r) n.rotation.set(r[0], r[1], r[2]);
      }
    }
    if (e.id === 'pawns' && e.layout_uv) {
      for (const [name, uv] of Object.entries(e.layout_uv)) {
        const n = rec.nodes.get(name);
        const l = mapLocal(uv);
        if (n && l) n.position.set(l[0], 0, l[1]);
      }
    }
  }

  function addShadowsFor(rec) {
    if (!rec.shadowWanted) return;
    const e = rec.entry;
    if (rec.shadow) {
      (Array.isArray(rec.shadow) ? rec.shadow : [rec.shadow]).forEach((s) => shadows.remove(s));
      rec.shadow = null;
    }
    if (e && e.id === 'dice') {
      rec.shadow = ['die_a', 'die_b', 'cup'].map((n) => {
        const node = rec.nodes.get(n);
        return node ? shadows.add(node, n === 'cup' ? 0.9 : 0.5, n === 'cup' ? 0.8 : 0.5) : null;
      }).filter(Boolean);
      return;
    }
    if (e && e.id === 'pawns') {
      rec.shadow = ['pawn_knight', 'pawn_tower', 'pawn_banner_red', 'pawn_banner_blue'].map((n) => {
        const node = rec.nodes.get(n);
        return node ? shadows.add(node, 0.45, 0.45, { y: 0.05 }) : null;
      }).filter(Boolean);
      return;
    }
    if (e && e.id === 'coins') return; // ombres posées avec les instances
    const [l, , p] = rec.footprint;
    const flat = e && (e.id === 'map' || e.id === 'letter');
    rec.shadow = shadows.add(rec.root, l, p, { strength: flat ? 0.35 : 1 });
  }

  /* ---------- Pièces : InstancedMesh (piles + pièces éparses) ---------- */
  function buildCoins(rec, geometry, material) {
    const e = rec.entry;
    const list = [];
    const jitter = (k) => Math.sin(k * 12.9898) * 43758.5453 % 1;
    (e.stacks || []).forEach((s, si) => {
      for (let k = 0; k < s.count; k++) list.push({ x: s.at[0] + jitter(si * 31 + k) * 0.05, y: 0.045 + k * 0.088, z: s.at[1] + jitter(si * 17 + k * 3) * 0.05, ry: k * 1.7 + si, tilt: 0.02 * jitter(k + si) });
    });
    (e.loose || []).forEach(([x, z], i) => list.push({ x, y: 0.045, z, ry: i * 2.3, tilt: 0 }));
    const mesh = new THREE.InstancedMesh(geometry, material, Math.max(1, list.length));
    mesh.name = 'coin';
    mesh.castShadow = true;
    mesh.receiveShadow = true;
    const m4 = new THREE.Matrix4();
    const q = new THREE.Quaternion();
    const one = new THREE.Vector3(1, 1, 1);
    list.forEach((c, i) => {
      const [lx, lz] = worldToLocalXZ(e, c.x, c.z);
      q.setFromEuler(new THREE.Euler(c.tilt, c.ry, c.tilt * 0.5));
      m4.compose(new THREE.Vector3(lx, c.y, lz), q, one);
      mesh.setMatrixAt(i, m4);
    });
    mesh.instanceMatrix.needsUpdate = true;
    mesh.computeBoundingBox();
    mesh.computeBoundingSphere();
    mesh.userData.instances = list;
    const g = new THREE.Group();
    g.name = 'coins_content';
    g.add(mesh);
    // Ombres de contact : une par pile, une par pièce éparse.
    if (!rec.coinShadows) {
      rec.coinShadows = [];
      (e.stacks || []).forEach((s) => rec.coinShadows.push(shadows.add(null, 0.5, 0.5, { offset: new THREE.Vector3(s.at[0], 0, s.at[1]), strength: 1 })));
      (e.loose || []).forEach(([x, z]) => rec.coinShadows.push(shadows.add(null, 0.42, 0.42, { offset: new THREE.Vector3(x, 0, z), strength: 0.6 })));
    }
    return g;
  }

  function coinPlaceholder(rec) {
    return buildCoins(rec, bevelCylinderGeometry(0.21, 0.09, { bevel: 0.03, seg: 24 }), FALLBACK.gold());
  }

  function coinsFromGLB(rec, gltfScene) {
    let mesh = null;
    gltfScene.updateMatrixWorld(true);
    gltfScene.traverse((o) => {
      if (!mesh && o.isMesh) mesh = o;
    });
    if (!mesh) return null;
    const geo = mesh.geometry.clone();
    geo.applyMatrix4(mesh.matrixWorld);
    return buildCoins(rec, geo, Array.isArray(mesh.material) ? mesh.material[0] : mesh.material);
  }

  /* ---------- Création des enregistrements + placeholders ---------- */
  for (const entry of entries) {
    if (entry.id === 'chest') {
      poseRoot(chestRoot, entry);
      chestRec = makeRecord('chest', chestRoot, {
        entry,
        label: entry.label,
        hint: entry.hint,
        interactive: entry.interactive !== false,
        footprint: entry.footprint || [5.2, 3.3, 3.6],
        lift: 0.08,
        canHover: () => chest.state === 'closed',
      });
      continue;
    }
    const root = new THREE.Group();
    root.name = entry.id;
    poseRoot(root, entry);
    scene.add(root);
    const rec = makeRecord(entry.id, root, {
      entry,
      label: entry.label || '',
      hint: entry.hint || '',
      interactive: !!entry.interactive,
      footprint: entry.footprint || [1, 1, 1],
      rim: entry.id !== 'table',
      shadow: entry.id !== 'table',
    });
    let ph;
    if (entry.id === 'coins') ph = coinPlaceholder(rec);
    else ph = buildPlaceholder(entry);
    if (ph) {
      setContent(rec, ph, { placeholder: true });
      layoutSpecial(rec);
      addShadowsFor(rec);
    } else {
      rec.hidden = true;
    }
  }
  if (!chestRec) {
    chestRec = makeRecord('chest', chestRoot, { label: "Le coffre impérial", hint: "Clic : l'ouvrir", footprint: [5.2, 3.3, 3.6], lift: 0.08, canHover: () => chest.state === 'closed' });
  }
  // Le coffre de repli est posé tout de suite : aucune frame sans coffre.
  function bindChest(model, entry, placeholder) {
    chest.bind(model, entry);
    chestRec.content = model;
    chestRec.placeholder = placeholder;
    prepareObject(model, chestRec.rim, { owner: 'chest' });
    indexNodes(chestRec);
    for (const cb of assetCbs) cb('chest', { placeholder, root: chestRoot, content: model });
  }
  chest.bindRoot(chestRec.lifter);
  bindChest(buildFallbackChest(), chestRec.entry, true);
  addShadowsFor(chestRec);

  /* ---------- Lumières ancrées sur les nœuds ---------- */
  const anchorVecs = {};
  function nodeWorld(id, name, fallbackLocal) {
    const key = `${id}:${name}`;
    const out = anchorVecs[key] || (anchorVecs[key] = new THREE.Vector3());
    const rec = records.get(id);
    if (!rec || rec.hidden) return null;
    const n = rec.nodes.get(name);
    if (n) return n.getWorldPosition(out);
    return rec.lifter.localToWorld(out.copy(fallbackLocal));
  }
  for (let i = 0; i < 3; i++) lighting.anchor(`candle${i}`, () => nodeWorld('candles', `flame_${i}`, new THREE.Vector3((i - 1) * 0.7, [1.85, 2.35, 1.65][i], 0)));
  lighting.anchor('lantern', () => nodeWorld('lantern', 'flame', new THREE.Vector3(0, 0.8, 0)));
  lighting.anchor('mushrooms', () => nodeWorld('mushrooms', 'glow', new THREE.Vector3(0, 1.5, 0)));

  /* ---------- Chargements ---------- */
  let loaded = 0;
  let total = 0;
  const bump = () => {
    loaded++;
    for (const cb of progressCbs) cb(loaded, total);
  };

  async function loadModel(entry) {
    const rec = records.get(entry.id);
    try {
      const gltf = await loadGLB(urlOf(entry.file));
      const model = gltf.scene;
      model.name = `${entry.id}_content`;
      if (entry.id === 'chest') {
        bindChest(model, entry, false);
      } else if (entry.id === 'coins') {
        const c = coinsFromGLB(rec, model);
        if (c) setContent(rec, c, { placeholder: false, fade: true });
      } else {
        rec.hidden = false;
        setContent(rec, model, { placeholder: false, fade: entry.priority !== 'critical' });
        layoutSpecial(rec);
        addShadowsFor(rec);
      }
    } catch (err) {
      if (URL_OPTS.debug) console.info(`[moteur] ${entry.id} : repli (placeholder)`, err && err.message);
    } finally {
      bump();
    }
  }

  async function loadBg(entry, key) {
    try {
      const tex = await loadTexture(urlOf(entry.file));
      bg.setImage(key, tex, entry);
      placeBackground();
    } catch (err) {
      if (URL_OPTS.debug) console.info(`[moteur] ${entry.id} : repli peint`, err && err.message);
    } finally {
      bump();
    }
  }

  const jobs = [];
  for (const entry of entries) if (shouldLoad(entry, allAssets)) jobs.push({ entry, kind: 'model' });
  if (bgFar && shouldLoad(bgFar, allAssets)) jobs.push({ entry: bgFar, kind: 'bg', key: 'far' });
  if (bgMid && shouldLoad(bgMid, allAssets)) jobs.push({ entry: bgMid, kind: 'bg', key: 'mid' });
  total = jobs.length;
  const run = (j) => (j.kind === 'model' ? loadModel(j.entry) : loadBg(j.entry, j.key));
  const critical = jobs.filter((j) => j.entry.priority === 'critical');
  const rest = jobs.filter((j) => j.entry.priority !== 'critical');
  const ready = Promise.all(critical.map(run)).then(() => {
    rest.sort((a, b) => byPriority(a.entry, b.entry)).forEach((j) => run(j));
    return true;
  });
  if (!total) queueMicrotask(() => { for (const cb of progressCbs) cb(0, 0); });

  /* ---------- Taille, cadrage, plaques de fond ---------- */
  let width = 1;
  let height = 1;
  function placeBackground() {
    const home = rigApi.home();
    bg.place(camera, home.pos, home.look, { portrait: rigApi.portrait });
    const hearth = bg.hotspot('hearth');
    if (hearth) fx.setEmberSource(hearth, new THREE.Vector3(bg.layers.far.w * 0.03, 0.4, 0.2), bg.layers.far.w * 0.004);
  }
  function resize() {
    width = Math.max(1, canvas.clientWidth || window.innerWidth);
    height = Math.max(1, canvas.clientHeight || window.innerHeight);
    post.setSize(width, height, preset.pixelRatio);
    rigApi.resize(width, height);
    placeBackground();
    // Lucioles près de la lanterne, des champignons et du côté de la fenêtre.
    fx.fireflies.setAnchors([
      nodeWorld('lantern', 'flame', new THREE.Vector3(0, 0.8, 0)) || new THREE.Vector3(-8.8, 1, -5.8),
      nodeWorld('mushrooms', 'glow', new THREE.Vector3(0, 1.5, 0)) || new THREE.Vector3(12.2, 1.5, -6.2),
      new THREE.Vector3(10.5, 2.6, -8.2),
    ].map((v) => v.clone()));
  }
  window.addEventListener('resize', resize);
  resize();

  /* ---------- Qualité adaptative ---------- */
  function setQuality(l) {
    if (l !== 'low' && l !== 'high') return;
    if (l === level) return;
    level = l;
    preset = presetFor(level);
    post.applyPreset(preset, width, height);
    lighting.applyPreset(preset);
    fx.setQuality(preset.particles);
  }
  const monitor = createFpsMonitor(() => {
    if (!forced && level === 'high') setQuality('low');
  });

  /* ---------- Pick et survol ---------- */
  const raycaster = new THREE.Raycaster();
  const ndc = new THREE.Vector2();
  const _sp = new THREE.Vector3();
  function visibleChain(o) {
    if (o.userData.pickProxy) return true;
    for (let p = o; p; p = p.parent) if (!p.visible) return false;
    return true;
  }
  function nodeOf(rec, obj) {
    const wanted = rec.entry && rec.entry.nodes ? rec.entry.nodes : null;
    for (let p = obj; p && p !== rec.root; p = p.parent) {
      if (p.name && wanted && wanted[p.name] !== undefined) return p;
    }
    return null;
  }
  const tableHits = [];

  function pick(clientX, clientY, { includeStatic = false } = {}) {
    const rect = canvas.getBoundingClientRect();
    const sx = clientX - rect.left;
    const sy = clientY - rect.top;
    ndc.set((sx / rect.width) * 2 - 1, -(sy / rect.height) * 2 + 1);
    // Lucioles : proximité à l'écran (18 px).
    let best = null;
    let bestD = 18;
    for (const f of fx.fireflies.list()) {
      _sp.copy(f.position).project(camera);
      if (_sp.z > 1) continue;
      const px = ((_sp.x + 1) / 2) * rect.width;
      const py = ((1 - _sp.y) / 2) * rect.height;
      const d = Math.hypot(px - sx, py - sy);
      if (d < bestD) {
        bestD = d;
        best = { id: 'firefly', index: f.index, node: null, point: f.position.clone() };
      }
    }
    if (best) return best;
    raycaster.setFromCamera(ndc, camera);
    let hit = null;
    for (const rec of records.values()) {
      if (!rec.interactive || rec.hidden || !rec.root.visible) continue;
      if (rec.canHover && !rec.canHover()) continue;
      rec.box.setFromObject(rec.root);
      if (rec.box.isEmpty() || !raycaster.ray.intersectsBox(rec.box)) continue;
      const hits = raycaster.intersectObject(rec.root, true);
      for (const h of hits) {
        if (!visibleChain(h.object)) continue;
        if (h.object.material && h.object.material.blending === THREE.AdditiveBlending) continue;
        if (!hit || h.distance < hit.distance) hit = { id: rec.id, node: nodeOf(rec, h.object), point: h.point, distance: h.distance, instanceId: h.instanceId };
        break;
      }
    }
    // Décor : cheminée et fenêtre (derrière tout le reste).
    if (!hit) {
      for (const [name, m] of Object.entries(bg.proxies)) {
        const h = raycaster.intersectObject(m, false)[0];
        if (h && !blockedByTable(h.distance)) {
          hit = { id: name, node: null, point: h.point, distance: h.distance };
          break;
        }
      }
    }
    if (!hit && includeStatic) {
      const t = records.get('table');
      if (t) {
        tableHits.length = 0;
        raycaster.intersectObject(t.root, true, tableHits);
        if (tableHits[0]) hit = { id: 'table', node: null, point: tableHits[0].point, distance: tableHits[0].distance, static: true };
      }
    }
    return hit;
  }
  function blockedByTable(dist) {
    const t = records.get('table');
    if (!t) return false;
    tableHits.length = 0;
    raycaster.intersectObject(t.root, true, tableHits);
    return tableHits.length > 0 && tableHits[0].distance < dist;
  }

  let hovered = null;
  function setHover(id) {
    hovered = id || null;
    for (const rec of records.values()) rec.hoverTarget = rec.id === hovered && rec.interactive && (!rec.canHover || rec.canHover()) ? 1 : 0;
    bg.setHover('hearth', hovered === 'hearth');
    bg.setHover('window', hovered === 'window');
  }

  function register(id, object3D, { label = '', hint = '', footprint = [1, 1, 1], lift, shadow = false, rim = true, interactive = true } = {}) {
    if (records.has(id)) return records.get(id);
    // L'objet fourni devient le contenu d'une racine dédiée, posée là où il se trouvait.
    const root = new THREE.Group();
    root.name = id;
    const parent = object3D.parent || scene;
    root.position.copy(object3D.position);
    root.quaternion.copy(object3D.quaternion);
    object3D.position.set(0, 0, 0);
    object3D.quaternion.identity();
    parent.add(root);
    const rec = makeRecord(id, root, { label, hint, footprint, lift, shadow, rim, interactive });
    setContent(rec, object3D, { placeholder: false });
    if (shadow) addShadowsFor(rec);
    return rec;
  }

  /* ---------- Boucle ---------- */
  const clock = new THREE.Clock();
  let debugEl = null;
  let mainCalls = 0;
  if (URL_OPTS.debug) {
    debugEl = document.createElement('div');
    debugEl.style.cssText = 'position:fixed;left:8px;bottom:8px;z-index:99;font:12px/1.3 monospace;color:#fff;background:rgba(0,0,0,.6);padding:6px 8px;pointer-events:none;white-space:pre';
    document.body.appendChild(debugEl);
    renderer.info.autoReset = false;
    const orig = post.renderPass.render.bind(post.renderPass);
    post.renderPass.render = (...a) => {
      const c0 = renderer.info.render.calls;
      orig(...a);
      mainCalls = renderer.info.render.calls - c0;
    };
  }

  let rafId = 0;
  let lowPower = false;
  const _pulse = { v: 0 };
  let time = 0;
  let frameNo = 0;
  // L'ombre ponctuelle de la bougie (6 faces de cube) n'est recalculée qu'une frame sur 3.
  const candleShadowLight = lighting.get('candle1');
  if (candleShadowLight) candleShadowLight.shadow.autoUpdate = false;

  function simulate(dt) {
    time += dt;
    chest.update(dt, time);

    _pulse.v = 0.75 + 0.25 * Math.sin(time * 6);
    for (const rec of records.values()) {
      if (rec.canHover && !rec.canHover()) rec.hoverTarget = 0;
      rec.hover += (rec.hoverTarget - rec.hover) * Math.min(1, dt * 8);
      if (rec.hover < 1e-4) rec.hover = 0;
      rec.lifter.position.y = rec.hover * rec.lift;
      if (rec.useRim) {
        rec.rim.uRimStrength.value = RIM_REST.strength + (RIM_HOVER.strength * _pulse.v - RIM_REST.strength) * rec.hover;
        rec.rim.uRimColor.value.copy(RIM_REST.color).lerp(RIM_HOVER.color, rec.hover);
      }
      if (rec.shadow && !Array.isArray(rec.shadow)) rec.shadow.lift = rec.hover * rec.lift;
    }

    rigApi.update(dt, chest.T);
    lighting.update(dt, time, camera, reduced);
    bg.update(dt, time, camera);
    fx.setScale(height * preset.pixelRatio, camera.fov);
    fx.update(dt, time);
    shadows.update();

    for (let i = fades.length - 1; i >= 0; i--) {
      const f = fades[i];
      // Indexé sur le temps réel aussi : à quelques images/s (PC lent), dt est plafonné et
      // un fondu compté en images laisserait des objets à moitié transparents de longues secondes.
      f.t = Math.max(f.t + dt / 0.6, (performance.now() - f.t0) / 600);
      if (f.t >= 1) {
        f.ctrl.end();
        fades.splice(i, 1);
      } else f.ctrl.set(f.t * f.t * (3 - 2 * f.t));
    }

    for (const cb of tickers) cb(dt, time);
  }

  function frame() {
    const raw = clock.getDelta();
    monitor.tick(raw);
    const dt = Math.min(raw, 0.05);
    simulate(dt);
    frameNo++;
    // Sobriété (fenêtre de lecture ouverte, scène floutée derrière) : un rendu sur quatre.
    if (lowPower && frameNo % 4 !== 0) {
      rafId = requestAnimationFrame(frame);
      return;
    }
    if (candleShadowLight && frameNo % 3 === 1) candleShadowLight.shadow.needsUpdate = true;
    post.grade.uniforms.uTime.value = time;
    if (debugEl) renderer.info.reset();
    post.composer.render(dt);
    if (debugEl) {
      debugEl.textContent = `qualité ${level}${forced ? ' (forcée)' : ''}\nfps ${monitor.fps.toFixed(0)}\ndraw calls scène+ombres ${mainCalls} / total ${renderer.info.render.calls}\ntriangles ${renderer.info.render.triangles}\nT ${chest.T.toFixed(2)} ${chest.state}`;
    }
    rafId = requestAnimationFrame(frame);
  }
  rafId = requestAnimationFrame(frame);

  /* ---------- API ---------- */
  const engine = {
    scene,
    camera,
    renderer,
    composer: post.composer,
    manifest,
    ready,
    reducedMotion: reduced,
    get quality() {
      return level;
    },
    setQuality,
    // Lot C : rendu au quart de la cadence tant qu'une fenêtre opaque couvre la scène.
    setLowPower(on) {
      lowPower = !!on;
    },
    onProgress(cb) {
      progressCbs.add(cb);
      cb(loaded, total);
      return () => progressCbs.delete(cb);
    },
    onAsset(cb) {
      assetCbs.add(cb);
      return () => assetCbs.delete(cb);
    },
    get(id) {
      const rec = records.get(id);
      return rec ? rec.root : null;
    },
    node(id, name) {
      const rec = records.get(id);
      if (!rec) return null;
      return rec.nodes.get(name) || null;
    },
    info(id) {
      if (BG_LABELS[id]) return { id, ...BG_LABELS[id], interactive: true, footprint: null };
      const rec = records.get(id);
      if (!rec) return null;
      return { id, label: rec.label, hint: rec.hint, interactive: rec.interactive, footprint: rec.footprint, placeholder: rec.placeholder };
    },
    list() {
      return [...records.values()].filter((r) => r.interactive && !r.hidden).map((r) => r.id);
    },
    register,
    pick,
    setHover,
    get hovered() {
      return hovered;
    },
    mapPoint(u, v) {
      const rec = records.get('map');
      if (!rec) return null;
      const l = mapUvToLocal(u, v, mapEntry ? [mapEntry.footprint[0], mapEntry.footprint[2]] : [6, 4.4]);
      return rec.lifter.localToWorld(new THREE.Vector3(l[0], 0.06, l[1]));
    },
    chest,
    lights: {
      candle(i, on) {
        const was = lighting.candleState(i);
        lighting.candle(i, on);
        if (was && !on) {
          const p = nodeWorld('candles', `flame_${i}`, new THREE.Vector3((i - 1) * 0.7, 2, 0));
          if (p) fx.emit('smoke', p, 14, { spread: 0.04, up: 0.6, life: 2.4 });
        }
        if (!was && on) {
          const p = nodeWorld('candles', `flame_${i}`, new THREE.Vector3((i - 1) * 0.7, 2, 0));
          if (p) fx.emit('sparks', p, 10, { color: ['#ffd86b', '#fff3c4'], speed: 0.6, up: 0.8, life: 0.6 });
        }
      },
      candleState: (i) => lighting.candleState(i),
      flare: (name, force, duration) => lighting.flare(name, force, duration),
      dim(k) {
        lighting.dim.value = THREE.MathUtils.clamp(k, 0, 1);
      },
      setFlameColors: (c) => lighting.setFlameColors(c),
      get: (name) => lighting.get(name),
    },
    fx: {
      emit: (type, position, n, opts) => fx.emit(type, position, n, opts),
      fireflies: fx.fireflies,
    },
    bg: {
      hotspot: (name) => bg.hotspot(name),
      shootingStar: () => bg.shootingStar(),
      roar(force = 1) {
        bg.roar(force);
        lighting.flare('hearth', 1.2 * force, 1.8);
        const p = bg.hotspot('hearth');
        if (p) fx.emit('embers', p, 40, { size: bg.layers.far.w * 0.005, spread: { x: bg.layers.far.w * 0.04, y: 0.5, z: 0.2 }, up: 4, speed: 1.2 });
      },
    },
    onTick(cb) {
      tickers.add(cb);
      return () => tickers.delete(cb);
    },
    // Avance la simulation sans rendre (tests déterministes sur un GPU lent) ; le rendu suit à la frame suivante.
    advance(seconds, step = 1 / 30) {
      let left = Math.max(0, seconds);
      while (left > 1e-6) {
        const d = Math.min(step, left);
        simulate(d);
        left -= d;
      }
      if (candleShadowLight) candleShadowLight.shadow.needsUpdate = true;
      return time;
    },
    dispose() {
      cancelAnimationFrame(rafId);
      window.removeEventListener('resize', resize);
      renderer.dispose();
    },
  };
  return engine;
}
